//! Pacchetti di scoperta LAN (UDP 7551): cifratura, firma e formato.
//!
//! Ogni datagramma è `HMAC-SHA256 || AES-256-ECB(lunghezza | tipo | mittente | versione | corpo)`.
//! La chiave è pubblica e uguale per tutti: protegge dagli errori, non da chi ascolta.

use aes::Aes256;
use aes::cipher::{Block, BlockCipherDecrypt, BlockCipherEncrypt, KeyInit};
use hmac::{Hmac, Mac};
use sha2::{Digest, Sha256};
use std::sync::LazyLock;

/// Porta su cui le console cercano le partite LAN.
pub const DISCOVERY_PORT: u16 = 7551;
/// Oltre questa lunghezza la console scarta un messaggio di segnalazione.
pub const MAX_SIGNAL_LEN: usize = 1140;

/// 1 dalla 26.70, 0 prima. Solo chi manda 1 capisce i messaggi con conferma.
const VERSION: u64 = 1;
const MAC_LEN: usize = 32;
const BLOCK_LEN: usize = 16;
const HEADER_LEN: usize = 20;

const REQUEST: u16 = 0;
const RESPONSE: u16 = 1;
const MESSAGE: u16 = 2;
const RELIABLE: u16 = 3;
const ACK: u16 = 4;

static KEY: LazyLock<[u8; 32]> =
    LazyLock::new(|| Sha256::digest(0xdead_beef_u64.to_le_bytes()).into());

/// Identifica un messaggio con conferma e la sua ricevuta.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub struct Receipt {
    pub nonce: u64,
    pub sequence: u64,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum Body {
    /// "C'è qualcuno in LAN?"
    Request,
    /// La scheda del mondo, già in binario.
    Response(Vec<u8>),
    /// Un messaggio di segnalazione. `receipt` è presente se il mittente aspetta una conferma.
    Signal {
        recipient: u64,
        receipt: Option<Receipt>,
        text: String,
    },
    Ack {
        recipient: u64,
        receipt: Receipt,
    },
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Packet {
    pub sender: u64,
    pub version: u64,
    pub body: Body,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, thiserror::Error)]
pub enum DecodeError {
    #[error("il datagramma non è un pacchetto NetherNet")]
    NotNetherNet,
    #[error("il pacchetto è incompleto")]
    Truncated,
    #[error("il pacchetto contiene dati non validi")]
    Malformed,
    #[error("tipo di pacchetto sconosciuto: {0}")]
    UnknownKind(u16),
}

pub fn encode(sender: u64, body: &Body) -> Vec<u8> {
    let (kind, content) = match body {
        Body::Request => (REQUEST, Vec::new()),
        Body::Response(card) => {
            let text = hex::encode(card);
            let mut out = (text.len() as u32).to_le_bytes().to_vec();
            out.extend_from_slice(text.as_bytes());
            (RESPONSE, out)
        }
        Body::Signal {
            recipient,
            receipt: None,
            text,
        } => (MESSAGE, message(*recipient, text)),
        Body::Signal {
            recipient,
            receipt: Some(receipt),
            text,
        } => {
            let mut out = receipt_header(*recipient, *receipt);
            out.extend(payload(MESSAGE, sender, &message(*recipient, text)));
            (RELIABLE, out)
        }
        Body::Ack { recipient, receipt } => (ACK, receipt_header(*recipient, *receipt)),
    };
    seal(&payload(kind, sender, &content))
}

