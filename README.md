<p align="center">
  <img src="docs/assets/banner.svg" alt="BedrockBridge: a bridge of blocks between console, phone and server" width="100%">
</p>

<p align="center">
  <img alt="Status: beta" src="https://img.shields.io/badge/status-beta-ffb36b?style=flat-square">
  <img alt="Core in Rust" src="https://img.shields.io/badge/core-Rust-39465a?style=flat-square&logo=rust&logoColor=white">
  <img alt="Android with Jetpack Compose" src="https://img.shields.io/badge/Android-Jetpack_Compose-39465a?style=flat-square&logo=jetpackcompose&logoColor=white">
  <img alt="iOS with SwiftUI" src="https://img.shields.io/badge/iOS-SwiftUI-39465a?style=flat-square&logo=swift&logoColor=white">
  <img alt="License: GPL 3.0" src="https://img.shields.io/badge/license-GPL_3.0-39465a?style=flat-square">
</p>

<p align="center">
  <a href="#why-it-exists">Why it exists</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="#using-it">Using it</a> ·
  <a href="#architecture">Architecture</a> ·
  <a href="#roadmap">Roadmap</a> ·
  <a href="README.it.md">🇮🇹 Italiano</a>
</p>

---

Consoles don't let you add a Minecraft Bedrock server by typing its address. **BedrockBridge** turns your phone into
the missing piece: it announces your server on the home network, the console finds it among the LAN games, and you're in.

No ads, no tracking, no DNS to change on the console.

<p align="center">
  <img src="docs/assets/screens-en.png" alt="The server list, the play panel, the choice of console and a server shared with a QR code" width="100%">
  <br><em>Android</em>
</p>

<p align="center">
  <img src="docs/assets/iphone-en.png" alt="The app on an iPhone 17 Pro: the server list, the wait for the console, the console on its way to the server and the backgrounds" width="100%">
  <br><em>iPhone</em>
</p>

## Why it exists

I've always had friends who play with me from Bedrock, and we always hit the same wall: getting their console onto my
server. There are apps for that, but the ones we used were full of ads and telemetry, and ugly on top of it. Every
single time we wanted to play, five minutes went by between ads and everything else.

So I made my own. BedrockBridge does one thing, does it fast, and is nice to look at: open it, press play, and your
friends are in. It's open source, so anyone can check that there's nothing else inside.

## How it works

```mermaid
sequenceDiagram
    autonumber
    participant X as Console
    participant B as BedrockBridge
    participant S as Server
    B->>S: What's your name? How many players?
    S-->>B: Name, version, 3/20
    X->>B: Anyone on the LAN? (UDP 7551)
    B-->>X: Yes, here's the server
    X->>B: I'm joining
    B-->>X: Transfer: go to play.example.com
    X->>S: Connecting with my own account
    Note over X,S: From here on the phone is not needed
```

For an instant the console joins an empty world made by the phone, which sends it straight to the real server. Signing
in happens directly between console and server: the app never sees or asks for a password or an account.

<p align="center">
  <img src="docs/assets/bridge.gif" alt="The bridge completes itself as the server and the console are found" width="396">
</p>

The bridge in the app really is being built: the right half when the server answers, the left half when the console
finds the phone. When it's finished, the console walks across.

### Why now

On 27 October 2026 Minecraft **26.60** removed RakNet, the protocol used since forever to find games on the local
network. Tools that only speak RakNet no longer show up in the list.

| | Before | From 26.60 | From 26.70 |
|---|---|---|---|
| **LAN discovery** | RakNet, UDP 19132 | NetherNet, UDP 7551 | same, with receipts |
| **Gameplay** | RakNet | WebRTC (ICE, DTLS, SCTP) | WebRTC |
| **Joining a server** | UDP | HTTP or HTTPS, then WebRTC | same, but some report that Xbox wants HTTPS |

BedrockBridge was born on NetherNet, with nothing left over from RakNet.

## Using it

An address, and a port if it isn't the usual 19132. That's all.

1. Add a server with **+**. Its name and players appear by themselves.
2. Press **play** and open the list of LAN games on the console.
3. Join. Once you're on the server you can close the app.

**To install it:** on Android open the APK, on iPhone follow the [guide with iloader](docs/IPHONE.md).

### What else it does

- **Your console.** Xbox, PlayStation or Nintendo Switch: pick one and the app talks about yours. The bridge works with
  all of them.
- **Sharing a server.** Hold it and choose *Share*: your friend scans the QR code, or opens the link you send.
- **Starting from the Home screen.** Hold the app's icon to find your first servers. On Android a server can have an
  icon of its own.
- **Your list, your way.** Drag a server to move it. Hold it to edit it, remove it, or change its background, with one
  of the ten landscapes or a photo of yours.
- **Updates.** The app tells you when a new version is out. On Android it also downloads and installs it.
- **For everyone.** English and Italian, following the phone. Very large text, screen readers and tablets.

### What works with what

