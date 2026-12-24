//! Passing a server to someone else.

use crate::BridgeError;

/// A QR code with its empty edge, in the same format as the landscapes.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct QrPicture {
    /// Pixels on each side. To be enlarged without smoothing.
    pub side: u32,
    pub pixels: Vec<u8>,
}

/// The link that adds a server to someone else's app.
#[uniffi::export]
pub fn share_link(address: &str) -> Result<String, BridgeError> {
    let server = address.parse().map_err(BridgeError::new)?;
    Ok(bridge_core::share_link(&server))
}

/// The address inside a shared link, or inside the message that contains it.
#[uniffi::export]
pub fn read_link(text: &str) -> Option<String> {
    bridge_core::read_link(text).map(|server| server.to_string())
}

/// `None` if the text is too long for a code.
#[uniffi::export]
pub fn qr_picture(text: &str) -> Option<QrPicture> {
    let (side, pixels) = bridge_art::render_qr(text)?;
    Some(QrPicture { side, pixels })
}
