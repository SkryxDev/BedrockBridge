//! The console the user plays on: names and drawings, the same in every app.

use bridge_art::{Console, Patch};

#[uniffi::remote(Enum)]
pub enum Console {
    Xbox,
    PlayStation,
    Switch,
}

/// A rectangle of the drawing, from the console's left side and from the floor it stands on.
#[uniffi::remote(Record)]
pub struct Patch {
    pub x: i32,
    pub y: i32,
    pub width: i32,
    pub height: i32,
    /// 0xRRGGBB.
    pub color: u32,
}

/// All there is to say and draw about a console.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct ConsoleLook {
    /// The whole name, for whoever is choosing.
    pub name: String,
    /// The name inside a sentence.
    pub short_name: String,
    /// What its maker asks for to play online.
    pub subscription: String,
    /// The first version of Minecraft that works.
    pub minecraft: String,
    /// The drawing without its light, to be painted in order.
    pub patches: Vec<Patch>,
    pub light: Patch,
    /// The icon as rows of text: every `#` is a pixel.
    pub icon: Vec<String>,
}

/// Every console, in the order to offer them.
#[uniffi::export]
pub fn all_consoles() -> Vec<Console> {
    Console::ALL.to_vec()
}

#[uniffi::export]
pub fn console_look(console: Console) -> ConsoleLook {
    ConsoleLook {
        name: console.name().into(),
        short_name: console.short_name().into(),
        subscription: console.subscription().into(),
        minecraft: console.minecraft().into(),
        patches: console.patches().to_vec(),
        light: console.light(),
        icon: console.icon().iter().map(|row| (*row).into()).collect(),
    }
}

/// The console on its own hill, in the same format as the landscapes.
#[uniffi::export]
pub fn render_console(console: Console, width: u32, height: u32) -> Vec<u8> {
    console.render(width, height)
}
