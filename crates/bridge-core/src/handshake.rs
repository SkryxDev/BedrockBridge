//! The smallest possible Bedrock server: just enough for the console to believe it joined a world,
//! then the Transfer packet towards the real server.
//!
//! The console's Login is neither read nor kept: the destination server authenticates it.

use crate::templates;
use flate2::Compression;
use flate2::read::{DeflateDecoder, DeflateEncoder};
use std::io::Read;

const LOGIN: u32 = 1;
const PLAY_STATUS: u32 = 2;
const RESOURCE_PACKS_INFO: u32 = 6;
const RESOURCE_PACK_STACK: u32 = 7;
const RESOURCE_PACK_RESPONSE: u32 = 8;
const START_GAME: u32 = 11;
const REQUEST_CHUNK_RADIUS: u32 = 69;
const CHUNK_RADIUS_UPDATED: u32 = 70;
const TRANSFER: u32 = 85;
const PLAYER_INITIALISED: u32 = 113;
const NETWORK_SETTINGS: u32 = 143;
const PLAYER_AUTH_INPUT: u32 = 144;
const ITEM_REGISTRY: u32 = 162;
const REQUEST_NETWORK_SETTINGS: u32 = 193;

/// The newest version a real console got in with. To be raised after a successful trial, once
/// tools/minecraft.py has nothing left to say about it.
pub const NEWEST_TRIED: u32 = 2259; // v1.26.71

const PROTOCOL_26_70: u32 = 2259;
const COMPRESSION_THRESHOLD: usize = 256;
const MAX_BATCH: u64 = 4 << 20;
const UNCOMPRESSED: u8 = 0xff;
const DEFLATE: u8 = 0;

#[derive(Debug, thiserror::Error)]
pub enum HandshakeError {
    #[error("the console sent unreadable data")]
    Malformed,
    #[error("the console refused the resource packs")]
    PacksRefused,
}

#[derive(Debug, PartialEq, Eq)]
pub struct Frame {
    pub id: u32,
    pub payload: Vec<u8>,
}

impl Frame {
    fn new(id: u32, payload: impl Into<Vec<u8>>) -> Self {
        Self {
            id,
            payload: payload.into(),
        }
    }

    fn template(id: u32, hex: &str) -> Self {
        Self::new(id, hex::decode(hex).expect("valid hexadecimal template"))
    }
}

/// A console's join sequence. It does no networking: it takes messages and returns replies.
pub struct Handshake {
    host: String,
    port: u16,
    protocol: Option<u32>,
    compressed: bool,
    transferred: bool,
}

impl Handshake {
    pub fn new(host: impl Into<String>, port: u16) -> Self {
        Self {
            host: host.into(),
            port,
            protocol: None,
            compressed: false,
            transferred: false,
        }
    }

    /// True once the Transfer has been produced: all that is left is to deliver it.
    pub fn is_transferred(&self) -> bool {
        self.transferred
    }

    /// The protocol version declared by the console.
    pub fn protocol(&self) -> Option<u32> {
        self.protocol
    }

    pub fn on_message(&mut self, data: &[u8]) -> Result<Vec<Vec<u8>>, HandshakeError> {
        let mut out = Vec::new();
        for frame in decode_batch(data, self.compressed)? {
            let replies = self.on_frame(&frame)?;
            let sent: Vec<u32> = replies.iter().flatten().map(|f| f.id).collect();
            // Player movements arrive all the time and say nothing.
            if frame.id != PLAYER_AUTH_INPUT {
                tracing::debug!(received = frame.id, bytes = frame.payload.len(), sent = ?sent, "game packet");
            }
            for reply in replies {
                out.push(encode_batch(&reply, self.compressed));
                if reply.iter().any(|f| f.id == NETWORK_SETTINGS) {
                    self.compressed = true;
                }
            }
        }
        Ok(out)
    }

