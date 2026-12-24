//! The LAN host: announces the servers, welcomes the console and transfers it.

use crate::discovery::{self, Body, Receipt};
use crate::handshake::{Handshake, NEWEST_TRIED};
use crate::neighbours::neighbours;
use crate::server::{ServerAddress, ServerStatus, StatusError, fetch_status};
use bytes::Bytes;
use nethernet::connection::{Connection, ConnectionInput, IceMode};
use nethernet::prelude::{
    NetherCodec, OfferPolicy, Sans, ServerData, Signal, SignalErrorCode, SignalType,
};
use nethernet::session::{Channel, SessionEvent, SessionOutput};
use sha2::{Digest, Sha256};
use socket2::{Domain, Protocol, Socket, Type};
use std::collections::{HashMap, HashSet};
use std::io;
use std::net::{IpAddr, Ipv4Addr, SocketAddr};
use std::sync::{Arc, Mutex, MutexGuard, PoisonError};
use std::time::{Duration, Instant, SystemTime};
use tokio::net::UdpSocket;
use tokio::sync::mpsc;
use tokio::task::{JoinHandle, JoinSet};

/// Waits before repeating an unconfirmed message, as the game does.
const RESEND: [u64; 7] = [100, 200, 400, 500, 500, 500, 500];
const SEEN_FOR: Duration = Duration::from_secs(15);
const CONNECT_WITHIN: Duration = Duration::from_secs(10);
const JOIN_WITHIN: Duration = Duration::from_secs(45);
/// Time given to the console to receive the transfer before closing.
const LINGER: Duration = Duration::from_secs(3);
const ANNOUNCE_EVERY: Duration = Duration::from_secs(2);
/// A server that does not answer is asked again sooner: it may be starting, or the Wi-Fi coming back.
const RETRY_EVERY: Duration = Duration::from_secs(5);
const MAX_JOINS: usize = 8;
const MAX_CONSOLES: usize = 256;
/// Failures in a row before dropping a server from the list: a single one may be chance.
const FAILURES_BEFORE_HIDING: u32 = 2;

#[derive(Debug, Clone)]
pub struct HostConfig {
    pub servers: Vec<ServerAddress>,
    /// The discovery port. Only tests change it.
    pub port: u16,
    /// Consoles to announce to by writing directly, without waiting for a request.
    pub direct: Vec<SocketAddr>,
    /// Announces to every device on the home network. Needed on iPhone, where the console's
    /// broadcast requests do not arrive without a permission from Apple.
    pub sweep: bool,
    /// Ignores broadcast requests, as happens on iPhone without Apple's permission.
    pub ignore_requests: bool,
    pub refresh_every: Duration,
}

impl HostConfig {
    pub fn new(servers: Vec<ServerAddress>) -> Self {
        Self {
            servers,
            port: discovery::DISCOVERY_PORT,
            direct: Vec::new(),
            sweep: false,
            ignore_requests: false,
            refresh_every: Duration::from_secs(30),
        }
    }
}

/// What happens, in the order it happens. It is all an interface needs.
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum HostEvent {
    ServerOnline {
        server: ServerAddress,
        status: ServerStatus,
    },
    ServerOffline {
        server: ServerAddress,
        reason: StatusError,
    },
    /// A console is looking for games: the local network works.
    ConsoleFound { address: IpAddr },
    Joining {
        server: ServerAddress,
        console: IpAddr,
    },
    Transferred {
        server: ServerAddress,
        console: IpAddr,
    },
    JoinFailed {
        server: ServerAddress,
        console: IpAddr,
        reason: JoinError,
    },
    /// The system does not let us talk to the home network: usually the permission is missing.
    LocalNetworkBlocked,
}

#[derive(Debug, Clone, PartialEq, Eq, thiserror::Error)]
pub enum JoinError {
    #[error("the console sent an invalid request ({0})")]
    Offer(String),
    #[error("the console can't reach this device: check firewall, VPN and guest network")]
    NoConnection,
    #[error("the console stopped before getting in")]
    Interrupted,
    #[error("this version of Minecraft behaves in an unexpected way ({0})")]
    Protocol(String),
    #[error("this Minecraft is newer than BedrockBridge knows: look for an update of the app")]
    NewerMinecraft,
    #[error("network error on this device ({0})")]
    Io(String),
}