pub fn decode(datagram: &[u8]) -> Result<Packet, DecodeError> {
    let payload = open(datagram)?;
    let mut reader = Reader(&payload);
    let (kind, sender, version) = reader.header()?;
    let body = match kind {
        REQUEST => Body::Request,
        RESPONSE => {
            let len = reader.u32()? as usize;
            let text = reader.take(len)?;
            Body::Response(hex::decode(text).map_err(|_| DecodeError::Malformed)?)
        }
        MESSAGE => {
            let (recipient, text) = reader.message()?;
            Body::Signal {
                recipient,
                receipt: None,
                text,
            }
        }
        RELIABLE => {
            let recipient = reader.u64()?;
            let receipt = reader.receipt()?;
            // Dentro c'è un messaggio completo, con la propria intestazione.
            let (inner_kind, inner_sender, _) = reader.header()?;
            let (inner_recipient, text) = reader.message()?;
            if inner_kind != MESSAGE || inner_sender != sender || inner_recipient != recipient {
                return Err(DecodeError::Malformed);
            }
            Body::Signal {
                recipient,
                receipt: Some(receipt),
                text,
            }
        }
        ACK => Body::Ack {
            recipient: reader.u64()?,
            receipt: reader.receipt()?,
        },
        other => return Err(DecodeError::UnknownKind(other)),
    };
    Ok(Packet {
        sender,
        version,
        body,
    })
}

fn payload(kind: u16, sender: u64, content: &[u8]) -> Vec<u8> {
    let len = HEADER_LEN + content.len();
    let mut out = Vec::with_capacity(len + BLOCK_LEN);
    out.extend_from_slice(&(len as u16).to_le_bytes());
    out.extend_from_slice(&kind.to_le_bytes());
    out.extend_from_slice(&sender.to_le_bytes());
    out.extend_from_slice(&VERSION.to_le_bytes());
    out.extend_from_slice(content);
    out
}

fn message(recipient: u64, text: &str) -> Vec<u8> {
    let mut out = recipient.to_le_bytes().to_vec();
    out.extend_from_slice(&(text.len() as u32).to_le_bytes());
    out.extend_from_slice(text.as_bytes());
    out
}

fn receipt_header(recipient: u64, receipt: Receipt) -> Vec<u8> {
    [recipient, receipt.nonce, receipt.sequence]
        .iter()
        .flat_map(|v| v.to_le_bytes())
        .collect()
}

fn mac() -> Hmac<Sha256> {
    <Hmac<Sha256> as KeyInit>::new_from_slice(KEY.as_slice()).expect("HMAC accetta ogni chiave")
}

fn seal(payload: &[u8]) -> Vec<u8> {
    let tag = mac().chain_update(payload).finalize().into_bytes();
    let pad = BLOCK_LEN - payload.len() % BLOCK_LEN;
    let mut data = payload.to_vec();
    data.resize(payload.len() + pad, pad as u8);
    let (blocks, _) = Block::<Aes256>::slice_as_chunks_mut(&mut data);
    Aes256::new((&*KEY).into()).encrypt_blocks(blocks);
    [tag.as_slice(), &data].concat()
}

fn open(datagram: &[u8]) -> Result<Vec<u8>, DecodeError> {
    let (tag, data) = datagram
        .split_at_checked(MAC_LEN)
        .filter(|(_, data)| !data.is_empty() && data.len().is_multiple_of(BLOCK_LEN))
        .ok_or(DecodeError::NotNetherNet)?;
    let mut data = data.to_vec();
    let (blocks, _) = Block::<Aes256>::slice_as_chunks_mut(&mut data);
    Aes256::new((&*KEY).into()).decrypt_blocks(blocks);

    let pad = data.last().copied().unwrap_or(0) as usize;
    if pad == 0 || pad > BLOCK_LEN || !data[data.len() - pad..].iter().all(|b| *b as usize == pad) {
        return Err(DecodeError::NotNetherNet);
    }
    data.truncate(data.len() - pad);
    mac()
        .chain_update(&data)
        .verify_slice(tag)
        .map_err(|_| DecodeError::NotNetherNet)?;
    Ok(data)
}

struct Reader<'a>(&'a [u8]);

