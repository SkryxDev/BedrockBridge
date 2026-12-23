//! I dieci paesaggi. In basso a sinistra e a destra le app scrivono il nome e mettono il pulsante,
//! quindi ciò che conta sta al centro e in alto.

use crate::Scenery;
use crate::canvas::{Canvas, Dice};

const STAR: u32 = 0xDBE7F3;
const MOON: u32 = 0xE9EEF3;
const CRATER: u32 = 0xC3CDD8;
const LEAF: u32 = 0x3B8A6E;
const LEAF_LIGHT: u32 = 0x6CC7A3;
const TRUNK: u32 = 0x5E3F2B;
const LAMP: u32 = 0xFFD98A;

pub(crate) fn draw(scenery: Scenery, c: &mut Canvas) {
    let dice = &mut Dice::new(7);
    match scenery {
        Scenery::Reef => reef(c, dice),
        Scenery::Cottage => cottage(c, dice),
        Scenery::SkyIslands => sky_islands(c, dice),
        Scenery::Snow => snow(c, dice),
        Scenery::Desert => desert(c, dice),
        Scenery::Lava => lava(c, dice),
        Scenery::City => city(c, dice),
        Scenery::Castle => castle(c, dice),
        Scenery::Cherry => cherry(c, dice),
        Scenery::Space => space(c, dice),
    }
}

fn stars(c: &mut Canvas, dice: &mut Dice, density: f64, depth: f64, color: u32) {
    for _ in 0..c.x(density) {
        let (x, y) = (dice.below(c.w), dice.below(c.y(depth).max(1)));
        let glow = 0.3 + dice.roll() * 0.5;
        c.glaze(x, y, 1, 1, color, glow);
    }
}

fn moon(c: &mut Canvas, x: i32, y: i32) {
    c.glaze(x - 1, y - 1, 8, 8, MOON, 0.1);
    c.rect(x, y, 6, 6, MOON);
    c.rect(x + 1, y + 1, 2, 2, CRATER);
    c.dot(x + 4, y + 4, CRATER);
}

/// Una collina fatta di onde: `height` è la riga della cima in una certa colonna.
fn ridge(c: &mut Canvas, color: u32, light: u32, height: impl Fn(f64) -> f64) {
    for x in 0..c.w {
        let y = height(f64::from(x)).round() as i32;
        c.rect(x, y, 1, c.h, color);
        c.dot(x, y, light);
    }
}

fn reef(c: &mut Canvas, dice: &mut Dice) {
    c.sky(&[0x2C8AA6, 0x17587C, 0x0E3357]);
    for ray in 0..4 {
        let start = c.x(0.12 + f64::from(ray) * 0.22);
        let depth = c.y(0.7);
        for y in 0..depth {
            let fade = 0.13 * (1.0 - f64::from(y) / f64::from(depth));
            let slide = (f64::from(y) * 0.45) as i32;
            c.glaze(start - slide, y, 3 + ray % 2 * 2, 1, 0x9FE6EE, fade);
        }
    }
    let base = c.h - 5;
    let mut y = base;
    for x in 0..c.w {
        if dice.chance(0.18) {
            y = (y + dice.pick(&[-1, 1])).clamp(base - 2, base + 1);
        }
        c.rect(x, y, 1, c.h - y, 0xC9A878);
        c.dot(x, y, 0xE6CC9E);
        if dice.chance(0.12) {
            c.dot(x, y + 2, 0xA98A5F);
        }
    }
    let k = f64::from(c.h) / 46.0;
    let r = |size: f64| (size * k).round() as i32;
    brain(c, c.x(0.33), base, r(6.0), 0xD98A3D, 0xFFC27F);
    tubes(c, dice, c.x(0.03), base, 15.0 * k, 5, 0xE0567F, 0xFFA3BC);
    fan(c, c.x(0.235), base, r(9.0), 0x8A52C4, 0xC79AF2);
    tubes(c, dice, c.x(0.43), base, 9.0 * k, 3, 0x3FB7A3, 0x8BEBD6);
    fan(c, c.x(0.62), base, r(8.0), 0xD9507B, 0xFF93AE);
    tubes(c, dice, c.x(0.7), base, 13.0 * k, 4, 0xF09145, 0xFFD09A);
    brain(c, c.x(0.87), base, r(5.0), 0x3FB7A3, 0x8BEBD6);
    tubes(c, dice, c.x(0.92), base, 12.0 * k, 3, 0x9A5FD0, 0xD3B0F7);
    for (x, y, color) in [
        (0.48, 0.34, 0xFFB36B),
        (0.55, 0.46, 0xFFB36B),
        (0.42, 0.52, 0xFFD9A8),
    ] {
        let (x, y) = (c.x(x), c.y(y));
        c.rect(x, y, 4, 2, color);
        c.rect(x - 1, y - 1, 1, 4, color);
        c.dot(x + 3, y, 0x12202E);
    }
    for _ in 0..9 {
        let (x, y) = (dice.below(c.w), dice.below(c.y(0.7).max(1)));
        c.glaze(x, y, 1, 1, 0xCFF5F7, 0.6);
    }
}

