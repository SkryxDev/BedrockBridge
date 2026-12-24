# Protocol notes

Gathered on 23 December 2026. Every point names its source. What we have seen for ourselves, on a real Xbox with
Minecraft 26.71, is marked **tried**.

## What changed

| Version | Date | Effect | Source |
|---|---|---|---|
| 26.50 | September 2026 | NetherNet becomes the dedicated server's default transport | [NetherNetProxy][nnp] |
| 26.60 | 27 October 2026 | The client no longer uses RakNet, neither for servers nor for the LAN | [BedrockConnect #723][bc723], [Geyser #6853][g6853] |
| 26.70 | December 2026 | LAN messages with receipts; Xbox reported to join servers only over HTTPS | [NetherNetProxy][nnp], [Cloudburst #117][cb117] |

A capture in [Geyser #6853][g6853] shows a 26.60 client for Windows sending a 64-byte broadcast to UDP port 7551 every
2 seconds, and nothing to the old 19132.

## 1. LAN discovery (UDP 7551)

**Tried.** The console broadcasts a request, and whoever hosts answers with the world's card. Every packet is:

```text
HMAC-SHA256 (32 bytes) || AES-256-ECB, PKCS#7 ( length u16 | type u16 | sender u64 | version u64 | body )
key = SHA-256( 0xdeadbeef as a little-endian u64 )
```

| Type | Name | Notes |
|---|---|---|
| 0 | Request | empty body |
| 1 | Response | the world's card, in hexadecimal |
| 2 | Message | signaling, about 1140 bytes at most |
| 3 | Reliable message | since 26.70, repeated until the receipt arrives |
| 4 | Receipt | since 26.70, 42 bytes in clear, 80 encrypted |

The receipt (type 4) swaps sender and recipient and copies the session and the sequence number. Without it, the Switch
repeats the request and gives up after about three seconds ([Cloudburst #117][cb117]).

## 2. Signaling

Plain text, `TYPE connectionId data`: `CONNECTREQUEST` carries the SDP offer, `CONNECTRESPONSE` the answer,
`CANDIDATEADD` an ICE candidate, `CONNECTERROR` an error.

Towards a remote server HTTP is used instead ([Mojang's official guide][guide]):

- `GET /v1/join` returns name, version and players. We use it too, to fill in the LAN card.
- `POST /v1/join/{networkId}` exchanges the SDP offer and answer.

## 3. Session

WebRTC with two data channels, `ReliableDataChannel` and `UnreliableDataChannel`. Large messages are split into
segments, each with a first byte that counts how many are left.

## 4. Identity: the constraint that decides the architecture

When it joins a **remote server**, the console attaches a signed identity tied to the DTLS certificate of *that*
connection. When it joins a **LAN** game it doesn't send one. It follows that:

- simply forwarding the traffic is refused by servers that require it (`IDENTITY_NOT_ALLOWED`, code 37, [NetherNetProxy][nnp]);
- the identity can't be copied or reused;
- with the **Transfer** packet the problem disappears, because it's the console that connects to the server. **Tried.**

The Transfer is ignored if it arrives before the console believes it is in a world. So a small server is needed that
plays out the initial sequence, up to `StartGame` and beyond ([details][how]).

## 5. HTTPS from 26.70

[NetherNetProxy][nnp] reports that after the Transfer an Xbox on 26.70 contacts the server only over HTTPS and refuses
self-signed certificates, and one user solved the problem by adding a certificate to Geyser ([issue #12][nnp12]).

**Tried, and it went differently.** On 23 December 2026 an Xbox with Minecraft 26.71 got onto a server that BedrockBridge
reports as having no HTTPS. It's a single server, so we don't know yet what makes the difference: it may depend on the
version, on the server software or on how the check was made. Until we know more, the app doesn't stop anyone and only
mentions the missing HTTPS as a possible cause.

If an Xbox does refuse your server, a Let's Encrypt certificate is enough, with Caddy or in
[Geyser's settings][geyser-https].

## What comes next

Mojang publishes a description of every packet, for releases and previews. [`tools/minecraft.py`](../tools/minecraft.py)
compares the ones our small server exchanges. The outcome on 24 December 2026:

- **26.70 → 26.71**: nothing we use has changed.
- **1.27.0-preview.22** (protocol 2272): an optional field about chat in StartGame, and a compression we don't choose. The
  bridge should keep working as it is, but nobody has tried it yet.

Discovery on the local network and HTTPS are not in those descriptions: only a real console tells.

## Rust libraries

[`nethernet`](https://crates.io/crates/nethernet) 0.1.1 (Apache-2.0) covers discovery, signaling, ICE, DTLS, SCTP and
identity, without depending on a runtime. As of 23 December 2026 its main branch only knows types 0, 1 and 2: for 26.70
types 3 and 4 are missing. There is a [fix in progress in a fork][fork], not yet offered to the project.

[nnp]: https://github.com/FlowLabsWorks/NetherNetProxy
[nnp12]: https://github.com/FlowLabsWorks/NetherNetProxy/issues/12
[how]: https://github.com/FlowLabsWorks/NetherNetProxy/blob/main/docs/HOW-IT-WORKS.md
[cb117]: https://github.com/CloudburstMC/Network/issues/117
[g6853]: https://github.com/GeyserMC/Geyser/issues/6853
[bc723]: https://github.com/Pugmatt/BedrockConnect/issues/723
[guide]: https://github.com/Mojang/bedrock-protocol-docs/blob/main/additional_docs/NetherNetOnboardingGuide.md
[geyser-https]: https://geysermc.org/wiki/geyser/nethernet-https/
[fork]: https://github.com/michelbb/nethernet/tree/fix/1-reliable-lan-packets