impl<'a> Reader<'a> {
    fn take(&mut self, len: usize) -> Result<&'a [u8], DecodeError> {
        let (head, tail) = self.0.split_at_checked(len).ok_or(DecodeError::Truncated)?;
        self.0 = tail;
        Ok(head)
    }

    fn array<const N: usize>(&mut self) -> Result<[u8; N], DecodeError> {
        Ok(self.take(N)?.try_into().expect("lunghezza già verificata"))
    }

    fn u16(&mut self) -> Result<u16, DecodeError> {
        self.array().map(u16::from_le_bytes)
    }

    fn u32(&mut self) -> Result<u32, DecodeError> {
        self.array().map(u32::from_le_bytes)
    }

    fn u64(&mut self) -> Result<u64, DecodeError> {
        self.array().map(u64::from_le_bytes)
    }

    fn receipt(&mut self) -> Result<Receipt, DecodeError> {
        Ok(Receipt {
            nonce: self.u64()?,
            sequence: self.u64()?,
        })
    }

    /// Tipo, mittente e versione. La lunghezza dichiarata non serve: conta quella reale.
    fn header(&mut self) -> Result<(u16, u64, u64), DecodeError> {
        self.u16()?;
        Ok((self.u16()?, self.u64()?, self.u64()?))
    }

    /// Il gioco può scrivere più testo di quanto dichiara: il messaggio prosegue fino in fondo.
    fn message(&mut self) -> Result<(u64, String), DecodeError> {
        let recipient = self.u64()?;
        let declared = self.u32()? as usize;
        if declared > self.0.len() {
            return Err(DecodeError::Truncated);
        }
        let text = std::str::from_utf8(self.take(self.0.len())?)
            .map_err(|_| DecodeError::Malformed)?
            .to_owned();
        Ok((recipient, text))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn ogni_pacchetto_sopravvive_al_giro_completo() {
        let receipt = Receipt {
            nonce: 7,
            sequence: 9,
        };
        let text = "CONNECTREQUEST 1 v=0".to_owned();
        for body in [
            Body::Request,
            Body::Response(vec![7, 1, 2, 255]),
            Body::Signal {
                recipient: 5,
                receipt: None,
                text: text.clone(),
            },
            Body::Signal {
                recipient: 5,
                receipt: Some(receipt),
                text,
            },
            Body::Ack {
                recipient: 5,
                receipt,
            },
        ] {
            let packet = decode(&encode(42, &body)).unwrap();
            assert_eq!((packet.sender, packet.version), (42, VERSION));
            assert_eq!(packet.body, body);
        }
    }

    #[test]
    fn le_dimensioni_coincidono_con_quelle_osservate() {
        // Richiesta di 64 byte: GeyserMC/Geyser#6853. Conferma di 80: CloudburstMC/Network#117.
        assert_eq!(encode(1, &Body::Request).len(), 64);
        let ack = Body::Ack {
            recipient: 1,
            receipt: Receipt {
                nonce: 1,
                sequence: 1,
            },
        };
        assert_eq!(encode(1, &ack).len(), 80);
    }

    #[test]
    fn legge_un_pacchetto_catturato_da_una_switch() {
        let hex = include_str!("../tests/fixtures/switch-26.70-connectrequest.hex");
        let packet = decode(&hex::decode(hex.trim()).unwrap()).unwrap();
        assert_eq!(packet.version, 1);
        let Body::Signal {
            receipt: Some(receipt),
            text,
            ..
        } = packet.body
        else {
            panic!("atteso un messaggio con conferma");
        };
        assert_eq!(receipt.sequence, 6);
        assert!(text.starts_with("CONNECTREQUEST 1267263529540824164 v=0\r\n"));
    }

    #[test]
    fn rifiuta_dati_estranei_o_alterati_senza_andare_in_panico() {
        assert_eq!(decode(b""), Err(DecodeError::NotNetherNet));
        assert_eq!(decode(&[0; 64]), Err(DecodeError::NotNetherNet));
        let good = encode(1, &Body::Request);
        for i in 0..good.len() {
            let mut bad = good.clone();
            bad[i] ^= 1;
            assert!(decode(&bad).is_err(), "byte {i} alterato ma accettato");
            assert!(decode(&good[..i]).is_err());
        }
    }
}
