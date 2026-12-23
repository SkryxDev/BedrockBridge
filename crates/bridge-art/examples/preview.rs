//! Writes every landscape to a folder, as PPM: `cargo run --example preview -- folder`.

use bridge_art::Scenery;
use std::path::PathBuf;

fn main() -> std::io::Result<()> {
    let folder = PathBuf::from(std::env::args().nth(1).expect("the folder is missing"));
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
