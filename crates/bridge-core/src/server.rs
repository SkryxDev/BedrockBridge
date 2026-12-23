//! Indirizzo e stato di un server remoto.

use serde::Deserialize;
use std::fmt;
use std::str::FromStr;
use std::time::Duration;

pub const DEFAULT_PORT: u16 = 19132;
const TIMEOUT: Duration = Duration::from_secs(5);
const MAX_BODY: u64 = 64 * 1024;

/// Dove si trova un server: ciò che l'utente scrive nell'app.
#[derive(Debug, Clone, PartialEq, Eq, Hash)]
pub struct ServerAddress {
    pub host: String,
    pub port: u16,
}

#[derive(Debug, Clone, PartialEq, Eq, thiserror::Error)]
pub enum AddressError {
    #[error("manca l'indirizzo del server")]
    Empty,
    #[error("«{0}» non è un indirizzo valido: scrivilo come play.esempio.it")]
    InvalidHost(String),
    #[error("«{0}» non è una porta valida: usa un numero tra 1 e 65535")]
    InvalidPort(String),
}

impl FromStr for ServerAddress {
    type Err = AddressError;

    fn from_str(input: &str) -> Result<Self, Self::Err> {
        let input = input.trim();
        let (host, port) = match input.split_once(':') {
            Some((host, port)) => {
                let parsed = port.parse().ok().filter(|p| *p != 0);
                (
                    host,
                    parsed.ok_or_else(|| AddressError::InvalidPort(port.into())),
                )
            }
            None => (input, Ok(DEFAULT_PORT)),
        };
        if input.is_empty() {
            return Err(AddressError::Empty);
        }
        let valid = |c: char| c.is_ascii_alphanumeric() || matches!(c, '.' | '-' | '_');
        if host.is_empty() || host.len() > 253 || !host.chars().all(valid) {
            return Err(AddressError::InvalidHost(input.into()));
        }
        Ok(Self {
            host: host.to_ascii_lowercase(),
            port: port?,
        })
    }
}

impl ServerAddress {
    /// Indirizzo e porta scritti in due campi. Senza porta vale quella standard, a meno che non sia
    /// già nell'indirizzo.
    pub fn from_parts(host: &str, port: &str) -> Result<Self, AddressError> {
        let port = port.trim();
        if port.is_empty() {
            return host.parse();
        }
        let address: Self = host.parse()?;
        if host.contains(':') {
            return Err(AddressError::InvalidHost(host.trim().into()));
        }
        match port.parse() {
            Ok(port) if port != 0 => Ok(Self { port, ..address }),
            _ => Err(AddressError::InvalidPort(port.into())),
        }
    }
}

impl fmt::Display for ServerAddress {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        write!(f, "{}:{}", self.host, self.port)
    }
}

/// Ciò che il server dice di sé con `GET /v1/join`.
#[derive(Debug, Clone, PartialEq, Eq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ServerStatus {
    pub name: String,
    pub protocol: u32,
    pub version: String,
    #[serde(default)]
    pub level: String,
    #[serde(default)]
    pub players: i32,
    #[serde(default)]
    pub max_players: i32,
    #[serde(default)]
    pub game_type: u8,
    /// Vero se il server ha risposto in HTTPS con un certificato valido, come vuole Xbox 26.70.
    #[serde(skip)]
    pub secure: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, thiserror::Error)]
pub enum StatusError {
    #[error("il server non risponde: è acceso e la porta TCP è aperta?")]
    Unreachable,
    #[error("il server risponde ma non accetta NetherNet, che serve dalla versione 26.60")]
    NotNetherNet,
}

