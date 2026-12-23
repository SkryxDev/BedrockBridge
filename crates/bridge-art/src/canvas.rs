//! Una tela in cui un'unità è un pixel del disegno. I colori sono 0xRRGGBB.

const BAYER: [[u32; 4]; 4] = [[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]];
/// Quante fasce di colore ha un cielo.
const BANDS: f64 = 16.0;

pub(crate) struct Canvas {
    pub w: i32,
    pub h: i32,
    pixels: Vec<u32>,
}

impl Canvas {
    pub fn new(width: u32, height: u32) -> Self {
        Self {
            w: width as i32,
            h: height as i32,
            pixels: vec![0; (width * height) as usize],
        }
    }

    pub fn into_rgba(self) -> Vec<u8> {
        self.pixels
            .into_iter()
            .flat_map(|color| [(color >> 16) as u8, (color >> 8) as u8, color as u8, 255])
            .collect()
    }

    /// La colonna a una certa frazione della larghezza.
    pub fn x(&self, share: f64) -> i32 {
        (f64::from(self.w) * share) as i32
    }

    /// La riga a una certa frazione dell'altezza.
    pub fn y(&self, share: f64) -> i32 {
        (f64::from(self.h) * share) as i32
    }

    pub fn rect(&mut self, x: i32, y: i32, w: i32, h: i32, color: u32) {
        self.glaze(x, y, w, h, color, 1.0);
    }

    pub fn dot(&mut self, x: i32, y: i32, color: u32) {
        self.rect(x, y, 1, 1, color);
    }

    /// Come [`Self::rect`], ma lascia trasparire ciò che c'è sotto.
    pub fn glaze(&mut self, x: i32, y: i32, w: i32, h: i32, color: u32, opacity: f64) {
        for row in y.max(0)..(y + h).min(self.h) {
            for column in x.max(0)..(x + w).min(self.w) {
                let pixel = &mut self.pixels[(row * self.w + column) as usize];
                *pixel = mix(*pixel, color, opacity);
            }
        }
    }

    /// Un cielo a fasce unite con un retino, come nei vecchi videogiochi.
    pub fn sky(&mut self, stops: &[u32]) {
        let last = (stops.len() - 1) as f64;
        for y in 0..self.h {
            let level = f64::from(y) * BANDS / f64::from(self.h);
            for x in 0..self.w {
                let threshold = f64::from(BAYER[(y % 4) as usize][(x % 4) as usize]) / 16.0;
                let step = if level.fract() > threshold { 1.0 } else { 0.0 };
                let share = ((level.floor() + step) / BANDS).min(1.0) * last;
                let from = (share as usize).min(stops.len() - 2);
                let color = mix(stops[from], stops[from + 1], share - from as f64);
                self.dot(x, y, color);
            }
        }
    }
}

fn mix(from: u32, to: u32, amount: f64) -> u32 {
    if amount >= 1.0 {
        return to;
    }
    [16, 8, 0].into_iter().fold(0, |color, shift| {
        let a = f64::from(from >> shift & 0xFF);
        let b = f64::from(to >> shift & 0xFF);
        color | ((a + (b - a) * amount).round() as u32) << shift
    })
}

/// Sempre gli stessi numeri: stelle e pietre non devono cambiare posto a ogni apertura.
pub(crate) struct Dice(u32);

impl Dice {
    pub fn new(seed: u32) -> Self {
        Self(seed)
    }

    /// Un numero tra 0 compreso e 1 escluso.
    pub fn roll(&mut self) -> f64 {
        self.0 = self.0.wrapping_add(0x6D2B_79F5);
        let s = self.0;
        let mut t = (s ^ s >> 15).wrapping_mul(1 | s);
        t = t.wrapping_add((t ^ t >> 7).wrapping_mul(61 | t)) ^ t;
        f64::from(t ^ t >> 14) / 4_294_967_296.0
    }

    pub fn chance(&mut self, share: f64) -> bool {
        self.roll() < share
    }

    pub fn below(&mut self, limit: i32) -> i32 {
        (self.roll() * f64::from(limit)) as i32
    }

    pub fn pick<T: Copy>(&mut self, choices: &[T]) -> T {
        choices[(self.roll() * choices.len() as f64) as usize]
    }
}