/// Canne di altezze diverse, aperte in cima.
#[allow(clippy::too_many_arguments)]
fn tubes(
    c: &mut Canvas,
    dice: &mut Dice,
    x: i32,
    base: i32,
    height: f64,
    count: i32,
    color: u32,
    light: u32,
) {
    for index in 0..count {
        let middle = f64::from(count - 1) / 2.0;
        let share = 1.0 - (f64::from(index) - middle).abs() / f64::from(count);
        let tall = ((height * share * (0.75 + dice.roll() * 0.4)).round() as i32).max(3);
        let left = x + index * 3;
        c.rect(left, base - tall, 2, tall + 1, color);
        c.dot(left, base - tall + 1, light);
        c.glaze(left, base - tall, 2, 1, 0x3A1830, 0.55);
        c.glaze(left + 1, base - tall + 2, 1, tall - 1, 0x12202E, 0.18);
        c.rect(left - 1, base - 3, 4, 4, color);
    }
}

/// Un ventaglio forato.
fn fan(c: &mut Canvas, x: i32, base: i32, radius: i32, color: u32, light: u32) {
    for y in 0..=radius {
        let half = f64::from(radius * radius - y * y).sqrt().round() as i32;
        for dx in -half..=half {
            let edge = dx.abs() >= half - 1 || y >= radius - 1;
            if edge || ((dx + y) % 3 != 0 && (dx - y) % 4 != 0) {
                c.dot(x + dx, base - 3 - y, if edge { light } else { color });
            }
        }
    }
    c.rect(x, base - 3, 1, 4, color);
}

fn brain(c: &mut Canvas, x: i32, base: i32, radius: i32, color: u32, light: u32) {
    for y in 0..=radius * 3 / 4 {
        let half = (f64::from(radius * radius) - f64::from(y * y) * 1.7)
            .max(0.0)
            .sqrt()
            .round() as i32;
        c.rect(x - half, base - y, 2 * half + 1, 1, color);
        for dx in 1 - half..half {
            if (dx + y % 2 * 2) % 4 == 0 {
                c.dot(x + dx, base - y, light);
            }
        }
    }
}

