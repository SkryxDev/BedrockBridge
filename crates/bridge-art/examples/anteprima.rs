//! Scrive tutti i paesaggi in una cartella, in formato PPM: `cargo run --example anteprima -- cartella`.

use bridge_art::Scenery;
use std::path::PathBuf;

fn main() -> std::io::Result<()> {
    let folder = PathBuf::from(std::env::args().nth(1).expect("manca la cartella"));
    for scenery in Scenery::ALL {
        for (width, height) in [(94, 46), (103, 62)] {
            let mut file = format!("P6\n{width} {height}\n255\n").into_bytes();
            for pixel in scenery.render(width, height).chunks(4) {
                file.extend(&pixel[..3]);
            }
            std::fs::write(folder.join(format!("{scenery:?}-{width}.ppm")), file)?;
        }
    }
    Ok(())
}