    fn on_frame(&mut self, frame: &Frame) -> Result<Vec<Vec<Frame>>, HandshakeError> {
        Ok(match frame.id {
            REQUEST_NETWORK_SETTINGS => {
                let protocol = frame
                    .payload
                    .first_chunk()
                    .map(|b| u32::from_be_bytes(*b))
                    .ok_or(HandshakeError::Malformed)?;
                tracing::debug!(protocol, "console version");
                self.protocol = Some(protocol);
                let mut settings = Frame::template(NETWORK_SETTINGS, templates::NETWORK_SETTINGS);
                if protocol < PROTOCOL_26_70 {
                    settings.payload.pop();
                }
                vec![vec![settings]]
            }
            LOGIN => vec![
                vec![Frame::new(PLAY_STATUS, [0, 0, 0, 0])],
                vec![Frame::new(RESOURCE_PACKS_INFO, [0; 22])],
            ],
            RESOURCE_PACK_RESPONSE => match frame.payload.first() {
                None => return Err(HandshakeError::Malformed),
                Some(0) => return Err(HandshakeError::PacksRefused),
                Some(3) => vec![vec![
                    Frame::template(313, templates::PACKET_313),
                    Frame::template(337, templates::PACKET_337),
                    Frame::template(START_GAME, templates::START_GAME),
                    Frame::new(ITEM_REGISTRY, [0]),
                ]],
                Some(_) => vec![vec![Frame::template(
                    RESOURCE_PACK_STACK,
                    templates::PACK_STACK,
                )]],
            },
            REQUEST_CHUNK_RADIUS => vec![vec![
                Frame::new(CHUNK_RADIUS_UPDATED, [0x20]),
                Frame::new(PLAY_STATUS, [0, 0, 0, 3]),
                Frame::new(145, [0, 0]),
            ]],
            PLAYER_INITIALISED if !self.transferred => {
                self.transferred = true;
                vec![vec![Frame::new(TRANSFER, self.transfer())]]
            }
            _ => Vec::new(),
        })
    }

    fn transfer(&self) -> Vec<u8> {
        let mut out = Vec::with_capacity(self.host.len() + 8);
        write_varuint(&mut out, self.host.len() as u32);
        out.extend_from_slice(self.host.as_bytes());
        out.extend_from_slice(&self.port.to_le_bytes());
        out.extend_from_slice(&[0, 0]); // do not reload the world, no extra information
        if self.protocol.unwrap_or(0) >= PROTOCOL_26_70 {
            out.push(0); // no custom screen
        }
        out
    }
}

/// The destination held in a Transfer. Used by tests and diagnostics.
pub fn read_transfer(frame: &Frame) -> Option<(String, u16)> {
    if frame.id != TRANSFER {
        return None;
    }
    let (len, used) = read_varuint(&frame.payload)?;
    let rest = &frame.payload[used..];
    let (host, rest) = rest.split_at_checked(len as usize)?;
    let port = u16::from_le_bytes(*rest.first_chunk()?);
    Some((String::from_utf8(host.to_vec()).ok()?, port))
}

pub fn encode_batch(frames: &[Frame], compressed: bool) -> Vec<u8> {
    let mut body = Vec::new();
    for frame in frames {
        let mut packet = Vec::with_capacity(frame.payload.len() + 2);
        write_varuint(&mut packet, frame.id);
        packet.extend_from_slice(&frame.payload);
        write_varuint(&mut body, packet.len() as u32);
        body.extend(packet);
    }
    if !compressed {
        return body;
    }
    if body.len() < COMPRESSION_THRESHOLD {
        body.insert(0, UNCOMPRESSED);
        return body;
    }
    let mut out = vec![DEFLATE];
    DeflateEncoder::new(body.as_slice(), Compression::default())
        .read_to_end(&mut out)
        .expect("compressing in memory cannot fail");
    out
}

