//! Una console simulata cerca il server, entra e controlla dove viene trasferita.
//!
//! Tutto passa da socket veri in locale: scoperta, conferme, ICE, DTLS, SCTP e handshake.

use bridge_core::discovery::{self, Body, MAX_SIGNAL_LEN, Packet, Receipt};
use bridge_core::handshake::{Frame, decode_batch, encode_batch, read_transfer};
use bridge_core::{Host, HostConfig, HostEvent, ServerAddress};
use bytes::Bytes;
use nethernet::connection::{Connection, ConnectionInput, IceMode};
use nethernet::prelude::{Sans, ServerData, Signal, SignalType};
use nethernet::session::{Channel, Session, SessionEvent, SessionOutput};
use std::net::{Ipv4Addr, SocketAddr};
use std::time::{Duration, Instant};
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::{TcpListener, UdpSocket};
use tokio::sync::mpsc::UnboundedReceiver;
use tokio::time::timeout;

const CONSOLE: u64 = 4242;
const CONNECTION: u64 = 77;
const LIMIT: Duration = Duration::from_secs(15);

/// Un server che parla solo HTTP, come BDS e Geyser appena installati.
async fn fake_server() -> ServerAddress {
    let listener = TcpListener::bind((Ipv4Addr::LOCALHOST, 0)).await.unwrap();
    let port = listener.local_addr().unwrap().port();
    tokio::spawn(async move {
        while let Ok((mut stream, _)) = listener.accept().await {
            tokio::spawn(async move {
                let mut request = [0; 2048];
                let len = stream.read(&mut request).await.unwrap_or(0);
                if !request[..len].starts_with(b"GET /v1/join ") {
                    return;
                }
                let body = r#"{"name":"Casa di prova","protocol":2259,"version":"1.26.70","level":"Mondo","players":3,"maxPlayers":20,"gameType":0}"#;
                let reply = format!(
                    "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{body}",
                    body.len()
                );
                let _ = stream.write_all(reply.as_bytes()).await;
            });
        }
    });
    ServerAddress {
        host: "127.0.0.1".into(),
        port,
    }
}

async fn next_event(events: &mut UnboundedReceiver<HostEvent>) -> HostEvent {
    timeout(LIMIT, events.recv())
        .await
        .expect("nessun evento in tempo")
        .expect("host fermo")
}

struct Console {
    socket: UdpSocket,
    host: SocketAddr,
    /// L'indirizzo che la console propone per il collegamento WebRTC.
    address: Ipv4Addr,
    sequence: u64,
}

impl Console {
    async fn new(host: SocketAddr) -> Self {
        Self {
            socket: UdpSocket::bind((Ipv4Addr::LOCALHOST, 0)).await.unwrap(),
            host: SocketAddr::from((Ipv4Addr::LOCALHOST, host.port())),
            address: Ipv4Addr::LOCALHOST,
            sequence: 0,
        }
    }

    async fn send(&self, body: &Body) {
        let data = discovery::encode(CONSOLE, body);
        self.socket.send_to(&data, self.host).await.unwrap();
    }

    async fn receive(&self) -> Packet {
        let mut buffer = [0; 4096];
        let (len, _) = timeout(LIMIT, self.socket.recv_from(&mut buffer))
            .await
            .expect("nessuna risposta dall'host")
            .unwrap();
        discovery::decode(&buffer[..len]).unwrap()
    }

    /// Manda un segnale con conferma e restituisce il pacchetto, per poterlo ripetere.
    async fn send_signal(&mut self, world: u64, signal: &Signal) -> Body {
        self.sequence += 1;
        let body = Body::Signal {
            recipient: world,
            receipt: Some(Receipt {
                nonce: 1,
                sequence: self.sequence,
            }),
            text: signal.to_string(),
        };
        self.send(&body).await;
        body
    }

    async fn find_world(&self) -> (u64, ServerData) {
        let packet = self.receive().await;
        let Body::Response(card) = packet.body else {
            panic!("attesa la scheda del mondo, ricevuto {:?}", packet.body);
        };
        (packet.sender, ServerData::decode(&card).unwrap())
    }

