//! What the core says to people, in the app's language. English is the errors' own text.

use bridge_art::Scenery;
use bridge_core::{AddressError, DownloadError, HostError, JoinError, StatusError};
use std::io;
use std::sync::atomic::{AtomicBool, Ordering};

static ITALIAN: AtomicBool = AtomicBool::new(false);

/// Chooses the language of errors and names, from a tag such as `it` or `en-GB`. Without Italian
/// texts for it, everything is in English.
#[uniffi::export]
pub fn set_language(tag: &str) {
    let language = tag.split(['-', '_']).next().unwrap_or_default();
    ITALIAN.store(language.eq_ignore_ascii_case("it"), Ordering::Relaxed);
}

/// Something that can be told to whoever is using the app.
pub(crate) trait Explain {
    fn italian(&self) -> String;
    fn english(&self) -> String;

    fn explain(&self) -> String {
        if ITALIAN.load(Ordering::Relaxed) {
            self.italian()
        } else {
            self.english()
        }
    }
}

impl Explain for AddressError {
    fn italian(&self) -> String {
        match self {
            Self::Empty => "manca l'indirizzo del server".into(),
            Self::InvalidHost(host) => {
                format!("«{host}» non è un indirizzo valido: scrivilo come play.esempio.it")
            }
            Self::InvalidPort(port) => {
                format!("«{port}» non è una porta valida: usa un numero tra 1 e 65535")
            }
        }
    }

    fn english(&self) -> String {
        self.to_string()
    }
}

impl Explain for StatusError {
    fn italian(&self) -> String {
        match self {
            Self::Unreachable => "il server non risponde: è acceso e la porta TCP è aperta?",
            Self::NotNetherNet => {
                "il server risponde ma non accetta NetherNet, che serve dalla versione 26.60"
            }
        }
        .into()
    }

    fn english(&self) -> String {
        self.to_string()
    }
}

impl Explain for JoinError {
    fn italian(&self) -> String {
        match self {
            Self::Offer(detail) => {
                format!("la console ha mandato una richiesta non valida ({detail})")
            }
            Self::NoConnection => "la console non riesce a raggiungere questo dispositivo: \
                                   controlla firewall, VPN e rete ospiti"
                .into(),
            Self::Interrupted => "la console si è fermata prima di entrare".into(),
            Self::Protocol(detail) => {
                format!("questa versione di Minecraft si comporta in modo inatteso ({detail})")
            }
            Self::NewerMinecraft => "questo Minecraft è più nuovo di quelli che BedrockBridge \
                                     conosce: guarda se c'è un aggiornamento dell'app"
                .into(),
            Self::Io(detail) => format!("errore di rete su questo dispositivo ({detail})"),
        }
    }

    fn english(&self) -> String {
        self.to_string()
    }
}

impl Explain for HostError {
    fn italian(&self) -> String {
        match self {
            Self::NoServers => "nessun server da annunciare".into(),
            Self::PortInUse(port) => format!(
                "la porta {port} è occupata: chiudi Minecraft o altre app simili su questo dispositivo"
            ),
            Self::Io(error) => format!("impossibile aprire la rete locale: {error}"),
        }
    }

    fn english(&self) -> String {
        self.to_string()
    }
}

impl Explain for DownloadError {
    fn italian(&self) -> String {
        match self {
            Self::Network => {
                "lo scaricamento si è fermato: controlla la connessione e riprova".into()
            }
            Self::Damaged => "il file scaricato non è quello pubblicato: riprova".into(),
            Self::Storage(error) => {
                format!("non riesco a salvare l'aggiornamento su questo dispositivo: {error}")
            }
            Self::Cancelled => "scaricamento annullato".into(),
        }
    }

    fn english(&self) -> String {
        self.to_string()
    }
}

/// The system already explains its own errors in the phone's language.
impl Explain for io::Error {
    fn italian(&self) -> String {
        self.to_string()
    }

    fn english(&self) -> String {
        self.to_string()
    }
}

impl Explain for Scenery {
    fn italian(&self) -> String {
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
        .into()
    }

    fn english(&self) -> String {
        self.label().into()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn speaks_the_language_of_the_app() {
        // The only test that changes the language: the others run at the same time.
        let port = AddressError::InvalidPort("x".into());
        assert!(port.english().contains("port"));
        assert!(port.italian().contains("porta"));
        for (tag, name) in [("it-IT", "Neve"), ("fr", "Snow"), ("en_US", "Snow")] {
            set_language(tag);
            assert_eq!(Scenery::Snow.explain(), name, "{tag}");
        }
    }
}