impl JoinError {
    /// A game that gets lost halfway through usually does so because Minecraft has changed.
    fn with_version(self, protocol: Option<u32>) -> Self {
        let newer = protocol.is_some_and(|protocol| protocol > NEWEST_TRIED);
        match self {
            Self::Interrupted | Self::Protocol(_) if newer => Self::NewerMinecraft,
            other => other,
        }
    }
}

#[derive(Debug, thiserror::Error)]
pub enum HostError {
    #[error("no server to announce")]
    NoServers,
    #[error("port {0} is taken: close Minecraft or similar apps on this device")]
    PortInUse(u16),
    #[error("can't open the local network: {0}")]
    Io(#[from] io::Error),
}

/// A running host. It stops when dropped.
pub struct Host {
    local_addr: SocketAddr,
    tasks: Vec<JoinHandle<()>>,
}

impl Host {
    pub async fn start(
        config: HostConfig,
    ) -> Result<(Self, mpsc::UnboundedReceiver<HostEvent>), HostError> {
        if config.servers.is_empty() {
            return Err(HostError::NoServers);
        }
        let socket = bind(config.port).map_err(|error| match error.kind() {
            io::ErrorKind::AddrInUse => HostError::PortInUse(config.port),
            _ => HostError::Io(error),
        })?;
        let local_addr = socket.local_addr()?;
        let (events, receiver) = mpsc::unbounded_channel();
        let worlds = config
            .servers
            .iter()
            .map(|server| (world_id(server), World::new(server.clone())))
            .collect();
        let shared = Arc::new(Shared {
            socket,
            worlds,
            events,
            state: Mutex::default(),
            nonce: rand::random(),
        });

        let mut tasks = vec![tokio::spawn(shared.clone().receive(config.ignore_requests))];
        for id in shared.worlds.keys() {
            tasks.push(tokio::spawn(
                shared.clone().refresh(*id, config.refresh_every),
            ));
        }
        if !config.direct.is_empty() {
            tasks.push(tokio::spawn(shared.clone().announce(config.direct)));
        }
        if config.sweep {
            tasks.push(tokio::spawn(shared.sweep(config.port)));
        }
        Ok((Self { local_addr, tasks }, receiver))
    }

    pub fn local_addr(&self) -> SocketAddr {
        self.local_addr
    }
}

impl Drop for Host {
    fn drop(&mut self) {
        for task in &self.tasks {
            task.abort();
        }
    }
}

struct World {
    server: ServerAddress,
    session_id: String,
    card: Mutex<Option<Vec<u8>>>,
}

impl World {
    fn new(server: ServerAddress) -> Self {
        Self {
            server,
            session_id: hex::encode(rand::random::<[u8; 16]>()),
            card: Mutex::default(),
        }
    }
}

#[derive(Clone, Copy)]
struct Console {
    address: SocketAddr,
    reliable: bool,
}

#[derive(Default)]
struct State {
    consoles: HashMap<u64, Console>,
    announced: HashSet<IpAddr>,
    seen: HashMap<(u64, Receipt), Instant>,
    unconfirmed: HashSet<(u64, Receipt)>,
    joins: HashMap<(u64, u64), mpsc::UnboundedSender<Signal>>,
    sequence: u64,
}

struct Shared {
    socket: UdpSocket,
    worlds: HashMap<u64, World>,
    events: mpsc::UnboundedSender<HostEvent>,
    state: Mutex<State>,
    nonce: u64,
}

impl Shared {
    fn state(&self) -> MutexGuard<'_, State> {
        lock(&self.state)
    }

    fn emit(&self, event: HostEvent) {
        let _ = self.events.send(event);
    }

    async fn send(&self, sender: u64, body: &Body, to: SocketAddr) {
        if let Err(error) = self
            .socket
            .send_to(&discovery::encode(sender, body), to)
            .await
        {
            tracing::debug!(%to, %error, "sending failed");
        }
    }

