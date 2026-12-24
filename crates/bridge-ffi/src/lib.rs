//! The surface used by the apps: start and stop the host, check a server, receive events.

mod consoles;
mod legal;
mod log;
mod scenery;
mod share;
mod update;
mod words;

use bridge_core::{DEFAULT_PORT, Host, HostConfig, HostEvent, ServerAddress, fetch_status};
use std::sync::{Arc, Mutex, PoisonError};
use std::time::Duration;
use tokio::runtime::Runtime;
use words::Explain;

uniffi::setup_scaffolding!();

/// An error already put into words, ready to be shown.
#[derive(Debug, thiserror::Error, uniffi::Error)]
#[uniffi(flat_error)]
pub enum BridgeError {
    #[error("{0}")]
    Failed(String),
}

impl BridgeError {
    fn new(error: impl Explain) -> Self {
        Self::Failed(error.explain())
    }
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct ServerInfo {
    pub name: String,
    pub version: String,
    pub players: i32,
    pub max_players: i32,
    /// The server answers over HTTPS with a valid certificate.
    pub secure: bool,
}

impl From<bridge_core::ServerStatus> for ServerInfo {
    fn from(status: bridge_core::ServerStatus) -> Self {
        Self {
            name: plain_text(&status.name),
            version: status.version,
            players: status.players,
            max_players: status.max_players,
            secure: status.secure,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Enum)]
pub enum BridgeEvent {
    ServerOnline {
        server: String,
        info: ServerInfo,
    },
    ServerOffline {
        server: String,
        message: String,
    },
    ConsoleFound {
        address: String,
    },
    Joining {
        server: String,
        console: String,
    },
    Transferred {
        server: String,
        console: String,
    },
    JoinFailed {
        server: String,
        console: String,
        message: String,
    },
    /// The permission for the local network is missing.
    LocalNetworkBlocked,
}

impl From<HostEvent> for BridgeEvent {
    fn from(event: HostEvent) -> Self {
        match event {
            HostEvent::ServerOnline { server, status } => Self::ServerOnline {
                server: server.to_string(),
                info: status.into(),
            },
            HostEvent::ServerOffline { server, reason } => Self::ServerOffline {
                server: server.to_string(),
                message: reason.explain(),
            },
            HostEvent::ConsoleFound { address } => Self::ConsoleFound {
                address: address.to_string(),
            },
            HostEvent::Joining { server, console } => Self::Joining {
                server: server.to_string(),
                console: console.to_string(),
            },
            HostEvent::Transferred { server, console } => Self::Transferred {
                server: server.to_string(),
                console: console.to_string(),
            },
            HostEvent::LocalNetworkBlocked => Self::LocalNetworkBlocked,
            HostEvent::JoinFailed {
                server,
                console,
                reason,
            } => Self::JoinFailed {
                server: server.to_string(),
                console: console.to_string(),
                message: reason.explain(),
            },
        }
    }
}

/// Receives what happens. Called from the core's threads, never from the interface's.
#[uniffi::export(with_foreign)]
pub trait BridgeListener: Send + Sync {
    fn on_event(&self, event: BridgeEvent);
    /// A line of the technical log, for diagnosis.
    fn on_log(&self, line: String);
}

/// A running host.
#[derive(uniffi::Object)]
pub struct Bridge {
    running: Mutex<Option<(Runtime, Host)>>,
}

#[uniffi::export]
impl Bridge {
    /// With `sweep` it announces to the whole network, for devices that do not receive broadcasts.
    #[uniffi::constructor]
    pub fn start(
        servers: Vec<String>,
        sweep: bool,
        listener: Arc<dyn BridgeListener>,
    ) -> Result<Arc<Self>, BridgeError> {
        log::forward_to(listener.clone());
        let servers = servers
            .iter()
            .map(|server| server.parse())
            .collect::<Result<Vec<ServerAddress>, _>>()
            .map_err(BridgeError::new)?;
        let mut config = HostConfig::new(servers);
        config.sweep = sweep;
        let runtime = runtime()?;
        let (host, mut events) = runtime
            .block_on(Host::start(config))
            .map_err(BridgeError::new)?;
        runtime.spawn(async move {
            while let Some(event) = events.recv().await {
                listener.on_event(event.into());
            }
        });
        Ok(Arc::new(Self {
            running: Mutex::new(Some((runtime, host))),
        }))
    }