fn cottage(c: &mut Canvas, dice: &mut Dice) {
    c.sky(&[0x111A33, 0x24416B, 0x6C6A93]);
    stars(c, dice, 0.5, 0.55, STAR);
    moon(c, c.x(0.8), 5);
    let far = f64::from(c.h) * 0.62;
    ridge(c, 0x22485A, 0x2B5768, |x| {
        far + (x / 9.0).sin() * 3.0 + (x / 4.3).sin() * 1.2
    });
    let ground = c.h - 7;
    for x in 0..c.w {
        c.rect(x, ground, 1, 7, LEAF);
        c.dot(x, ground, LEAF_LIGHT);
        if dice.chance(0.4) {
            c.dot(x, ground + 1, 0x4FA584);
        }
        let soil = dice.pick(&[0x5A4136, 0x4D372E]);
        c.rect(x, ground + 4, 1, 3, soil);
    }
    let x = c.w / 2 - 9;
    c.rect(x, ground - 10, 18, 10, 0x9B6B47);
    for row in (0..10).step_by(3) {
        c.rect(x, ground - 10 + row, 18, 1, 0x84583A);
    }
    c.rect(x, ground - 10, 1, 10, TRUNK);
    c.rect(x + 17, ground - 10, 1, 10, TRUNK);
    // Il comignolo col fumo, dietro il tetto.
    c.rect(x + 13, ground - 18, 3, 6, 0x6E6A78);
    for (dx, dy, glow) in [(14, 20, 0.5), (15, 22, 0.4), (15, 24, 0.3), (17, 26, 0.2)] {
        c.glaze(x + dx, ground - dy, 2, 1, STAR, glow);
    }
    for row in 0..7 {
        let color = if row % 2 == 0 { 0xA94F50 } else { 0x8E3F43 };
        c.rect(x - 2 + row, ground - 11 - row, 22 - 2 * row, 1, color);
    }
    c.rect(x + 3, ground - 7, 4, 4, LAMP);
    c.rect(x + 5, ground - 7, 1, 4, 0xB98154);
    c.rect(x + 11, ground - 7, 4, 7, 0x4B3223);
    c.dot(x + 13, ground - 4, LAMP);
    c.glaze(x + 2, ground - 3, 6, 3, LAMP, 0.15);
    for (share, tall) in [(0.12, 9), (0.24, 6), (0.78, 8), (0.92, 10)] {
        tree(c, c.x(share), ground, tall);
    }
}

fn tree(c: &mut Canvas, x: i32, ground: i32, tall: i32) {
    c.rect(x, ground - 4, 2, 4, TRUNK);
    c.rect(x - 4, ground - 2 - tall, 10, tall - 2, 0x2C6E5B);
    c.rect(x - 3, ground - 4 - tall, 8, 2, LEAF);
    c.rect(x - 3, ground - 4 - tall, 4, 1, LEAF_LIGHT);
}

fn sky_islands(c: &mut Canvas, dice: &mut Dice) {
    c.sky(&[0x3A3470, 0x8A5A8F, 0xF0A07A]);
    stars(c, dice, 0.25, 0.4, 0xF6E9F5);
    for (x, y, width) in [
        (0.04, 0.62, 18),
        (0.7, 0.72, 22),
        (0.3, 0.86, 26),
        (0.82, 0.3, 12),
    ] {
        let (x, y) = (c.x(x), c.y(y));
        c.glaze(x, y, width, 2, 0xFFE3D3, 0.55);
        c.glaze(x + 3, y - 1, width - 8, 1, 0xFFE3D3, 0.55);
    }
    let main = (c.x(0.5), c.y(0.52));
    island(c, dice, main.0, main.1, 22);
    c.rect(main.0 - 3, main.1 - 6, 2, 6, 0x6B4530);
    c.rect(main.0 - 7, main.1 - 12, 10, 5, LEAF);
    c.rect(main.0 - 5, main.1 - 14, 6, 2, 0x4FAE8B);
    c.rect(main.0 - 5, main.1 - 14, 4, 1, 0x8FE3C0);
    c.rect(main.0 + 5, main.1 - 3, 4, 3, 0xB98154);
    c.rect(main.0 + 5, main.1 - 2, 4, 1, 0x7D5136);
    c.dot(main.0 + 7, main.1 - 2, 0xFFE9A8);
    island(c, dice, c.x(0.2), c.y(0.36), 8);
    island(c, dice, c.x(0.84), c.y(0.56), 10);
}

