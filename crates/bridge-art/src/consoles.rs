//! The consoles that stand on the bridge. Generic shapes: nobody's logo is drawn here.

use crate::canvas::{Canvas, Dice};

/// What the user plays on. It only changes words and drawings: every console gets through.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub enum Console {
    Xbox,
    PlayStation,
    Switch,
}

/// A rectangle of the drawing. `x` starts from the console's left side, `y` from the floor it stands
/// on, so it is negative.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct Patch {
    pub x: i32,
    pub y: i32,
    pub width: i32,
    pub height: i32,
    /// 0xRRGGBB.
    pub color: u32,
}

const fn patch(x: i32, y: i32, width: i32, height: i32, color: u32) -> Patch {
    Patch {
        x,
        y,
        width,
        height,
        color,
    }
}

const WHITE: u32 = 0xE9EEF3;
const BRIGHT: u32 = 0xFFFFFF;
const SHADE: u32 = 0xC3CDD8;
const DARK: u32 = 0x141A25;
const FOOT: u32 = 0x2A3240;
const GLOW: u32 = 0x4FA3FF;
const ON: u32 = 0x4FD39B;

const XBOX: [Patch; 4] = [
    patch(0, -12, 19, 12, WHITE),
    patch(0, -12, 19, 1, BRIGHT),
    patch(0, -2, 19, 2, SHADE),
    patch(3, -9, 9, 1, 0x8896A6),
];

const PLAYSTATION: [Patch; 19] = [
    patch(4, -18, 3, 17, DARK),
    patch(4, -18, 3, 1, 0x3A4454),
    patch(0, -20, 4, 19, WHITE),
    patch(0, -20, 4, 1, BRIGHT),
    patch(0, -19, 1, 18, SHADE),
    patch(0, -2, 4, 1, SHADE),
    patch(7, -20, 4, 19, WHITE),
    patch(7, -20, 4, 1, BRIGHT),
    patch(10, -19, 1, 18, SHADE),
    patch(7, -2, 4, 1, SHADE),
    patch(4, -16, 1, 11, GLOW),
    patch(6, -16, 1, 11, GLOW),
    patch(2, -1, 7, 1, FOOT),
    // The controller next to it.
    patch(13, -5, 5, 1, BRIGHT),
    patch(12, -4, 7, 2, WHITE),
    patch(12, -2, 2, 2, SHADE),
    patch(17, -2, 2, 2, SHADE),
    patch(14, -4, 3, 1, GLOW),
    patch(14, -3, 3, 1, DARK),
];

const SWITCH: [Patch; 16] = [
    patch(4, -12, 11, 11, DARK),
    patch(5, -11, 9, 8, 0x2A6F8F),
    patch(5, -11, 9, 2, 0x3F8FB0),
    patch(5, -5, 9, 2, 0x4FAE8B),
    patch(8, -7, 2, 2, 0xFFB36B),
    patch(0, -12, 4, 12, 0x24B4D8),
    patch(0, -12, 4, 1, 0x63D3EE),
    patch(1, -10, 2, 2, 0x0F4A5C),
    patch(1, -5, 1, 1, 0x0F4A5C),
    patch(2, -4, 1, 1, 0x0F4A5C),
    patch(15, -12, 4, 12, 0xFF5A4F),
    patch(15, -12, 4, 1, 0xFF8A80),
    patch(16, -10, 1, 1, 0x7A1F1A),
    patch(17, -9, 1, 1, 0x7A1F1A),
    patch(16, -6, 2, 2, 0x7A1F1A),
    patch(4, -1, 11, 1, FOOT),
];

impl Console {
    pub const ALL: [Self; 3] = [Self::Xbox, Self::PlayStation, Self::Switch];

    /// How wide the drawing of every console is.
    pub const WIDTH: i32 = 19;

