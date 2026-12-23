//! I paesaggi dei server, uguali in tutte le app.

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

/// Tutti i paesaggi, nell'ordine in cui proporli.
#[uniffi::export]
pub fn all_scenery() -> Vec<Scenery> {
    Scenery::ALL.to_vec()
}

#[uniffi::export]
pub fn scenery_label(scenery: Scenery) -> String {
    scenery.label().to_owned()
}

/// Il paesaggio per un server nuovo, diverso da quelli già in `used` finché ce ne sono.
#[uniffi::export]
pub fn choose_scenery(name: &str, address: &str, used: Vec<Scenery>) -> Scenery {
    Scenery::choose(name, address, &used)
}

/// Il disegno, 4 byte per pixel: rosso, verde, blu, opacità. Va ingrandito senza sfumature.
#[uniffi::export]
pub fn render_scenery(scenery: Scenery, width: u32, height: u32) -> Vec<u8> {
    scenery.render(width, height)
}
