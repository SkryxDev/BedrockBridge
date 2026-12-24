//! News about the app itself.

use crate::BridgeError;
use std::path::Path;
use std::sync::Arc;

/// A release newer than the running app.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Update {
    pub version: String,
    /// The page that tells what is new.
    pub page: String,
    /// The Android package, if the release has one.
    pub apk: Option<Package>,
}

/// A file of a release.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Package {
    pub url: String,
    pub size: u64,
    /// Its SHA-256 in hexadecimal, if GitHub tells it.
    pub sha256: Option<String>,
}

/// Follows a download. Called from the thread that is downloading.
#[uniffi::export(with_foreign)]
pub trait DownloadListener: Send + Sync {
    /// The bytes so far. Answering `false` cancels.
    fn on_progress(&self, done: u64) -> bool;
}

/// Asks GitHub whether there is a release newer than `current`. Blocks for a few seconds: must be
/// called away from the interface's thread.
#[uniffi::export]
pub fn find_update(current: &str) -> Option<Update> {
    let bridge_core::Update { version, page, apk } = bridge_core::find_update(current)?;
    let apk = apk.map(|bridge_core::Package { url, size, sha256 }| Package { url, size, sha256 });
    Some(Update { version, page, apk })
}

/// Downloads a package to the file `path`. Blocks until the end: must be called away from the
/// interface's thread. The file only exists at the end, whole and checked.
#[uniffi::export]
pub fn download_package(
    package: Package,
    path: &str,
    listener: Arc<dyn DownloadListener>,
) -> Result<(), BridgeError> {
    let Package { url, size, sha256 } = package;
    let package = bridge_core::Package { url, size, sha256 };
    bridge_core::download(&package, Path::new(path), |done| listener.on_progress(done))
        .map_err(BridgeError::new)
}
