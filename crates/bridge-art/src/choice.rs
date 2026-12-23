//! Which landscape to give to a server.

use crate::Scenery;

/// Beginnings of words that suggest a landscape. With `=` in front, the word must match whole.
const HINTS: [(Scenery, &[&str]); 10] = [
    (
        Scenery::Reef,
        &[
            "coral", "corall", "ocean", "=sea", "=mare", "marin", "aqua", "water", "acqua", "reef",
            "atlant", "pirat", "island", "isola", "beach", "spiaggia",
        ],
    ),
    (
        Scenery::SkyIslands,
        &[
            "sky", "cielo", "oneblock", "bedwars", "cloud", "nuvol", "aether",
        ],
    ),
    (
        Scenery::Snow,
        &[
            "snow",
            "neve",
            "=ice",
            "frost",
            "frozen",
            "ghiacc",
            "winter",
            "inverno",
            "artic",
            "arctic",
            "polar",
            "natale",
            "christmas",
        ],
    ),
    (
        Scenery::Desert,
        &[
            "desert", "sand", "sabbia", "egypt", "egitto", "sahara", "pyramid", "piramid", "=mesa",
            "badlands",
        ],
    ),
    (
        Scenery::Lava,
        &[
            "nether", "=hell", "infern", "lava", "magma", "=fire", "fuoco", "vulcan", "volcan",
            "anarch", "=pvp", "drago", "dragon",
        ],
    ),
    (
        Scenery::City,
        &[
            "city", "citta", "town", "urban", "metro", "=rp", "roleplay", "creativ", "build",
            "=gta", "vegas", "tokyo", "milano", "roma",
        ],
    ),
    (
        Scenery::Castle,
        &[
            "castle", "castell", "kingdom", "regno", "faction", "fazion", "mediev", "=war", "wars",
            "guerra", "=rpg", "empire", "impero", "knight", "cavalier",
        ],
    ),
    (
        Scenery::Cherry,
        &[
            "cherry",
            "ciliegi",
            "sakura",
            "japan",
            "giappon",
            "spring",
            "primavera",
            "flower",
            "fiori",
            "garden",
            "giardin",
            "blossom",
        ],
    ),
    (
        Scenery::Space,
        &[
            "space", "spazio", "galax", "galass", "=star", "=stars", "stell", "=luna", "moon",
            "=end", "ender", "=void", "cosm", "nova", "astro", "planet", "pianet",
        ],
    ),
    (
        Scenery::Cottage,
        &[
            "casa",
            "=home",
            "house",
            "=smp",
            "surviv",
            "sopravviv",
            "village",
            "villaggio",
            "amici",
            "friend",
            "farm",
            "fattoria",
            "famiglia",
            "family",
            "vanilla",
        ],
    ),
];

pub(crate) fn choose(name: &str, address: &str, used: &[Scenery]) -> Scenery {
    let wanted = hints(name).chain(hints(address)).collect::<Vec<_>>();
    if let Some(free) = wanted.iter().find(|scenery| !used.contains(scenery)) {
        return *free;
    }
    let free: Vec<_> = Scenery::ALL
        .into_iter()
        .filter(|scenery| !used.contains(scenery))
        .collect();
    if free.is_empty()
        && let Some(first) = wanted.first()
    {
        return *first;
    }
    let choices = if free.is_empty() {
        &Scenery::ALL[..]
    } else {
        &free
    };
    choices[(hash(address) % choices.len() as u64) as usize]
}

/// The landscapes suggested by the words, in the order they appear.
fn hints(text: &str) -> impl Iterator<Item = Scenery> {
    words(text).into_iter().filter_map(|word| {
        HINTS.iter().find_map(|(scenery, starts)| {
            starts
                .iter()
                .any(|start| match start.strip_prefix('=') {
                    Some(whole) => word == whole,
                    None => word.starts_with(start),
                })
                .then_some(*scenery)
        })
    })
}

/// Also splits “CoralCraft” into two words and drops accents and capitals.
fn words(text: &str) -> Vec<String> {
    let mut words = vec![String::new()];
    let mut after_lowercase = false;
    for letter in text.chars() {
        if !letter.is_alphabetic() || (after_lowercase && letter.is_uppercase()) {
            words.push(String::new());
        }
        after_lowercase = letter.is_lowercase();
        if letter.is_alphabetic() {
            let current = words.last_mut().expect("there is always an open word");
            current.extend(letter.to_lowercase().map(plain));
        }
    }
    words.retain(|word| !word.is_empty());
    words
}

fn plain(letter: char) -> char {
    match letter {
        'à' | 'á' => 'a',
        'è' | 'é' => 'e',
        'ì' | 'í' => 'i',
        'ò' | 'ó' => 'o',
        'ù' | 'ú' => 'u',
        other => other,
    }
}

/// FNV-1a: it does not change between versions of Rust or of the app, so neither does the landscape.
fn hash(text: &str) -> u64 {
    text.bytes().fold(0xCBF2_9CE4_8422_2325, |hash, byte| {
        (hash ^ u64::from(byte)).wrapping_mul(0x0100_0000_01B3)
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn understands_the_words_in_the_name() {
        for (name, scenery) in [
            ("Coral", Scenery::Reef),
            ("CoralCraft", Scenery::Reef),
            ("Server di casa", Scenery::Cottage),
            ("Skyblock degli amici", Scenery::SkyIslands),
            ("CITTÀ di Bedrock", Scenery::City),
            ("The End", Scenery::Space),
            ("Nether & fuoco", Scenery::Lava),
        ] {
            assert_eq!(choose(name, "a.it:19132", &[]), scenery, "{name}");
        }
    }

    #[test]
    fn longer_words_do_not_fool_it() {
        // “Nightmare” contains “mare” (sea in Italian), “Season” starts with “sea”, “Endless” with “end”.
        for name in ["Nightmare", "Season", "Endless", "Icelandic"] {
            assert_eq!(hints(name).next(), None, "{name}");
        }
    }

    #[test]
    fn avoids_duplicates_while_it_can() {
        let mut used = Vec::new();
        for index in 0..Scenery::ALL.len() {
            let scenery = choose("Coral", &format!("server{index}.it:19132"), &used);
            assert!(!used.contains(&scenery));
            used.push(scenery);
        }
        assert_eq!(used[0], Scenery::Reef);
        assert_eq!(choose("Coral", "altro.it:19132", &used), Scenery::Reef);
        let unnamed = choose("Boh", "altro.it:19132", &used);
        assert_eq!(unnamed, choose("Boh", "altro.it:19132", &used));
    }
}
