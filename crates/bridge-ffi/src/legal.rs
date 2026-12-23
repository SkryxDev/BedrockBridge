//! La licenza dell'app e quelle delle librerie che contiene.

const LICENCE: &str = include_str!("../../../LICENSE");
const LIBRARIES: &str = include_str!("../../../legal/librerie.txt");

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct BundledLibrary {
    pub name: String,
    pub version: String,
    pub licence: String,
}

/// La GPL 3.0, un paragrafo per elemento.
#[uniffi::export]
pub fn licence_text() -> Vec<String> {
    paragraphs(LICENCE)
}

/// Le librerie dentro l'app, in ordine alfabetico.
#[uniffi::export]
pub fn libraries() -> Vec<BundledLibrary> {
    LIBRARIES
        .lines()
        .take_while(|line| !line.is_empty())
        .map(|line| {
            let mut fields = line.split('\t').map(str::to_owned);
            let mut next = || fields.next().unwrap_or_default();
            BundledLibrary {
                name: next(),
                version: next(),
                licence: next(),
            }
        })
        .collect()
}

/// I testi delle licenze delle librerie, un paragrafo per elemento.
#[uniffi::export]
pub fn library_licences() -> Vec<String> {
    let (_, texts) = LIBRARIES.split_once("\n\n").unwrap_or_default();
    paragraphs(texts)
}

/// Le righe sono spezzate a 80 colonne: su un telefono vanno riunite e lasciate andare a capo.
fn paragraphs(text: &str) -> Vec<String> {
    let mut paragraphs = Vec::new();
    let mut current = String::new();
    for line in text.lines().map(str::trim).chain([""]) {
        if !line.is_empty() {
            if !current.is_empty() {
                current.push(' ');
            }
            current.push_str(line);
        } else if !current.is_empty() {
            paragraphs.push(std::mem::take(&mut current));
        }
    }
    paragraphs
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn riunisce_le_righe_di_un_paragrafo() {
        assert_eq!(paragraphs("  uno\ndue\n\n\ntre\n"), ["uno due", "tre"]);
    }

    #[test]
    fn i_testi_legali_sono_completi() {
        assert_eq!(
            licence_text()[0],
            "GNU GENERAL PUBLIC LICENSE Version 3, 29 June 2007"
        );
        let libraries = libraries();
        for name in [
            "nethernet",
            "tokio",
            "uniffi",
            "JetBrains Mono",
            "Jetpack Compose",
        ] {
            assert!(
                libraries.iter().any(|library| library.name == name),
                "{name}"
            );
        }
        assert!(libraries.iter().all(|library| !library.licence.is_empty()));
        assert!(library_licences().len() > 100);
    }
}
