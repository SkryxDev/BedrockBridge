//! The app's license and those of the libraries it contains.

const LICENSE: &str = include_str!("../../../LICENSE");
const LIBRARIES: &str = include_str!("../../../legal/libraries.txt");

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct BundledLibrary {
    pub name: String,
    pub version: String,
    pub license: String,
}

/// The GPL 3.0, one paragraph per item.
#[uniffi::export]
pub fn license_text() -> Vec<String> {
    paragraphs(LICENSE)
}

/// The libraries inside the app on this system, in alphabetical order.
#[uniffi::export]
pub fn libraries() -> Vec<BundledLibrary> {
    LIBRARIES
        .lines()
        .take_while(|line| !line.is_empty())
        .filter(|line| match line.split('\t').nth(3) {
            Some("android") => !cfg!(target_os = "ios"),
            Some("ios") => !cfg!(target_os = "android"),
            _ => true,
        })
        .map(|line| {
            let mut fields = line.split('\t').map(str::to_owned);
            let mut next = || fields.next().unwrap_or_default();
            BundledLibrary {
                name: next(),
                version: next(),
                license: next(),
            }
        })
        .collect()
}

/// The texts of the libraries' licenses, one paragraph per item.
#[uniffi::export]
pub fn library_licenses() -> Vec<String> {
    let (_, texts) = LIBRARIES.split_once("\n\n").unwrap_or_default();
    paragraphs(texts)
}

/// Lines are broken at 80 columns: on a phone they must be joined and left to wrap.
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
    fn joins_the_lines_of_a_paragraph() {
        assert_eq!(paragraphs("  one\ntwo\n\n\nthree\n"), ["one two", "three"]);
    }

    #[test]
    fn the_legal_texts_are_complete() {
        assert_eq!(
            license_text()[0],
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
        assert!(libraries.iter().all(|library| !library.license.is_empty()));
        assert!(library_licenses().len() > 100);
    }
}