fn island(c: &mut Canvas, dice: &mut Dice, x: i32, y: i32, width: i32) {
    for row in 0..width / 2 {
        let span = width - 2 * row - row % 2;
        let color = if row < 2 {
            0x7A5542
        } else {
            dice.pick(&[0x55516B, 0x4A465F])
        };
        c.rect(x - span / 2, y + 2 + row, span, 1, color);
    }
    c.rect(x - width / 2 - 1, y, width + 2, 2, 0x4FAE8B);
    c.rect(x - width / 2 - 1, y, width + 2, 1, 0x8FE3C0);
}

fn snow(c: &mut Canvas, dice: &mut Dice) {
    c.sky(&[0x1C2B45, 0x3C5878, 0x9DB6CC]);
    // Un'aurora leggera sopra le montagne.
    for x in 0..c.w {
        let sway = (f64::from(x) / 11.0).sin() * 2.5 + (f64::from(x) / 5.0).sin();
        let top = c.y(0.1) + sway.round() as i32;
        for row in 0..6 {
            c.glaze(x, top + row, 1, 1, 0x7ED3B1, 0.3 - f64::from(row) * 0.05);
        }
    }
    peak(c, c.x(0.28), c.y(0.3), 0x4A6282, 0x3C5270);
    peak(c, c.x(0.7), c.y(0.18), 0x557093, 0x435B7B);
    let ground = c.h - 6;
    c.rect(0, ground, c.w, 6, 0xDCE7F0);
    c.rect(0, ground + 3, c.w, 3, 0xB4C5D4);
    for index in 0..7 {
        let x = c.x(0.06 + f64::from(index) * 0.145);
        c.rect(x, ground - 2, 1, 2, 0x4B3223);
        for tier in 0..4 {
            let (left, width) = (x - 3 + tier, 7 - 2 * tier);
            c.rect(left, ground - 4 - tier * 2, width, 2, 0x23483F);
            c.rect(left, ground - 4 - tier * 2, width, 1, 0xBFD8D8);
        }
    }
    for _ in 0..c.x(0.5) {
        let (x, y) = (dice.below(c.w), dice.below(ground.max(1)));
        c.glaze(x, y, 1, 1, 0xFFFFFF, 0.75);
    }
}

/// Una montagna con la cima innevata, in luce a sinistra e in ombra a destra.
fn peak(c: &mut Canvas, x: i32, top: i32, light: u32, shade: u32) {
    for y in top..c.h {
        let depth = y - top;
        let half = depth * 5 / 4 + 1;
        c.rect(x - half, y, half, 1, light);
        c.rect(x, y, half, 1, shade);
        snowcap(c, x, y, half, depth - 7, 0xF1F6FA, 0xC3D4E3);
    }
}

/// La neve finisce a punte: `past` è di quanto si è sotto il suo bordo.
fn snowcap(c: &mut Canvas, x: i32, y: i32, half: i32, past: i32, light: u32, shade: u32) {
    for dx in -half..half {
        if past < [0, 1, 3, 2, 0, 2][dx.rem_euclid(6) as usize] {
            c.dot(x + dx, y, if dx < 0 { light } else { shade });
        }
    }
}

fn desert(c: &mut Canvas, dice: &mut Dice) {
    c.sky(&[0x3A2A5E, 0xB4566A, 0xF7B267]);
    stars(c, dice, 0.2, 0.25, 0xFBE3D0);
    let horizon = c.y(0.66);
    let sun = c.x(0.6);
    for y in 0..=9 {
        let half = f64::from(81 - y * y).sqrt().round() as i32;
        c.rect(sun - half, horizon - 4 - y, 2 * half + 1, 1, 0xFFE2A0);
        c.rect(sun - half, horizon - 4 + y, 2 * half + 1, 1, 0xFFE2A0);
    }
    pyramid(c, c.x(0.34), horizon - 15, 17);
    pyramid(c, c.x(0.52), horizon - 8, 10);
    let far = f64::from(horizon);
    ridge(c, 0xC98A54, 0xE0A468, |x| far + (x / 13.0).sin() * 1.6);
    let near = f64::from(c.h) * 0.82;
    ridge(c, 0xE0A662, 0xF5C684, |x| {
        near + (x / 17.0 + 2.0).sin() * 2.4
    });
    for _ in 0..c.x(0.3) {
        let (x, y) = (dice.below(c.w), c.y(0.88) + dice.below(c.y(0.12).max(1)));
        c.glaze(x, y, 3, 1, 0xC98A54, 0.6);
    }
    for (x, y, tall) in [(0.14, 0.84, 10), (0.76, 0.86, 9), (0.93, 0.83, 7)] {
        cactus(c, c.x(x), c.y(y), tall);
    }
}