    async fn receive(self: Arc<Self>, ignore_requests: bool) {
        // Join attempts live in here: stopping the host stops them too.
        let mut joins = JoinSet::new();
        let mut buffer = vec![0; 65_535];
        loop {
            while joins.try_join_next().is_some() {}
            let (len, from) = match self.socket.recv_from(&mut buffer).await {
                Ok(received) => received,
                Err(error) => {
                    // On some systems a failed send resurfaces here: no reason to stop.
                    tracing::debug!(%error, "receiving failed");
                    tokio::time::sleep(Duration::from_millis(50)).await;
                    continue;
                }
            };
            let packet = match discovery::decode(&buffer[..len]) {
                Ok(packet) if !self.worlds.contains_key(&packet.sender) => packet,
                Ok(_) => continue,
                Err(error) => {
                    tracing::debug!(%from, %error, "packet ignored");
                    continue;
                }
            };
            let is_request = packet.body == Body::Request;
            if is_request && ignore_requests {
                continue;
            }
            self.remember(packet.sender, from, packet.version > 0, is_request);
            match packet.body {
                Body::Request => self.send_cards(from).await,
                Body::Response(_) => {}
                Body::Ack { recipient, receipt } => {
                    if self.worlds.contains_key(&recipient) {
                        self.state().unconfirmed.remove(&(packet.sender, receipt));
                    }
                }
                Body::Signal {
                    recipient,
                    receipt,
                    text,
                } => {
                    if !self.worlds.contains_key(&recipient) {
                        continue;
                    }
                    if let Some(receipt) = receipt {
                        // Every copy must be confirmed, but only the first one must be processed.
                        let ack = Body::Ack {
                            recipient: packet.sender,
                            receipt,
                        };
                        self.send(recipient, &ack, from).await;
                        if !self.is_first(packet.sender, receipt) {
                            continue;
                        }
                    }
                    self.on_signal(&mut joins, recipient, packet.sender, from, &text);
                }
            }
        }
    }

    fn remember(&self, id: u64, address: SocketAddr, reliable: bool, searching: bool) {
        let mut state = self.state();
        if state.consoles.len() >= MAX_CONSOLES && !state.consoles.contains_key(&id) {
            state.consoles.clear();
            state.announced.clear();
        }
        state.consoles.insert(id, Console { address, reliable });
        if searching && state.announced.insert(address.ip()) {
            drop(state);
            self.emit(HostEvent::ConsoleFound {
                address: address.ip(),
            });
        }
    }

    fn is_first(&self, sender: u64, receipt: Receipt) -> bool {
        let mut state = self.state();
        state.seen.retain(|_, at| at.elapsed() < SEEN_FOR);
        state
            .seen
            .insert((sender, receipt), Instant::now())
            .is_none()
    }

    async fn send_cards(&self, to: SocketAddr) {
        for (id, world) in &self.worlds {
            let card = lock(&world.card).clone();
            if let Some(card) = card {
                self.send(*id, &Body::Response(card), to).await;
            }
        }
    }

    async fn announce(self: Arc<Self>, consoles: Vec<SocketAddr>) {
        loop {
            for console in &consoles {
                self.send_cards(*console).await;
            }
            tokio::time::sleep(ANNOUNCE_EVERY).await;
        }
    }

    /// A full round every [`ANNOUNCE_EVERY`], spread out so as not to flood the Wi-Fi.
    async fn sweep(self: Arc<Self>, port: u16) {
        let mut blocked = false;
        loop {
            let cards: Vec<Vec<u8>> = self
                .worlds
                .iter()
                .filter_map(|(id, world)| {
                    let card = lock(&world.card).clone()?;
                    Some(discovery::encode(*id, &Body::Response(card)))
                })
                .collect();
            let targets = if cards.is_empty() {
                Vec::new()
            } else {
                neighbours()
            };
            let mut reached = 0;
            for target in &targets {
                for card in &cards {
                    // Addresses with nobody behind them give an error: that is normal.
                    if self.socket.send_to(card, (*target, port)).await.is_ok() {
                        reached += 1;
                    }
                }
                tokio::time::sleep(ANNOUNCE_EVERY / targets.len() as u32).await;
            }
            if targets.is_empty() {
                tokio::time::sleep(ANNOUNCE_EVERY / 4).await;
                continue;
            }
            tracing::debug!(devices = targets.len(), "announcing to the whole network");
            // If not even one send goes through, router included, the system is preventing it: unless
            // the Wi-Fi has just dropped.
            let prevented = reached == 0 && !neighbours().is_empty();
            if prevented != blocked {
                blocked = prevented;
                if blocked {
                    self.emit(HostEvent::LocalNetworkBlocked);
                }
            }
        }
    }

