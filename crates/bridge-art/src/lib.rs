//! The pixel art of servers and consoles, drawn once for all the apps.

mod canvas;
mod choice;
mod consoles;
mod landscapes;
mod qr;

use canvas::Canvas;
pub use consoles::{Console, Patch};
pub use qr::render_qr;

/// A server's landscape. It is only decoration: the server does not say what its world looks like.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub enum Scenery {
    Reef,
    Cottage,
    SkyIslands,
    Snow,
    Desert,
    Lava,
    City,
    Castle,
    Cherry,
    Space,
}

impl Scenery {
    pub const ALL: [Self; 10] = [
        Self::Reef,
        Self::Cottage,
        Self::SkyIslands,
        Self::Snow,
        Self::Desert,
        Self::Lava,
        Self::City,
        Self::Castle,
        Self::Cherry,
        Self::Space,
    ];

    /// The name to show to whoever is choosing.
    pub fn label(self) -> &'static str {
        match self {
            Self::Reef => "Reef",
            Self::Cottage => "Cottage",
            Self::SkyIslands => "Sky islands",
            Self::Snow => "Snow",
            Self::Desert => "Desert",
            Self::Lava => "Lava",
            Self::City => "City",
            Self::Castle => "Castle",
            Self::Cherry => "Cherry trees",
            Self::Space => "Space",
        }
    }

    /// Chooses the landscape for a new server: from the words in the name first, then from the address.
    /// Avoids the ones already in `used` as long as there are others.
    pub fn choose(name: &str, address: &str, used: &[Self]) -> Self {
        choice::choose(name, address, used)
    }

    /// The drawing, 4 bytes per pixel in the order red, green, blue, opacity. To be enlarged without
    /// smoothing. At the same size it is always identical.
    pub fn render(self, width: u32, height: u32) -> Vec<u8> {
        let mut canvas = Canvas::new(width.clamp(1, 1024), height.clamp(1, 1024));
        landscapes::draw(self, &mut canvas);
        canvas.into_rgba()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn every_landscape_draws_at_any_size() {
        for scenery in Scenery::ALL {
            for (width, height) in [(94, 46), (103, 62), (240, 40), (20, 20), (1, 1)] {
                let pixels = scenery.render(width, height);
                assert_eq!(pixels.len(), (width * height * 4) as usize);
                assert!(pixels.chunks(4).all(|pixel| pixel[3] == 255));
                assert_eq!(pixels, scenery.render(width, height));
            }
        }
    }

    #[test]
    fn the_landscapes_are_all_different() {
        let mut drawings: Vec<_> = Scenery::ALL.map(|scenery| scenery.render(94, 46)).into();
        drawings.sort();
        drawings.dedup();
        assert_eq!(drawings.len(), Scenery::ALL.len());
    }
}
