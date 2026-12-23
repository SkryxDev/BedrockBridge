//! Superficie usata dalle app: avviare e fermare l'host, controllare un server, ricevere eventi.

mod legal;
mod log;
mod scenery;

use bridge_core::{DEFAULT_PORT, Host, HostConfig, HostEvent, ServerAddress, fetch_status};
use std::sync::{Arc, Mutex, PoisonError};
use std::time::Duration;
use tokio::runtime::Runtime;

uniffi::setup_scaffolding!();

/// Un errore già spiegato a parole, pronto da mostrare.
#[derive(Debug, thiserror::Error, uniffi::Error)]
#[uniffi(flat_error)]
pub enum BridgeError {
    #[error("{0}")]
    Failed(String),
}

impl BridgeError {
    fn new(error: impl ToString) -> Self {
        Self::Failed(error.to_string())
    }
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct ServerInfo {
    pub name: String,
    pub version: String,
    pub players: i32,
    pub max_players: i32,
    /// Il server risponde in HTTPS con un certificato valido.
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
    /// Manca il permesso per la rete locale.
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
                message: reason.to_string(),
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
                message: reason.to_string(),
            },
        }
    }
}

/// Riceve ciò che accade. Viene chiamato da thread del core, mai da quello dell'interfaccia.
#[uniffi::export(with_foreign)]
pub trait BridgeListener: Send + Sync {
    fn on_event(&self, event: BridgeEvent);
    /// Una riga del registro tecnico, per la diagnosi.
    fn on_log(&self, line: String);
}

/// Un host in funzione.
#[derive(uniffi::Object)]
pub struct Bridge {
    running: Mutex<Option<(Runtime, Host)>>,
}

#[uniffi::export]
impl Bridge {
    /// Con `sweep` si annuncia a tutta la rete, per i dispositivi che non ricevono i broadcast.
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

    /// Smette di annunciare. Chiamarlo più volte non ha effetto.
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

/// Controlla indirizzo e porta e li unisce in forma completa. Senza porta vale la 19132.
#[uniffi::export]
pub fn join_address(host: &str, port: &str) -> Result<String, BridgeError> {
    ServerAddress::from_parts(host, port)
        .map(|address| address.to_string())
        .map_err(BridgeError::new)
}

/// Un indirizzo diviso come nei campi dell'app.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct AddressParts {
    pub host: String,
    /// Vuota se è quella standard.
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

/// Interroga un server. Blocca per qualche secondo: va chiamato fuori dal thread dell'interfaccia.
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

/// Versione del core, da riportare nel registro.
#[uniffi::export]
pub fn core_version() -> String {
    env!("CARGO_PKG_VERSION").to_owned()
}

/// I nomi dei server possono contenere codici di colore: «§aCasa» deve diventare «Casa».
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
    fn avvia_riferisce_e_si_ferma() {
        let (sender, events) = mpsc::channel();
        let listener = Arc::new(Recorder(Mutex::new(sender)));
        let bridge = Bridge::start(vec!["127.0.0.1:1".into()], false, listener.clone()).unwrap();
        let event = events.recv_timeout(Duration::from_secs(10)).unwrap();
        assert!(matches!(event, BridgeEvent::ServerOffline { .. }));

        bridge.stop();
        bridge.stop();
        // Fermandosi libera la porta: deve poter ripartire subito.
        Bridge::start(vec!["127.0.0.1:1".into()], true, listener)
            .unwrap()
            .stop();
    }

    #[test]
    fn un_indirizzo_sbagliato_e_spiegato() {
        assert_eq!(join_address(" Casa.it ", "").unwrap(), "casa.it:19132");
        let error = join_address("casa.it", "x").unwrap_err();
        assert!(error.to_string().contains("porta"));
    }

    #[test]
    fn divide_un_indirizzo_nei_due_campi() {
        let parts = |address| {
            let AddressParts { host, port } = split_address(address);
            (host, port)
        };
        assert_eq!(parts("casa.it:19132"), ("casa.it".into(), "".into()));
        assert_eq!(parts("casa.it:19140"), ("casa.it".into(), "19140".into()));
    }

    #[test]
    fn toglie_i_colori_dal_nome() {
        assert_eq!(plain_text("§l§aCasa §r§7di tutti\n"), "Casa di tutti");
        assert_eq!(plain_text("Casa§"), "Casa");
    }
}