    async fn refresh(self: Arc<Self>, id: u64, every: Duration) {
        let world = &self.worlds[&id];
        let server = &world.server;
        let mut previous = None;
        let mut failures = 0;
        loop {
            let result = fetch_status(server).await;
            match &result {
                Ok(status) => {
                    failures = 0;
                    *lock(&world.card) = Some(card(status, &world.session_id));
                }
                Err(_) => failures += 1,
            }
            let hidden = failures >= FAILURES_BEFORE_HIDING;
            if hidden {
                *lock(&world.card) = None;
            }
            let settled = result.is_ok() || hidden || previous.is_none();
            if settled && previous.as_ref() != Some(&result) {
                self.emit(match result.clone() {
                    Ok(status) => HostEvent::ServerOnline {
                        server: server.clone(),
                        status,
                    },
                    Err(reason) => HostEvent::ServerOffline {
                        server: server.clone(),
                        reason,
                    },
                });
                previous = Some(result.clone());
            }
            let pause = if result.is_ok() {
                every
            } else {
                every.min(RETRY_EVERY)
            };
            tokio::time::sleep(pause).await;
        }
    }

    fn on_signal(
        self: &Arc<Self>,
        joins: &mut JoinSet<()>,
        world: u64,
        console: u64,
        from: SocketAddr,
        text: &str,
    ) {
        let signal = match Signal::from_string(text, console.to_string()) {
            Ok(signal) => signal,
            Err(error) => {
                tracing::debug!(%from, %error, "signal ignored");
                return;
            }
        };
        let key = (console, signal.connection_id);
        let mut state = self.state();
        if signal.signal_type != SignalType::Offer {
            if let Some(join) = state.joins.get(&key) {
                let _ = join.send(signal);
            }
            return;
        }
        if state.joins.contains_key(&key) {
            return;
        }
        if state.joins.len() >= MAX_JOINS {
            tracing::warn!(%from, "too many joins at once, request ignored");
            return;
        }
        let (sender, signals) = mpsc::unbounded_channel();
        state.joins.insert(key, sender);
        drop(state);

        let shared = self.clone();
        joins.spawn(async move {
            let server = shared.worlds[&world].server.clone();
            let address = from.ip();
            shared.emit(HostEvent::Joining {
                server: server.clone(),
                console: address,
            });
            let transferred = || {
                shared.emit(HostEvent::Transferred {
                    server: server.clone(),
                    console: address,
                });
            };
            let result = shared
                .join(world, console, from, signal, signals, transferred)
                .await;
            shared.state().joins.remove(&key);
            if let Err(reason) = result {
                shared.emit(HostEvent::JoinFailed {
                    server,
                    console: address,
                    reason,
                });
            }
        });
    }

    async fn join(
        self: &Arc<Self>,
        world: u64,
        console: u64,
        from: SocketAddr,
        offer: Signal,
        signals: mpsc::UnboundedReceiver<Signal>,
        on_transfer: impl Fn(),
    ) -> Result<(), JoinError> {
        let io_error = |error: io::Error| JoinError::Io(error.to_string());
        let socket = UdpSocket::bind((Ipv4Addr::UNSPECIFIED, 0))
            .await
            .map_err(io_error)?;
        let port = socket.local_addr().map_err(io_error)?.port();
        let local = SocketAddr::new(route_to(from).map_err(io_error)?, port);

        let answered = OfferPolicy::new(IceMode::Full)
            .with_inferred_peer_candidates(true)
            .with_establish_deadline(CONNECT_WITHIN)
            .admit(&offer, Some(from), SystemTime::now())
            .and_then(|admitted| admitted.answer(local, Instant::now()));
        let answered = match answered {
            Ok(answered) => answered,
            Err(error) => {
                let refusal =
                    Signal::error(offer.connection_id, error.code(), offer.network_id.clone());
                self.send_signal(world, console, &refusal).await;
                return Err(JoinError::Offer(error.to_string()));
            }
        };
        tracing::debug!(console = %from, answering_from = %local, offered = ?candidates(&offer.data), "join requested");
        for signal in &answered.signals {
            self.send_signal(world, console, signal).await;
        }

        let server = &self.worlds[&world].server;
        let mut handshake = Handshake::new(server.host.clone(), server.port);
        let result = tokio::time::timeout(
            JOIN_WITHIN,
            serve(
                socket,
                answered.connection,
                &mut handshake,
                signals,
                on_transfer,
            ),
        )
        .await
        .unwrap_or(Err(JoinError::Interrupted))
        .map_err(|error| error.with_version(handshake.protocol()));
        if result == Err(JoinError::NoConnection) {
            let failure = Signal::error(
                offer.connection_id,
                SignalErrorCode::FailedToCreatePeerConnection,
                offer.network_id,
            );
            self.send_signal(world, console, &failure).await;
        }
        result
    }

