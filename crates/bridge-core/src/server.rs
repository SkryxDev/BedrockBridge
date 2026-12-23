//! Address and status of a remote server.

use serde::Deserialize;
use std::fmt;
use std::str::FromStr;
use std::time::Duration;

pub const DEFAULT_PORT: u16 = 19132;
const TIMEOUT: Duration = Duration::from_secs(5);
const MAX_BODY: u64 = 64 * 1024;

/// Where a server is: what the user types in the app.
#[derive(Debug, Clone, PartialEq, Eq, Hash)]
pub struct ServerAddress {
    pub host: String,
    pub port: u16,
}

#[derive(Debug, Clone, PartialEq, Eq, thiserror::Error)]
pub enum AddressError {
    #[error("the server address is missing")]
    Empty,
    #[error("“{0}” is not a valid address: write it like play.example.com")]
    InvalidHost(String),
    #[error("“{0}” is not a valid port: use a number between 1 and 65535")]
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
    /// Address and port typed in two fields. Without a port the standard one applies, unless it is
    /// already in the address.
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

/// What the server says about itself at `GET /v1/join`.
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
    /// True if the server answered over HTTPS with a valid certificate, as Xbox 26.70 wants.
    #[serde(skip)]
    pub secure: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, thiserror::Error)]
pub enum StatusError {
    #[error("the server is not answering: is it on, and is the TCP port open?")]
    Unreachable,
    #[error("the server answers but does not accept NetherNet, needed from version 26.60")]
    NotNetherNet,
}

/// Asks the server for its status, over HTTPS first and then HTTP.
pub async fn fetch_status(address: &ServerAddress) -> Result<ServerStatus, StatusError> {
    let ask = |scheme: &'static str| {
        let url = format!("{scheme}://{address}/v1/join");
        async move {
            tokio::task::spawn_blocking(move || request(&url))
                .await
                .unwrap_or(Err(StatusError::Unreachable))
        }
    };
    // In parallel: some servers leave the HTTPS request hanging until it times out.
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
        tracing::debug!(url, %error, "status unavailable");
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
    fn accepts_addresses_the_way_people_write_them() {
        for (input, host, port) in [
            ("play.example.com", "play.example.com", 19132),
            ("  Play.Example.com:19133 ", "play.example.com", 19133),
            ("192.168.1.20:1", "192.168.1.20", 1),
        ] {
            let address: ServerAddress = input.parse().unwrap();
            assert_eq!((address.host.as_str(), address.port), (host, port));
        }
    }

    #[test]
    fn explains_what_is_wrong_with_an_address() {
        let parse = |s: &str| s.parse::<ServerAddress>().unwrap_err();
        assert_eq!(parse("  "), AddressError::Empty);
        assert_eq!(parse("a.it:0"), AddressError::InvalidPort("0".into()));
        assert_eq!(
            parse("a.it:70000"),
            AddressError::InvalidPort("70000".into())
        );
        for bad in ["a server", "a.it/path", ":19132"] {
            assert_eq!(parse(bad), AddressError::InvalidHost(bad.into()));
        }
    }

    #[test]
    fn joins_address_and_port() {
        let join = |host: &str, port: &str| {
            ServerAddress::from_parts(host, port).map(|address| address.to_string())
        };
        assert_eq!(join("Home.net", "").unwrap(), "home.net:19132");
        assert_eq!(join("home.net", " 19140 ").unwrap(), "home.net:19140");
        assert_eq!(join("home.net:19140", "").unwrap(), "home.net:19140");
        assert_eq!(join("", "19132").unwrap_err(), AddressError::Empty);
        assert_eq!(
            join("home.net", "0").unwrap_err(),
            AddressError::InvalidPort("0".into())
        );
        assert_eq!(
            join("home.net:1", "2").unwrap_err(),
            AddressError::InvalidHost("home.net:1".into())
        );
    }

    #[test]
    fn reads_both_bds_and_geyser() {
        let bds = r#"{"name":"Home","protocol":2259,"version":"1.26.70","level":"World","players":1,"maxPlayers":10,"gameType":0}"#;
        let geyser = r#"{"dataVersion":7,"name":"Home","protocol":2259,"version":"26.70","level":"World","players":1,"maxPlayers":10,"gameType":0,"editor":false,"onlineAuth":true,"nonce":"x","transportLayer":2,"connection":4}"#;
        for json in [bds, geyser] {
            let status: ServerStatus = serde_json::from_str(json).unwrap();
            assert_eq!((status.name.as_str(), status.max_players), ("Home", 10));
        }
    }
}
