//! QR codes in the app's colors.

use qrcodegen::{QrCode, QrCodeEcc};

const DARK: [u8; 4] = [0x10, 0x15, 0x20, 0xFF];
const LIGHT: [u8; 4] = [0xF2, 0xF5, 0xFA, 0xFF];
/// The empty edge that readers need.
const QUIET: i32 = 4;

/// The code with its empty edge, as a square of pixels: its side and 4 bytes per pixel, like the
/// landscapes. `None` if the text is too long.
pub fn render_qr(text: &str) -> Option<(u32, Vec<u8>)> {
    let code = QrCode::encode_text(text, QrCodeEcc::Medium).ok()?;
    let edge = -QUIET..code.size() + QUIET;
    let pixels = edge
        .clone()
        .flat_map(|y| edge.clone().map(move |x| (x, y)))
        .flat_map(|(x, y)| if code.get_module(x, y) { DARK } else { LIGHT })
        .collect();
    Some(((code.size() + 2 * QUIET) as u32, pixels))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn has_an_empty_edge_and_the_corner_squares() {
        let (side, pixels) = render_qr("https://example.com/#play.example.com").unwrap();
        assert_eq!(pixels.len(), (side * side * 4) as usize);
        let dark = |x: u32, y: u32| pixels[((y * side + x) * 4) as usize] == DARK[0];
        assert!((0..side).all(|i| !dark(i, 3) && !dark(3, i)));
        assert!((4..11).all(|i| dark(i, 4) && dark(4, i) && dark(side - 1 - i, 4)));
    }

    #[test]
    fn refuses_what_does_not_fit() {
        assert!(render_qr(&"x".repeat(5000)).is_none());
    }
}