pub fn decode_batch(data: &[u8], compressed: bool) -> Result<Vec<Frame>, HandshakeError> {
    let inflated;
    let mut rest = data;
    if compressed {
        match data.split_first() {
            Some((&UNCOMPRESSED, body)) => rest = body,
            Some((&DEFLATE, body)) => {
                let mut plain = Vec::new();
                DeflateDecoder::new(body)
                    .take(MAX_BATCH + 1)
                    .read_to_end(&mut plain)
                    .map_err(|_| HandshakeError::Malformed)?;
                if plain.len() as u64 > MAX_BATCH {
                    return Err(HandshakeError::Malformed);
                }
                inflated = plain;
                rest = &inflated;
            }
            _ => return Err(HandshakeError::Malformed),
        }
    }
    let mut frames = Vec::new();
    while !rest.is_empty() {
        let (len, used) = read_varuint(rest).ok_or(HandshakeError::Malformed)?;
        let (packet, tail) = rest[used..]
            .split_at_checked(len as usize)
            .ok_or(HandshakeError::Malformed)?;
        let (header, used) = read_varuint(packet).ok_or(HandshakeError::Malformed)?;
        frames.push(Frame::new(header & 0x3ff, &packet[used..]));
        rest = tail;
    }
    Ok(frames)
}

fn write_varuint(out: &mut Vec<u8>, mut value: u32) {
    while value >= 0x80 {
        out.push(value as u8 | 0x80);
        value >>= 7;
    }
    out.push(value as u8);
}

fn read_varuint(data: &[u8]) -> Option<(u32, usize)> {
    let mut value = 0;
    for (i, byte) in data.iter().take(5).enumerate() {
        value |= u32::from(byte & 0x7f) << (7 * i);
        if byte & 0x80 == 0 {
            return Some((value, i + 1));
        }
    }
    None
}

#[cfg(test)]
mod tests {
    use super::*;

    fn send(handshake: &mut Handshake, compressed: bool, id: u32, payload: &[u8]) -> Vec<Frame> {
        let batch = encode_batch(&[Frame::new(id, payload)], compressed);
        let replies = handshake.on_message(&batch).unwrap();
        let reply_compressed = id != REQUEST_NETWORK_SETTINGS;
        replies
            .iter()
            .flat_map(|r| decode_batch(r, reply_compressed).unwrap())
            .collect()
    }

    fn ids(frames: &[Frame]) -> Vec<u32> {
        frames.iter().map(|f| f.id).collect()
    }

    #[test]
    fn the_full_sequence_ends_with_the_transfer() {
        for (protocol, settings_len, extra) in [
            (2225, 10, 0),
            (PROTOCOL_26_70, 11, 1),
            (NEWEST_TRIED + 1, 11, 1),
        ] {
            let mut h = Handshake::new("play.esempio.it", 19133);
            let settings = send(
                &mut h,
                false,
                REQUEST_NETWORK_SETTINGS,
                &u32::to_be_bytes(protocol),
            );
            assert_eq!(ids(&settings), [NETWORK_SETTINGS]);
            assert_eq!(settings[0].payload.len(), settings_len);
            assert_eq!(h.protocol(), Some(protocol));

            let login = send(&mut h, true, LOGIN, &[1; 5000]);
            assert_eq!(ids(&login), [PLAY_STATUS, RESOURCE_PACKS_INFO]);
            assert_eq!(
                ids(&send(&mut h, true, RESOURCE_PACK_RESPONSE, &[2])),
                [RESOURCE_PACK_STACK]
            );
            let start = send(&mut h, true, RESOURCE_PACK_RESPONSE, &[3]);
            assert_eq!(ids(&start), [313, 337, START_GAME, ITEM_REGISTRY]);
            let spawn = send(&mut h, true, REQUEST_CHUNK_RADIUS, &[8, 8]);
            assert_eq!(ids(&spawn), [CHUNK_RADIUS_UPDATED, PLAY_STATUS, 145]);
            assert!(!h.is_transferred());

            let transfer = send(&mut h, true, PLAYER_INITIALISED, &[1]);
            assert_eq!(
                read_transfer(&transfer[0]),
                Some(("play.esempio.it".into(), 19133))
            );
            assert_eq!(transfer[0].payload.len(), 1 + 15 + 2 + 2 + extra);
            assert!(h.is_transferred());
            assert!(send(&mut h, true, PLAYER_INITIALISED, &[1]).is_empty());
        }
    }

    #[test]
    fn invalid_data_gives_an_error_not_a_panic() {
        for data in [&[0xff_u8, 0x80][..], &[0, 1, 2, 3], &[9, 9], &[]] {
            assert!(decode_batch(data, true).is_err());
        }
        assert!(decode_batch(&[200, 1, 0], false).is_err());
    }
}