    /// Stops announcing. Calling it more than once has no effect.
    pub fn stop(&self) {
        let running = self
            .running
            .lock()
            .unwrap_or_else(PoisonError::into_inner)
            .take();
        if let Some((runtime, host)) = running {
            drop(host);
            runtime.shutdown_timeout(Duration::from_millis(500));
        }
    }
}

/// Checks address and port and joins them in full form. Without a port 19132 applies.
#[uniffi::export]
pub fn join_address(host: &str, port: &str) -> Result<String, BridgeError> {
    ServerAddress::from_parts(host, port)
        .map(|address| address.to_string())
        .map_err(BridgeError::new)
}

/// An address split the way the app's fields are.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct AddressParts {
    pub host: String,
    /// Empty if it is the standard one.
    pub port: String,
}

#[uniffi::export]
pub fn split_address(address: &str) -> AddressParts {
    match address.parse::<ServerAddress>() {
        Ok(ServerAddress { host, port }) => AddressParts {
            host,
            port: if port == DEFAULT_PORT {
                String::new()
            } else {
                port.to_string()
            },
        },
        Err(_) => AddressParts {
            host: address.to_owned(),
            port: String::new(),
        },
    }
}

/// Queries a server. Blocks for a few seconds: must be called away from the interface's thread.
#[uniffi::export]
pub fn check_server(address: String) -> Result<ServerInfo, BridgeError> {
    let address: ServerAddress = address.parse().map_err(BridgeError::new)?;
    tokio::runtime::Builder::new_current_thread()
        .enable_all()
        .build()
        .map_err(BridgeError::new)?
        .block_on(fetch_status(&address))
        .map(ServerInfo::from)
        .map_err(BridgeError::new)
}

/// The core's version, to report in the log.
#[uniffi::export]
pub fn core_version() -> String {
    env!("CARGO_PKG_VERSION").to_owned()
}

/// Server names may contain color codes: “§aHome” must become “Home”.
fn plain_text(name: &str) -> String {
    let mut letters = name.chars();
    let mut plain = String::new();
    while let Some(letter) = letters.next() {
        if letter == '§' {
            letters.next();
        } else if !letter.is_control() {
            plain.push(letter);
        }
    }
    plain.trim().to_owned()
}

fn runtime() -> Result<Runtime, BridgeError> {
    tokio::runtime::Builder::new_multi_thread()
        .worker_threads(2)
        .enable_all()
        .build()
        .map_err(BridgeError::new)
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::mpsc;

    struct Recorder(Mutex<mpsc::Sender<BridgeEvent>>);

    impl BridgeListener for Recorder {
        fn on_event(&self, event: BridgeEvent) {
            let _ = self.0.lock().unwrap().send(event);
        }
        fn on_log(&self, _line: String) {}
    }

    #[test]
    fn starts_reports_and_stops() {
        let (sender, events) = mpsc::channel();
        let listener = Arc::new(Recorder(Mutex::new(sender)));
        let bridge = Bridge::start(vec!["127.0.0.1:1".into()], false, listener.clone()).unwrap();
        let event = events.recv_timeout(Duration::from_secs(10)).unwrap();
        assert!(matches!(event, BridgeEvent::ServerOffline { .. }));

        bridge.stop();
        bridge.stop();
        // Stopping frees the port: it must be able to start again right away.
        Bridge::start(vec!["127.0.0.1:1".into()], true, listener)
            .unwrap()
            .stop();
    }

    #[test]
    fn a_wrong_address_is_explained() {
        assert_eq!(join_address(" Home.net ", "").unwrap(), "home.net:19132");
        let error = join_address("home.net", "x").unwrap_err();
        // Another test may be trying out Italian at this very moment.
        assert!(error.to_string().contains("“x”") || error.to_string().contains("«x»"));
    }

    #[test]
    fn splits_an_address_into_the_two_fields() {
        let parts = |address| {
            let AddressParts { host, port } = split_address(address);
            (host, port)
        };
        assert_eq!(parts("home.net:19132"), ("home.net".into(), "".into()));
        assert_eq!(parts("home.net:19140"), ("home.net".into(), "19140".into()));
    }

    #[test]
    fn removes_colors_from_the_name() {
        assert_eq!(plain_text("§l§aHome §r§7of all\n"), "Home of all");
        assert_eq!(plain_text("Home§"), "Home");
    }
}
