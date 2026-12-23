//! Il core di BedrockBridge: annuncia server Minecraft Bedrock in LAN e vi trasferisce le console.
//!
//! La logica di rete vive tutta qui. Le app Android e iOS e il programma da terminale avviano un
//! [`Host`] e mostrano i suoi [`HostEvent`].

pub mod discovery;
pub mod handshake;
mod host;
mod neighbours;
mod server;
mod templates;

pub use host::{Host, HostConfig, HostError, HostEvent, JoinError};
pub use server::{
    AddressError, DEFAULT_PORT, ServerAddress, ServerStatus, StatusError, fetch_status,
};