fn pyramid(c: &mut Canvas, x: i32, top: i32, height: i32) {
    for row in 0..height {
        c.rect(
            x - row,
            top + row,
            row + 1,
            1,
            if row % 3 == 2 { 0xD49A5C } else { 0xE8B273 },
        );
        c.rect(
            x + 1,
            top + row,
            row,
            1,
            if row % 3 == 2 { 0x8E5648 } else { 0x9C6250 },
        );
    }
}

fn cactus(c: &mut Canvas, x: i32, base: i32, tall: i32) {
    c.rect(x, base - tall, 2, tall, 0x3B7A5A);
    c.rect(x, base - tall, 1, tall, 0x5BA37A);
    c.rect(x - 2, base - tall + 3, 2, 1, 0x3B7A5A);
    c.rect(x - 2, base - tall + 1, 1, 3, 0x5BA37A);
    c.rect(x + 2, base - tall + 5, 2, 1, 0x3B7A5A);
    c.rect(x + 3, base - tall + 2, 1, 4, 0x3B7A5A);
}

fn lava(c: &mut Canvas, dice: &mut Dice) {
    c.sky(&[0x1A0A12, 0x4A141C, 0xB8401F]);
    // Colonne di roccia in fondo alla grotta.
    for (x, width) in [(0.16, 7), (0.44, 5), (0.63, 9), (0.9, 6)] {
        let left = c.x(x);
        for dx in 0..width {
            c.rect(
                left + dx,
                0,
                1,
                c.h,
                if dx < 2 { 0x4E1C22 } else { 0x3A1219 },
            );
        }
    }
    let lake = c.h - 8;
    for (x, width) in [(0.29, 4), (0.76, 6)] {
        let left = c.x(x);
        c.glaze(left - 3, 0, width + 6, lake, 0xFF6A1F, 0.12);
        c.rect(left, 3, width, lake, 0xF0651E);
        c.rect(left + 1, 3, width / 3 + 1, lake, 0xFFB347);
        for _ in 0..6 {
            let y = 4 + dice.below((lake - 6).max(1));
            c.rect(left + dice.below(width), y, 1, 3, 0xFFE08A);
        }
    }
    let mut depth = 5;
    for x in 0..c.w {
        if dice.chance(0.45) {
            depth = (depth + dice.pick(&[-2, -1, 1, 2])).clamp(3, 9);
        }
        c.rect(x, 0, 1, depth, dice.pick(&[0x2A0E15, 0x231017, 0x32131A]));
        if dice.chance(0.08) {
            c.rect(x, depth, 1, 3, 0x2A0E15);
        }
    }
    c.rect(0, lake, c.w, 8, 0xE2551B);
    c.rect(0, lake, c.w, 1, 0xFFC25C);
    for _ in 0..c.x(0.5) {
        let (x, y) = (dice.below(c.w), lake + 1 + dice.below(6));
        let color = dice.pick(&[0xFF9A3C, 0xFFB95A, 0xB93A17]);
        c.rect(x, y, 2 + dice.below(5), 1, color);
    }
    // Uno scoglio con il portale al centro.
    let x = c.x(0.52);
    c.rect(x - 11, lake - 2, 23, 5, 0x2B1118);
    c.rect(x - 11, lake - 2, 23, 1, 0x5A2630);
    c.rect(x - 5, lake - 15, 11, 13, 0x1B1526);
    c.rect(x - 5, lake - 15, 11, 1, 0x3B2F52);
    for y in 0..9 {
        for dx in 0..7 {
            let color = dice.pick(&[0x7A35C9, 0x9A55E8, 0x5F27A6, 0xB98AF5]);
            c.dot(x - 3 + dx, lake - 13 + y, color);
        }
    }
    c.glaze(x - 8, lake - 16, 17, 14, 0x9A55E8, 0.1);
    for _ in 0..c.x(0.2) {
        let (x, y) = (dice.below(c.w), 6 + dice.below((lake - 6).max(1)));
        c.glaze(x, y, 1, 1, 0xFFB347, 0.8);
    }
}