    /// Entra nel mondo e restituisce la destinazione del trasferimento.
    async fn join(&mut self, world: u64) -> (String, u16) {
        let media = UdpSocket::bind((Ipv4Addr::UNSPECIFIED, 0)).await.unwrap();
        let local = SocketAddr::from((self.address, media.local_addr().unwrap().port()));
        let now = Instant::now();
        let (session, description) = Session::new(local, true, now).unwrap();
        let (mut connection, offer) = Connection::connect(
            session,
            description,
            CONNECTION,
            world.to_string(),
            IceMode::Full,
        );
        let sent = self.send_signal(world, &offer[0]).await;
        self.send(&sent).await; // una copia, come se la conferma si fosse persa

        let mut acks = 0;
        let mut answers = 0;
        while acks < 2 || answers == 0 {
            match self.receive().await.body {
                Body::Ack { recipient, receipt } => {
                    assert_eq!((recipient, receipt.sequence), (CONSOLE, self.sequence));
                    acks += 1;
                }
                Body::Signal {
                    receipt: Some(receipt),
                    text,
                    ..
                } => {
                    assert!(
                        text.len() <= MAX_SIGNAL_LEN,
                        "risposta di {} byte",
                        text.len()
                    );
                    self.send(&Body::Ack {
                        recipient: world,
                        receipt,
                    })
                    .await;
                    let signal = Signal::from_string(&text, world.to_string()).unwrap();
                    assert_eq!(signal.signal_type, SignalType::Answer, "{text}");
                    if answers == 0 {
                        connection
                            .handle(ConnectionInput::Signal(signal, Instant::now()))
                            .unwrap();
                    }
                    answers += 1;
                }
                // In modalità diretta gli annunci continuano ad arrivare durante l'ingresso.
                Body::Response(_) => {}
                other => panic!("pacchetto inatteso: {other:?}"),
            }
        }
        timeout(LIMIT, play(media, connection))
            .await
            .expect("trasferimento mai arrivato")
    }
}

/// La parte della console: risponde all'handshake come farebbe il gioco.
async fn play(media: UdpSocket, mut connection: Connection) -> (String, u16) {
    let mut buffer = vec![0; 65_535];
    let mut wake = Instant::now();
    let mut compressed = false;
    loop {
        let input = tokio::select! {
            received = media.recv_from(&mut buffer) => {
                let (len, from) = received.unwrap();
                ConnectionInput::Packet(buffer[..len].into(), from, Instant::now())
            }
            () = tokio::time::sleep_until(wake.into()) => ConnectionInput::Timeout(Instant::now()),
        };
        let _ = connection.handle(input);
        while let Some(output) = connection.poll() {
            let mut replies: Vec<(u32, Vec<u8>)> = Vec::new();
            match output {
                SessionOutput::Send(data, to) => {
                    media.send_to(&data, to).await.unwrap();
                }
                SessionOutput::Wait(wait) => {
                    wake = Instant::now() + wait.min(Duration::from_millis(200));
                }
                SessionOutput::Event(SessionEvent::Failed) => panic!("connessione caduta"),
                SessionOutput::Event(SessionEvent::Ready) => {
                    replies.push((193, 2259_u32.to_be_bytes().to_vec()));
                }
                SessionOutput::Message(_, data) => {
                    for frame in decode_batch(&data, compressed).unwrap() {
                        if let Some(target) = read_transfer(&frame) {
                            return target;
                        }
                        match (frame.id, frame.payload.as_slice()) {
                            (143, _) => {
                                compressed = true;
                                replies.push((1, vec![0x41; 20_000]));
                            }
                            (6, _) => replies.push((8, vec![2])),
                            (7, _) => replies.push((8, vec![3])),
                            (11, _) => replies.push((69, vec![16, 16])),
                            (2, [0, 0, 0, 3]) => replies.push((113, vec![1])),
                            _ => {}
                        }
                    }
                }
            }
            for (id, payload) in replies {
                let batch = encode_batch(&[Frame { id, payload }], compressed);
                connection
                    .handle(ConnectionInput::Send(
                        Channel::Reliable,
                        Bytes::from(batch),
                        Instant::now(),
                    ))
                    .unwrap();
            }
        }
    }
}