| | Status | Notes |
|---|---|---|
| **Xbox** | ✅ Works | Tried on a real Xbox with Minecraft 26.71 |
| **PlayStation** | To be tried | Same LAN mechanism, from Minecraft 26.60 |
| **Nintendo Switch** | To be tried | Same LAN mechanism, from Minecraft 26.70 |
| **Android** | ✅ Works | Android 8 or later, phones and tablets, as an APK |
| **iPhone** | Works in the simulator | [Installed by hand](docs/IPHONE.md) as an IPA. Not yet tried with a real console: [why it may differ](docs/PLAN.md#iphone-without-a-paid-account) |
| **Mac, Linux, Windows** | From the terminal | Same core, no interface |

Servers: Bedrock Dedicated Server and Geyser with NetherNet on. One without HTTPS worked too, even though
[others report](docs/PROTOCOL.md#5-https-from-2670) that Xbox may refuse them. Realms are not planned.

## Architecture

All the logic lives in a single Rust core. The apps are only the interface.

```mermaid
flowchart TB
    subgraph UI["Interfaces"]
        A["Android<br/>Kotlin + Jetpack Compose"]
        I["iOS<br/>Swift + SwiftUI"]
        C["CLI<br/>macOS, Linux, Windows"]
    end
    F["bridge-ffi<br/>UniFFI"]
    subgraph CORE["Rust"]
        D["LAN discovery"]
        N["NetherNet session"]
        H["Handshake and Transfer"]
        P["Server status"]
        L["Pixel art landscapes"]
    end
    A --> F
    I --> F
    F --> CORE
    C --> CORE
```

```text
BedrockBridge/
├── crates/
│   ├── bridge-core/   network and protocol
│   ├── bridge-art/    the landscapes, drawn in code
│   ├── bridge-ffi/    the way to Kotlin and Swift
│   └── bridge-cli/    the same logic from the terminal
├── android/           Jetpack Compose app
├── ios/               SwiftUI app
├── tools/             licenses of the libraries, check for new Minecraft versions
└── docs/              plan, guides, protocol notes and the page behind shared links
```

## Building

```bash
cargo test                                           # the core, with a simulated console
cargo run -p bridge-cli -- start play.example.com    # the same logic, from the terminal
```

**Android** needs Rust, JDK 21, the Android SDK with NDK `28.2.13676358` and
[`cargo-ndk`](https://github.com/bbqsrc/cargo-ndk). Gradle also compiles the Rust core. The APK ends up in
`android/app/build/outputs/apk/release/`.

```bash
cd android && ./gradlew assembleRelease
```

**iOS** needs Xcode 27 and Rust with the `aarch64-apple-ios` and `aarch64-apple-ios-sim` targets. Open
`ios/BedrockBridge.xcodeproj` and press Run: Xcode compiles the core by itself. For an unsigned IPA in `dist/`:

```bash
./ios/build-ipa.sh
```

Want to lend a hand? Start from [CONTRIBUTING.md](CONTRIBUTING.md). The most useful thing is a trial with a console we
don't have.

## Roadmap

- [x] Protocol research and [plan](docs/PLAN.md)
- [x] Rust core, with automatic tests and a simulated console
- [x] Field test: a real Xbox got onto the server from Android
- [x] Servers without HTTPS: got in with Minecraft 26.71, on the one server tried so far
- [x] Android app
- [x] iOS app, in the simulator
- [x] Choice of console, sharing, shortcuts, updates from inside the app
- [ ] iPhone with a real console
- [ ] PlayStation and Switch
- [x] First public release

## Privacy

No account, no statistics, no advertising. The list of servers stays on the phone. The app talks to your local network,
to the servers you add, and to GitHub when it opens, to ask whether a newer version is out. That last one can be turned
off in the settings.

A shared link carries the server's address after a `#`, a part that browsers don't send: the page that opens it never
tells GitHub, or us, which server it is.

## Thanks

This project stands on the work of people who studied NetherNet in public:
[Mojang/bedrock-protocol-docs](https://github.com/Mojang/bedrock-protocol-docs),
[df-mc/nethernet-spec](https://github.com/df-mc/nethernet-spec),
[bedrock-crustaceans/nethernet](https://github.com/bedrock-crustaceans/nethernet) and
[FlowLabsWorks/NetherNetProxy](https://github.com/FlowLabsWorks/NetherNetProxy).
The idea comes from BedrockTogether, [BedrockConnect](https://github.com/Pugmatt/BedrockConnect) and
[phantom](https://github.com/jhead/phantom).

## License

[GPL 3.0](LICENSE), made by [SkryxDev](https://github.com/SkryxDev). You can use, study and change it; if you
distribute a modified version, its code must stay open too. Third-party code is listed in
[THIRD_PARTY.md](THIRD_PARTY.md).

---

<sub>Independent project, not affiliated with Mojang Studios, Microsoft, Xbox, Sony or Nintendo. *Minecraft* is a trademark of Mojang Synergies AB.</sub>
