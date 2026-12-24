//! Links that carry a server from one phone to another.

use crate::server::{DEFAULT_PORT, ServerAddress};

/// The page that hands the server over to the app. The part after `#` never leaves the phone.
const PAGE: &str = "https://skryxdev.github.io/BedrockBridge/#";
/// What the page opens, and what the apps are registered for.
const APP: &str = "bedrockbridge://add/";

/// The link to send to whoever wants the same server.
pub fn share_link(server: &ServerAddress) -> String {
    match server.port {
        DEFAULT_PORT => format!("{PAGE}{}", server.host),
        port => format!("{PAGE}{}:{port}", server.host),
    }
}

/// Finds a shared server inside a link, or inside the whole message it came with.
pub fn read_link(text: &str) -> Option<ServerAddress> {
    text.split_whitespace().find_map(|word| {
        let address = [PAGE, APP].iter().find_map(|start| {
            let (head, rest) = word.split_at_checked(start.len())?;
            head.eq_ignore_ascii_case(start).then_some(rest)
        })?;
        // Some apps encode the colon, and a sentence may go on after the link.
        let address = address.replace("%3A", ":").replace("%3a", ":");
        address
            .trim_end_matches(|c: char| !c.is_ascii_alphanumeric())
            .parse()
            .ok()
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_link_comes_back_as_the_same_server() {
        for address in ["play.example.com:19132", "192.168.1.20:19140"] {
            let server: ServerAddress = address.parse().unwrap();
            assert_eq!(read_link(&share_link(&server)), Some(server));
        }
        let standard = share_link(&"play.example.com".parse().unwrap());
        assert_eq!(standard, format!("{PAGE}play.example.com"));
    }

    #[test]
    fn finds_the_link_in_a_message() {
        let found = |text: &str| read_link(text).map(|server| server.to_string());
        let message = "Coral\nplay.example.com\n\nHttps://skryxdev.github.io/bedrockbridge/#play.example.com%3A19140.";
        assert_eq!(found(message).as_deref(), Some("play.example.com:19140"));
        let app = found("bedrockbridge://add/play.example.com/");
        assert_eq!(app.as_deref(), Some("play.example.com:19132"));
    }

    #[test]
    fn anything_else_is_not_a_link() {
        for text in [
            "",
            "play.example.com:19140",
            "https://example.com/#play.example.com",
            "bedrockbridge://add/",
            "bedrockbridge://add/<script>",
            "bedrockbridge://add/play.example.com:0",
            "bedrockbridge://play/play.example.com",
            "però bedrockbridgè://add/x",
        ] {
            assert_eq!(read_link(text), None, "{text}");
        }
    }
}