/// Chiede lo stato al server, prima in HTTPS e poi in HTTP.
pub async fn fetch_status(address: &ServerAddress) -> Result<ServerStatus, StatusError> {
    let ask = |scheme: &'static str| {
        let url = format!("{scheme}://{address}/v1/join");
        async move {
            tokio::task::spawn_blocking(move || request(&url))
                .await
                .unwrap_or(Err(StatusError::Unreachable))
        }
    };
    // In parallelo: alcuni server lasciano appesa la richiesta HTTPS fino alla scadenza.
    let (secure, plain) = tokio::join!(ask("https"), ask("http"));
    match (secure, plain) {
        (Ok(status), _) => Ok(ServerStatus {
            secure: true,
            ..status
        }),
        (Err(_), Ok(status)) => Ok(status),
        (Err(StatusError::NotNetherNet), _) | (_, Err(StatusError::NotNetherNet)) => {
            Err(StatusError::NotNetherNet)
        }
        _ => Err(StatusError::Unreachable),
    }
}

fn request(url: &str) -> Result<ServerStatus, StatusError> {
    let agent: ureq::Agent = ureq::Agent::config_builder()
        .timeout_global(Some(TIMEOUT))
        .max_redirects(0)
        .build()
        .into();
    let mut response = agent.get(url).call().map_err(|error| {
        tracing::debug!(url, %error, "stato non disponibile");
        match error {
            ureq::Error::StatusCode(_) => StatusError::NotNetherNet,
            _ => StatusError::Unreachable,
        }
    })?;
    let body = response
        .body_mut()
        .with_config()
        .limit(MAX_BODY)
        .read_to_string()
        .map_err(|_| StatusError::NotNetherNet)?;
    serde_json::from_str(&body).map_err(|_| StatusError::NotNetherNet)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn accetta_gli_indirizzi_come_li_scrive_una_persona() {
        for (input, host, port) in [
            ("play.esempio.it", "play.esempio.it", 19132),
            ("  Play.Esempio.it:19133 ", "play.esempio.it", 19133),
            ("192.168.1.20:1", "192.168.1.20", 1),
        ] {
            let address: ServerAddress = input.parse().unwrap();
            assert_eq!((address.host.as_str(), address.port), (host, port));
        }
    }

    #[test]
    fn spiega_cosa_non_va_in_un_indirizzo() {
        let parse = |s: &str| s.parse::<ServerAddress>().unwrap_err();
        assert_eq!(parse("  "), AddressError::Empty);
        assert_eq!(parse("a.it:0"), AddressError::InvalidPort("0".into()));
        assert_eq!(
            parse("a.it:70000"),
            AddressError::InvalidPort("70000".into())
        );
        for bad in ["un server", "a.it/percorso", ":19132"] {
            assert_eq!(parse(bad), AddressError::InvalidHost(bad.into()));
        }
    }

    #[test]
    fn unisce_indirizzo_e_porta() {
        let join = |host: &str, port: &str| {
            ServerAddress::from_parts(host, port).map(|address| address.to_string())
        };
        assert_eq!(join("Casa.it", "").unwrap(), "casa.it:19132");
        assert_eq!(join("casa.it", " 19140 ").unwrap(), "casa.it:19140");
        assert_eq!(join("casa.it:19140", "").unwrap(), "casa.it:19140");
        assert_eq!(join("", "19132").unwrap_err(), AddressError::Empty);
        assert_eq!(
            join("casa.it", "0").unwrap_err(),
            AddressError::InvalidPort("0".into())
        );
        assert_eq!(
            join("casa.it:1", "2").unwrap_err(),
            AddressError::InvalidHost("casa.it:1".into())
        );
    }

    #[test]
    fn legge_sia_bds_sia_geyser() {
        let bds = r#"{"name":"Casa","protocol":2259,"version":"1.26.70","level":"Mondo","players":1,"maxPlayers":10,"gameType":0}"#;
        let geyser = r#"{"dataVersion":7,"name":"Casa","protocol":2259,"version":"26.70","level":"Mondo","players":1,"maxPlayers":10,"gameType":0,"editor":false,"onlineAuth":true,"nonce":"x","transportLayer":2,"connection":4}"#;
        for json in [bds, geyser] {
            let status: ServerStatus = serde_json::from_str(json).unwrap();
            assert_eq!((status.name.as_str(), status.max_players), ("Casa", 10));
        }
    }
}