    /// Sends a signal and, if the console supports it, repeats it until the receipt arrives.
    async fn send_signal(self: &Arc<Self>, world: u64, console: u64, signal: &Signal) {
        let text = signal.to_string();
        if text.len() > discovery::MAX_SIGNAL_LEN {
            tracing::warn!(
                len = text.len(),
                "signal too long, the console may discard it"
            );
        }
        let (target, receipt) = {
            let mut state = self.state();
            let Some(target) = state.consoles.get(&console).copied() else {
                return;
            };
            let receipt = target.reliable.then(|| {
                state.sequence += 1;
                let receipt = Receipt {
                    nonce: self.nonce,
                    sequence: state.sequence,
                };
                state.unconfirmed.insert((console, receipt));
                receipt
            });
            (target, receipt)
        };
        let body = Body::Signal {
            recipient: console,
            receipt,
            text,
        };
        self.send(world, &body, target.address).await;

        let Some(receipt) = receipt else { return };
        let shared = Arc::downgrade(self);
        tokio::spawn(async move {
            for wait in RESEND {
                tokio::time::sleep(Duration::from_millis(wait)).await;
                let Some(shared) = shared.upgrade() else {
                    return;
                };
                if !shared.state().unconfirmed.contains(&(console, receipt)) {
                    return;
                }
                shared.send(world, &body, target.address).await;
            }
            if let Some(shared) = shared.upgrade()
                && shared.state().unconfirmed.remove(&(console, receipt))
            {
                tracing::debug!(
                    sequence = receipt.sequence,
                    "the console did not confirm the answer"
                );
            }
        });
    }
}

/// Carries a connection forward until the transfer is delivered.
async fn serve(
    socket: UdpSocket,
    mut connection: Connection,
    handshake: &mut Handshake,
    mut signals: mpsc::UnboundedReceiver<Signal>,
    on_transfer: impl Fn(),
) -> Result<(), JoinError> {
    let mut buffer = vec![0; 65_535];
    let mut wake = Instant::now();
    let mut ready = false;
    let mut leave_at: Option<Instant> = None;
    loop {
        if leave_at.is_some_and(|at| Instant::now() >= at) {
            return Ok(());
        }
        let deadline = leave_at.map_or(wake, |at| at.min(wake));
        let input = tokio::select! {
            received = socket.recv_from(&mut buffer) => match received {
                Ok((len, from)) => {
                    ConnectionInput::Packet(buffer[..len].into(), from, Instant::now())
                }
                Err(error) => {
                    tracing::debug!(%error, "receiving failed");
                    continue;
                }
            },
            Some(signal) = signals.recv() => {
                if signal.signal_type == SignalType::Error {
                    tracing::debug!(code = signal.data, "the console aborted");
                    return if leave_at.is_some() { Ok(()) } else { Err(JoinError::Interrupted) };
                }
                ConnectionInput::Signal(signal, Instant::now())
            }
            () = tokio::time::sleep_until(deadline.into()) => ConnectionInput::Timeout(Instant::now()),
        };
        if let Err(error) = connection.handle(input) {
            tracing::debug!(%error, "data ignored");
        }
        while let Some(output) = connection.poll() {
            match output {
                SessionOutput::Send(data, to) => {
                    if let Err(error) = socket.send_to(&data, to).await {
                        tracing::debug!(%to, %error, "sending failed");
                    }
                }
                SessionOutput::Wait(wait) => {
                    wake = Instant::now() + wait.min(Duration::from_secs(1));
                }
                SessionOutput::Event(SessionEvent::Ready) => {
                    tracing::debug!(with = ?connection.remote_addr(), "WebRTC link ready");
                    ready = true;
                }
                SessionOutput::Event(SessionEvent::Failed) => {
                    // After the transfer it is the console that leaves: that is the expected ending.
                    return match (leave_at, ready) {
                        (Some(_), _) => Ok(()),
                        (None, true) => Err(JoinError::Interrupted),
                        (None, false) => Err(JoinError::NoConnection),
                    };
                }
                SessionOutput::Message(Channel::Unreliable, _) => {}
                SessionOutput::Message(Channel::Reliable, data) => {
                    let replies = handshake
                        .on_message(&data)
                        .map_err(|error| JoinError::Protocol(error.to_string()))?;
                    for reply in replies {
                        connection
                            .handle(ConnectionInput::Send(
                                Channel::Reliable,
                                Bytes::from(reply),
                                Instant::now(),
                            ))
                            .map_err(|error| JoinError::Protocol(error.to_string()))?;
                    }
                    if handshake.is_transferred() && leave_at.is_none() {
                        tracing::debug!("transfer sent");
                        on_transfer();
                        leave_at = Some(Instant::now() + LINGER);
                    }
                }
            }
        }
    }
}