fn city(c: &mut Canvas, dice: &mut Dice) {
    c.sky(&[0x0F1430, 0x2E2F6B, 0xC25F80]);
    stars(c, dice, 0.3, 0.4, STAR);
    moon(c, c.x(0.72), 5);
    let street = c.h - 6;
    skyline(c, dice, street, (0.3, 0.32), 0x34356F, 0x4A4A8C, 0.1);
    skyline(c, dice, street, (0.18, 0.42), 0x171B3C, 0x2A2F5C, 0.34);
    // Il grattacielo più alto, con l'antenna accesa.
    let x = c.x(0.47);
    let top = c.y(0.2);
    c.rect(x, top, 13, street - top, 0x1D2350);
    c.rect(x, top, 13, 1, 0x4C57A0);
    c.rect(x + 2, top - 2, 9, 2, 0x1D2350);
    c.rect(x + 6, top - 8, 1, 6, 0x4C57A0);
    c.dot(x + 6, top - 9, 0xFF6B5E);
    for y in (top + 3..street - 3).step_by(3) {
        for column in 0..5 {
            let color = if dice.chance(0.7) {
                dice.pick(&[LAMP, 0xFFC46B, 0x8BE0F0])
            } else {
                0x2A3168
            };
            c.rect(x + 1 + column * 2 + column / 3, y, 1, 2, color);
        }
    }
    c.rect(0, street, c.w, 6, 0x12152B);
    c.rect(0, street, c.w, 1, 0x3A3F6B);
    for x in (2..c.w).step_by(8) {
        c.rect(x, street + 3, 4, 1, 0x4A4F7A);
    }
    for (x, color) in [
        (0.2, 0xFFE9A8),
        (0.38, 0xFF6B5E),
        (0.61, 0xFFE9A8),
        (0.86, 0xFF6B5E),
    ] {
        c.rect(c.x(x), street + 2, 2, 1, color);
        c.glaze(c.x(x) - 2, street + 2, 6, 1, color, 0.35);
    }
}

/// Una fila di palazzi con finestre accese qua e là. `heights` è la fascia in cui cadono i tetti.
fn skyline(
    c: &mut Canvas,
    dice: &mut Dice,
    street: i32,
    heights: (f64, f64),
    wall: u32,
    edge: u32,
    lit: f64,
) {
    let mut x = -dice.below(5);
    while x < c.w {
        let width = 7 + dice.below(7);
        let top = c.y(heights.0 + dice.roll() * heights.1);
        c.rect(x, top, width - 1, street - top, wall);
        c.rect(x, top, width - 1, 1, edge);
        for y in (top + 2..street - 2).step_by(3) {
            for column in (x + 1..x + width - 2).step_by(2) {
                if dice.chance(lit) {
                    let color = dice.pick(&[LAMP, 0xFFC46B, 0xFF9CC2, 0x8BE0F0]);
                    c.dot(column, y, color);
                }
            }
        }
        x += width;
    }
}

