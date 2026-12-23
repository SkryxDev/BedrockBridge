//! News about the app itself.

/// A release newer than the running app.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Update {
    pub version: String,
    /// The page that tells what is new.
    pub page: String,
    /// The Android package, if the release has one.
    pub apk: Option<String>,
}

/// Asks GitHub whether there is a release newer than `current`. Blocks for a few seconds: must be
/// called away from the interface's thread.
#[uniffi::export]
pub fn find_update(current: &str) -> Option<Update> {
    let bridge_core::Update { version, page, apk } = bridge_core::find_update(current)?;
    Some(Update { version, page, apk })
}
