//! I paesaggi in pixel art che accompagnano i server, disegnati una volta sola per tutte le app.

mod canvas;
mod choice;
mod landscapes;

use canvas::Canvas;

/// Il paesaggio di un server. È solo decorazione: il server non dice com'è fatto il suo mondo.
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

    /// Il nome da mostrare a chi sceglie.
    pub fn label(self) -> &'static str {
        match self {
            Self::Reef => "Fondale",
            Self::Cottage => "Casetta",
            Self::SkyIslands => "Isole volanti",
            Self::Snow => "Neve",
            Self::Desert => "Deserto",
            Self::Lava => "Lava",
            Self::City => "Città",
            Self::Castle => "Castello",
            Self::Cherry => "Ciliegi",
            Self::Space => "Spazio",
        }
    }

    /// Sceglie il paesaggio per un server nuovo: prima dalle parole del nome, poi dall'indirizzo.
    /// Finché ce ne sono, evita quelli già in `used`.
    pub fn choose(name: &str, address: &str, used: &[Self]) -> Self {
        choice::choose(name, address, used)
    }

    /// Il disegno, 4 byte per pixel nell'ordine rosso, verde, blu, opacità. Va ingrandito senza
    /// sfumature. A parità di misure è sempre identico.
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
    fn ogni_paesaggio_si_disegna_a_qualunque_misura() {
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
    fn i_paesaggi_sono_tutti_diversi() {
        let mut drawings: Vec<_> = Scenery::ALL.map(|scenery| scenery.render(94, 46)).into();
        drawings.sort();
        drawings.dedup();
        assert_eq!(drawings.len(), Scenery::ALL.len());
    }
}