fn castle(c: &mut Canvas, dice: &mut Dice) {
    c.sky(&[0x1B2A4C, 0x55709A, 0xEDBB8E]);
    stars(c, dice, 0.25, 0.3, STAR);
    let far = f64::from(c.h) * 0.66;
    ridge(c, 0x3E5F78, 0x4C708A, |x| {
        far + (x / 10.0 + 1.0).sin() * 3.5
    });
    let ground = c.h - 8;
    let middle = c.x(0.5);
    ridge(c, LEAF, LEAF_LIGHT, |x| {
        f64::from(ground) + (f64::from(middle) - x).abs() / 14.0
    });
    // Le mura, poi le torri davanti.
    wall(c, middle - 17, ground - 9, 35, 11);
    for (dx, width, tall, flag) in [
        (-21, 9, 18, 0xE0565B),
        (13, 9, 18, 0xE0565B),
        (-6, 13, 24, 0xFFB36B),
    ] {
        let (x, top) = (middle + dx, ground - tall);
        wall(c, x, top, width, tall + 2);
        c.rect(x + width / 2, top - 8, 1, 7, TRUNK);
        c.rect(x + width / 2 + 1, top - 8, 5, 3, flag);
        c.dot(x + width / 2 + 5, top - 7, flag);
        c.rect(x + width / 2, top + 5, 1, 3, LAMP);
    }
    c.rect(middle - 3, ground - 6, 7, 8, 0x4B3223);
    c.rect(middle - 2, ground - 7, 5, 1, 0x4B3223);
    for bar in [-2, 0, 2] {
        c.rect(middle + bar, ground - 6, 1, 8, 0x2C1C14);
    }
    for (share, tall) in [(0.08, 8), (0.17, 6), (0.83, 7), (0.95, 9)] {
        tree(c, c.x(share), ground + 4, tall);
    }
}

/// Un muro di pietra con i merli.
fn wall(c: &mut Canvas, x: i32, top: i32, width: i32, height: i32) {
    c.rect(x, top, width, height, 0x8C93A6);
    c.rect(x, top, 1, height, 0xB4BACA);
    c.rect(x + width - 2, top, 2, height, 0x6C7389);
    for (row, y) in (top + 2..top + height).step_by(3).enumerate() {
        for dx in (row as i32 % 2 * 2 + 1..width - 2).step_by(4) {
            c.dot(x + dx, y, 0x767D92);
        }
    }
    for dx in (0..width).step_by(4) {
        c.rect(x + dx, top - 2, 2, 2, 0x9DA4B7);
    }
}

fn cherry(c: &mut Canvas, dice: &mut Dice) {
    c.sky(&[0x4B5FA8, 0xA98BC9, 0xF9CBD3]);
    let far = f64::from(c.h);
    // Un monte lontano con la cima bianca.
    let (x, top) = (c.x(0.66), c.y(0.24));
    for y in top..c.h {
        let half = 3 + (y - top) * 3 / 2;
        c.rect(x - half, y, 2 * half, 1, 0x8C84BE);
        snowcap(c, x, y, half, y - top - 4, 0xF7F1FA, 0xE6DDF0);
    }
    ridge(c, 0x7F9FA6, 0x93B4B6, |x| {
        far * 0.72 + (x / 12.0).sin() * 2.0
    });
    let ground = c.h - 8;
    c.rect(0, ground, c.w, 8, 0x5F9E78);
    c.rect(0, ground, c.w, 1, 0x93CFA0);
    c.rect(0, c.h - 3, c.w, 3, 0x4C8BB0);
    for x in (0..c.w).step_by(9) {
        c.rect(x + dice.below(5), c.h - 2, 4, 1, 0x86BDD6);
    }
    // Il portale rosso in mezzo.
    let gate = c.x(0.5);
    c.rect(gate - 8, ground - 14, 17, 2, 0xC9413F);
    c.rect(gate - 9, ground - 15, 19, 1, 0x3A2430);
    c.rect(gate - 6, ground - 10, 13, 1, 0xC9413F);
    for post in [gate - 6, gate + 5] {
        c.rect(post, ground - 12, 2, 12, 0xC9413F);
        c.rect(post + 1, ground - 12, 1, 12, 0x9C2F34);
    }
    for (share, size) in [(0.14, 10), (0.3, 7), (0.75, 8), (0.92, 11)] {
        blossom(c, dice, c.x(share), ground, size);
    }
    for _ in 0..c.x(0.35) {
        let (x, y) = (dice.below(c.w), dice.below(c.h - 3));
        c.glaze(x, y, 1, 1, 0xFFE1EA, 0.85);
    }
}