    /// The whole name, for whoever is choosing.
    pub fn name(self) -> &'static str {
        match self {
            Self::Switch => "Nintendo Switch",
            _ => self.short_name(),
        }
    }

    /// The name inside a sentence.
    pub fn short_name(self) -> &'static str {
        match self {
            Self::Xbox => "Xbox",
            Self::PlayStation => "PlayStation",
            Self::Switch => "Switch",
        }
    }

    /// What the console's maker asks for to play online.
    pub fn subscription(self) -> &'static str {
        match self {
            Self::Xbox => "Xbox Game Pass",
            Self::PlayStation => "PlayStation Plus",
            Self::Switch => "Nintendo Switch Online",
        }
    }

    /// The first version of Minecraft whose LAN games we can appear in.
    pub fn minecraft(self) -> &'static str {
        match self {
            Self::Switch => "26.70",
            _ => "26.60",
        }
    }

    /// The drawing without its light, to be painted in order.
    pub fn patches(self) -> &'static [Patch] {
        match self {
            Self::Xbox => &XBOX,
            Self::PlayStation => &PLAYSTATION,
            Self::Switch => &SWITCH,
        }
    }

    /// The light that tells how far things are. Its colour here is the one of a console that is on.
    pub fn light(self) -> Patch {
        match self {
            Self::Xbox => patch(14, -9, 2, 2, ON),
            Self::PlayStation => patch(5, -14, 1, 4, ON),
            Self::Switch => patch(8, -2, 3, 1, ON),
        }
    }

    /// The icon as rows of text: every `#` is a pixel.
    pub fn icon(self) -> &'static [&'static str] {
        match self {
            Self::Xbox => &[
                "###########",
                "#.........#",
                "#.####..#.#",
                "#.........#",
                "###########",
            ],
            Self::PlayStation => &[
                "...########",
                "..########.",
                "...........",
                ".########..",
                "########...",
            ],
            Self::Switch => &[
                "###.#######.###",
                "#.#.#.....#.###",
                "###.#.....#.#.#",
                "###.#.....#.###",
                "###.#######.###",
            ],
        }
    }

    /// The console on its own hill, towards the right: the apps write its name at the bottom left.
    /// The same format as [`crate::Scenery::render`].
    pub fn render(self, width: u32, height: u32) -> Vec<u8> {
        let mut canvas = Canvas::new(width.clamp(1, 1024), height.clamp(1, 1024));
        self.draw(&mut canvas);
        canvas.into_rgba()
    }

    fn draw(self, c: &mut Canvas) {
        const BLOCK: i32 = 5;
        let dice = &mut Dice::new(self as u32 + 3);
        let floor = (c.h - 14).max(c.h / 2);
        let left = (c.w - 30).max((c.w - Self::WIDTH) / 2);
        c.sky_above(
            floor,
            match self {
                Self::Xbox => &[0x0F1F26, 0x1D5A48, 0x8FD67A],
                Self::PlayStation => &[0x101733, 0x24408F, 0x7FB6FF],
                Self::Switch => &[0x24142E, 0x7A2E55, 0xFF9A7A],
            },
        );
        for _ in 0..c.x(0.4) {
            let (x, y) = (dice.below(c.w), dice.below((floor * 3 / 5).max(1)));
            let glow = 0.3 + 0.2 * f64::from(dice.below(3));
            let hidden = (left - 1..=left + Self::WIDTH).contains(&x) && y >= floor - 22;
            if !hidden {
                c.glaze(x, y, 1, 1, 0xDBE7F3, glow);
            }
        }
        for y in (floor..c.h).step_by(BLOCK as usize) {
            for x in (-2..c.w).step_by(BLOCK as usize) {
                if y == floor {
                    c.rect(x, y, BLOCK, 3, 0x4FAE8B);
                    c.rect(x, y, BLOCK, 1, 0x7ED3B1);
                    c.rect(x, y + 3, BLOCK, 2, 0x39465A);
                    c.dot(x + dice.below(BLOCK), y + 3, 0x4FAE8B);
                } else {
                    let stone = dice.pick(&[0x39465A, 0x334053, 0x3F4D62, 0x2E3A4C]);
                    c.rect(x, y, BLOCK, BLOCK, stone);
                    c.rect(x, y, BLOCK, 1, 0x4C5B72);
                }
            }
        }
        for part in self.patches().iter().chain([&self.light()]) {
            c.rect(
                left + part.x,
                floor + part.y,
                part.width,
                part.height,
                part.color,
            );
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn every_console_stays_in_its_place() {
        for console in Console::ALL {
            for part in console.patches().iter().chain([&console.light()]) {
                assert!(part.x >= 0 && part.x + part.width <= Console::WIDTH);
                assert!(part.y >= -20 && part.y + part.height <= 0, "{part:?}");
            }
            let widths = console.icon().iter().map(|row| row.len());
            assert!(
                widths
                    .clone()
                    .all(|width| Some(width) == widths.clone().next())
            );
        }
    }

    #[test]
    fn cards_draw_at_any_size() {
        for console in Console::ALL {
            for (width, height) in [(94, 48), (240, 40), (20, 20), (1, 1)] {
                let pixels = console.render(width, height);
                assert_eq!(pixels.len(), (width * height * 4) as usize);
                assert_eq!(pixels, console.render(width, height));
            }
        }
    }
}