#[tokio::test(flavor = "multi_thread")]
async fn una_console_trova_il_server_entra_e_viene_trasferita() {
    let server = fake_server().await;
    let mut config = HostConfig::new(vec![server.clone()]);
    config.port = 0;
    let (host, mut events) = Host::start(config).await.unwrap();

    let HostEvent::ServerOnline { status, .. } = next_event(&mut events).await else {
        panic!("il server doveva risultare acceso");
    };
    assert_eq!((status.players, status.secure), (3, false));

    let mut console = Console::new(host.local_addr()).await;
    console.send(&Body::Request).await;
    let (world, card) = console.find_world().await;
    assert_eq!(card.server_name, "Casa di prova");
    assert_eq!((card.player_count, card.max_player_count), (3, 20));
    assert_eq!(card.protocol_version, 2259);

    let target = console.join(world).await;
    assert_eq!(target, (server.host.clone(), server.port));

    let address = Ipv4Addr::LOCALHOST.into();
    assert_eq!(
        next_event(&mut events).await,
        HostEvent::ConsoleFound { address }
    );
    assert_eq!(
        next_event(&mut events).await,
        HostEvent::Joining {
            server: server.clone(),
            console: address
        }
    );
    assert_eq!(
        next_event(&mut events).await,
        HostEvent::Transferred {
            server,
            console: address
        }
    );
}

#[tokio::test(flavor = "multi_thread")]
async fn senza_broadcast_ci_si_annuncia_scrivendo_alla_console() {
    let server = fake_server().await;
    let socket = UdpSocket::bind((Ipv4Addr::LOCALHOST, 0)).await.unwrap();
    let mut config = HostConfig::new(vec![server.clone()]);
    config.port = 0;
    config.ignore_requests = true;
    config.direct = vec![socket.local_addr().unwrap()];
    let (host, _events) = Host::start(config).await.unwrap();

    let mut console = Console {
        socket,
        host: SocketAddr::from((Ipv4Addr::LOCALHOST, host.local_addr().port())),
        address: Ipv4Addr::LOCALHOST,
        sequence: 0,
    };
    let (world, _) = console.find_world().await;
    assert_eq!(console.join(world).await, (server.host, server.port));
}

#[tokio::test(flavor = "multi_thread")]
async fn un_server_spento_non_viene_annunciato() {
    let listener = TcpListener::bind((Ipv4Addr::LOCALHOST, 0)).await.unwrap();
    let port = listener.local_addr().unwrap().port();
    drop(listener);
    let mut config = HostConfig::new(vec![format!("127.0.0.1:{port}").parse().unwrap()]);
    config.port = 0;
    let (host, mut events) = Host::start(config).await.unwrap();
    assert!(matches!(
        next_event(&mut events).await,
        HostEvent::ServerOffline { .. }
    ));

    let console = Console::new(host.local_addr()).await;
    console.send(&Body::Request).await;
    let mut buffer = [0; 1024];
    let answer = timeout(
        Duration::from_millis(500),
        console.socket.recv_from(&mut buffer),
    )
    .await;
    assert!(answer.is_err(), "un server spento non deve comparire");
}

/// Entra in un host già in funzione, per esempio l'app in un emulatore.
///
/// `BRIDGE_HOST` è dove cercarlo (va bene anche un indirizzo di broadcast), `BRIDGE_CONSOLE` è
/// l'indirizzo a cui l'host può raggiungere questa console.
#[tokio::test(flavor = "multi_thread")]
#[ignore = "richiede un host già in funzione"]
async fn entra_in_un_host_gia_in_funzione() {
    let variable = |name| std::env::var(name).unwrap_or_else(|_| panic!("manca {name}"));
    let socket = UdpSocket::bind((Ipv4Addr::UNSPECIFIED, 0)).await.unwrap();
    socket.set_broadcast(true).unwrap();
    let mut console = Console {
        socket,
        host: variable("BRIDGE_HOST").parse().unwrap(),
        address: variable("BRIDGE_CONSOLE").parse().unwrap(),
        // Diversa a ogni prova, altrimenti l'host la prende per una copia della precedente.
        sequence: std::time::UNIX_EPOCH.elapsed().unwrap().as_millis() as u64,
    };
    console.send(&Body::Request).await;
    let mut buffer = [0; 4096];
    let (_, host) = timeout(LIMIT, console.socket.peek_from(&mut buffer))
        .await
        .expect("nessun host ha risposto")
        .unwrap();
    console.host = host;
    let (world, card) = console.find_world().await;
    println!("trovato «{}» su {host}", card.server_name);
    let (target, port) = console.join(world).await;
    println!("trasferita a {target}:{port}");
}