fn blossom(c: &mut Canvas, dice: &mut Dice, x: i32, ground: i32, size: i32) {
    c.rect(x, ground - size, 2, size, 0x5B3A3A);
    let middle = ground - size - size / 3;
    for y in -size * 2 / 3..=size / 2 {
        let half = (f64::from(size * size) - f64::from(y * y) * 2.0)
            .max(0.0)
            .sqrt()
            .round() as i32;
        for dx in -half..=half {
            let color = if y < -size / 4 {
                dice.pick(&[0xFFC6D8, 0xFFB0CA])
            } else {
                dice.pick(&[0xF59BBB, 0xE985AB, 0xF8AAC5])
            };
            c.dot(x + dx, middle + y, color);
        }
    }
}

fn space(c: &mut Canvas, dice: &mut Dice) {
    c.sky(&[0x07060F, 0x1B1238, 0x43215F]);
    stars(c, dice, 1.1, 1.0, 0xE9E3FF);
    // Un pianeta con l'anello, in luce da sinistra.
    let (x, y, radius) = (c.x(0.66), c.y(0.34), 9);
    let ring = |c: &mut Canvas, front: bool| {
        let mut previous = y + 3;
        for dx in -16..=16i32 {
            let share = 1.0 - f64::from(dx * dx) / 256.0;
            let bend = (share.max(0.0).sqrt() * 3.0).round() as i32;
            let row = if front { y + bend } else { y - bend } - dx / 6;
            // Dove l'anello scende in fretta si riempie il salto, così non resta spezzato.
            let from = if dx == -16 {
                row
            } else {
                row.min(previous + (row - previous).signum())
            };
            let to = if dx == -16 {
                row
            } else {
                row.max(previous + (row - previous).signum())
            };
            let color = if front { 0xFFD9A8 } else { 0xA9785A };
            c.rect(x + dx, from, 1, to - from + 1, color);
            previous = row;
        }
    };
    ring(c, false);
    for dy in -radius..=radius {
        let half = f64::from(radius * radius - dy * dy).sqrt().round() as i32;
        let band = match (dy + radius) % 6 {
            0 | 1 => 0xE58A6B,
            2 | 3 => 0xD8705F,
            _ => 0xF0A67C,
        };
        c.rect(x - half, y + dy, 2 * half + 1, 1, band);
        c.glaze(x + half / 3, y + dy, half - half / 3 + 1, 1, 0x2A1238, 0.4);
    }
    ring(c, true);
    // Isole di pietra chiara, con un cristallo.
    let base = (c.x(0.36), c.y(0.62));
    for (x, y, width) in [
        (base.0, base.1, 24),
        (c.x(0.08), c.y(0.42), 9),
        (c.x(0.9), c.y(0.7), 13),
    ] {
        for row in 0..width / 3 {
            let span = width - row * 3 - row % 2;
            let color = dice.pick(&[0xBDB47F, 0xA9A06E]);
            c.rect(x - span / 2, y + row, span, 1, color);
        }
        c.rect(x - width / 2, y, width, 1, 0xF2ECBE);
    }
    c.rect(base.0 - 2, base.1 - 9, 4, 9, 0x9A55E8);
    c.rect(base.0 - 2, base.1 - 9, 1, 9, 0xD3B0F7);
    c.rect(base.0 - 1, base.1 - 11, 2, 2, 0xC79AF2);
    c.rect(base.0 + 4, base.1 - 5, 2, 5, 0x7A35C9);
    c.glaze(base.0 - 5, base.1 - 12, 10, 12, 0x9A55E8, 0.14);
    for tail in 0..12 {
        c.glaze(
            c.x(0.24) + tail,
            4 + tail / 3,
            1,
            1,
            0xFFFFFF,
            f64::from(tail) / 12.0,
        );
    }
}