/// The addresses offered by the console, without the credentials that come with them.
fn candidates(sdp: &str) -> Vec<String> {
    sdp.lines()
        .filter_map(|line| line.trim().strip_prefix("a=candidate:"))
        .filter_map(|line| {
            let mut fields = line.split(' ').skip(4);
            Some(format!("{}:{}", fields.next()?, fields.next()?))
        })
        .collect()
}

fn lock<T>(mutex: &Mutex<T>) -> MutexGuard<'_, T> {
    mutex.lock().unwrap_or_else(PoisonError::into_inner)
}

fn bind(port: u16) -> io::Result<UdpSocket> {
    let socket = Socket::new(Domain::IPV4, Type::DGRAM, Some(Protocol::UDP))?;
    socket.set_broadcast(true)?;
    socket.set_nonblocking(true)?;
    socket.bind(&SocketAddr::from((Ipv4Addr::UNSPECIFIED, port)).into())?;
    UdpSocket::from_std(socket.into())
}

/// This device's address on the console's network, even with several networks up.
fn route_to(console: SocketAddr) -> io::Result<IpAddr> {
    let probe = std::net::UdpSocket::bind((Ipv4Addr::UNSPECIFIED, 0))?;
    probe.connect(console)?;
    Ok(probe.local_addr()?.ip())
}

/// Stable from one start to the next, so the console recognizes the same world.
fn world_id(server: &ServerAddress) -> u64 {
    let digest = Sha256::digest(server.to_string());
    u64::from_le_bytes(*digest.first_chunk().expect("SHA-256 is 32 bytes long")) | 1
}

fn card(status: &ServerStatus, session_id: &str) -> Vec<u8> {
    let mut data = ServerData::new(status.name.clone(), status.level.clone());
    data.protocol_version = status.protocol;
    data.game_version = status.version.clone();
    data.player_count = status.players;
    data.max_player_count = status.max_players;
    data.game_type = status.game_type;
    data.session_id = session_id.to_owned();
    let mut out = Vec::new();
    data.serialize(&mut out)
        .expect("writing in memory cannot fail");
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_minecraft_newer_than_the_tried_one_is_blamed_for_getting_lost() {
        let newer = Some(NEWEST_TRIED + 1);
        let lost = || JoinError::Interrupted;
        assert_eq!(lost().with_version(newer), JoinError::NewerMinecraft);
        assert_eq!(lost().with_version(Some(NEWEST_TRIED)), lost());
        assert_eq!(lost().with_version(None), lost());
        let unreachable = JoinError::NoConnection;
        assert_eq!(unreachable.clone().with_version(newer), unreachable);
    }
}
