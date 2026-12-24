//! The core of BedrockBridge: announces Minecraft Bedrock servers on the LAN and transfers consoles
//! to them.
//!
//! All the network logic lives here. The Android and iOS apps and the terminal program start
//! a [`Host`] and show its [`HostEvent`]s.

pub mod discovery;
pub mod handshake;
mod host;
mod neighbours;
mod server;
mod share;
mod templates;
mod update;

pub use host::{Host, HostConfig, HostError, HostEvent, JoinError};
pub use server::{
    AddressError, DEFAULT_PORT, ServerAddress, ServerStatus, StatusError, fetch_status,
};
pub use share::{read_link, share_link};
pub use update::{DownloadError, Package, Update, download, find_update};
