//! The servers' landscapes, the same in every app.

use crate::words::Explain;
use bridge_art::Scenery;

#[uniffi::remote(Enum)]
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

/// Every landscape, in the order to offer them.
#[uniffi::export]
pub fn all_scenery() -> Vec<Scenery> {
    Scenery::ALL.to_vec()
}

/// The name to show to whoever is choosing, in the app's language.
#[uniffi::export]
pub fn scenery_label(scenery: Scenery) -> String {
    scenery.explain()
}

/// The landscape for a new server, different from those already in `used` while there are any left.
#[uniffi::export]
pub fn choose_scenery(name: &str, address: &str, used: Vec<Scenery>) -> Scenery {
    Scenery::choose(name, address, &used)
}

/// The drawing, 4 bytes per pixel: red, green, blue, opacity. To be enlarged without smoothing.
#[uniffi::export]
pub fn render_scenery(scenery: Scenery, width: u32, height: u32) -> Vec<u8> {
    scenery.render(width, height)
}
