//! A simulated console looks for the server, joins and checks where it gets transferred.
//!
//! Everything goes through real local sockets: discovery, receipts, ICE, DTLS, SCTP and handshake.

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

/// A server that only speaks HTTP, like a fresh BDS or Geyser.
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
                let body = r#"{"name":"Test home","protocol":2259,"version":"1.26.70","level":"World","players":3,"maxPlayers":20,"gameType":0}"#;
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
        .expect("no event in time")
        .expect("the host has stopped")
}

struct Console {
    socket: UdpSocket,
    host: SocketAddr,
    /// The address the console offers for the WebRTC link.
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

    /// Sends a signal that wants a receipt and returns the packet, so that it can be repeated.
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
            panic!("expected the world's card, got {:?}", packet.body);
        };
        (packet.sender, ServerData::decode(&card).unwrap())
    }

    /// Joins the world and returns the destination of the transfer.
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
        self.send(&sent).await; // a copy, as if the receipt had been lost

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
                    assert!(text.len() <= MAX_SIGNAL_LEN, "{} byte reply", text.len());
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
                // In direct mode the announcements keep arriving during the join.
                Body::Response(_) => {}
                other => panic!("pacchetto inatteso: {other:?}"),
            }
        }
        timeout(LIMIT, play(media, connection))
            .await
            .expect("the transfer never arrived")
    }
}

/// The console's side: answers the handshake as the game would.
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
                SessionOutput::Event(SessionEvent::Failed) => panic!("the connection dropped"),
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
async fn a_console_finds_the_server_joins_and_is_transferred() {
    let server = fake_server().await;
    let mut config = HostConfig::new(vec![server.clone()]);
    config.port = 0;
    let (host, mut events) = Host::start(config).await.unwrap();

    let HostEvent::ServerOnline { status, .. } = next_event(&mut events).await else {
        panic!("the server should have been online");
    };
    assert_eq!((status.players, status.secure), (3, false));

    let mut console = Console::new(host.local_addr()).await;
    console.send(&Body::Request).await;
    let (world, card) = console.find_world().await;
    assert_eq!(card.server_name, "Test home");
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
async fn without_broadcasts_the_host_writes_to_the_console() {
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
async fn an_offline_server_is_not_announced() {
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
    assert!(answer.is_err(), "an offline server must not show up");
}

/// Joins an already running host, for example the app in an emulator.
///
/// `BRIDGE_HOST` is where to look for it (a broadcast address is fine too), `BRIDGE_CONSOLE` is
/// the address at which the host can reach this console.
#[tokio::test(flavor = "multi_thread")]
#[ignore = "needs an already running host"]
async fn joins_an_already_running_host() {
    let variable = |name| std::env::var(name).unwrap_or_else(|_| panic!("{name} is missing"));
    let socket = UdpSocket::bind((Ipv4Addr::UNSPECIFIED, 0)).await.unwrap();
    socket.set_broadcast(true).unwrap();
    let mut console = Console {
        socket,
        host: variable("BRIDGE_HOST").parse().unwrap(),
        address: variable("BRIDGE_CONSOLE").parse().unwrap(),
        // Different every time, otherwise the host takes it for a copy of the previous one.
        sequence: std::time::UNIX_EPOCH.elapsed().unwrap().as_millis() as u64,
    };
    console.send(&Body::Request).await;
    let mut buffer = [0; 4096];
    let (_, host) = timeout(LIMIT, console.socket.peek_from(&mut buffer))
        .await
        .expect("no host answered")
        .unwrap();
    console.host = host;
    let (world, card) = console.find_world().await;
    println!("found “{}” on {host}", card.server_name);
    let (target, port) = console.join(world).await;
    println!("transferred to {target}:{port}");
}
