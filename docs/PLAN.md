# Plan

Written on 23 December 2026 and kept up to date. One principle: **first prove on a real Xbox what might not work, then
build the apps**.

## Decisions

| Topic | Choice |
|---|---|
| Consoles | Xbox first, then PlayStation and Nintendo Switch. The app asks which one and speaks accordingly |
| Servers | Both the ones we run and other people's |
| Distribution | Private for now: APK for Android, manual install on iPhone |
| Code | Private now, open once it's ready. GPL 3.0 |
| Core | Rust, shared by every app |
| Android | Kotlin with Jetpack Compose |
| iOS | Swift with SwiftUI |
| From Rust to Kotlin and Swift | UniFFI, which generates the code for both |
| RakNet | Not supported: since 26.60 no client uses it |
| Experience | An address, play, and you're in. No DNS, domains or setup for the people who use it |
| Languages | English and Italian, following the phone. The repository is in English |

## Phase 0 · Field test ✅

A trial Android app on the phone of a friend who has an Xbox. The instructions for whoever tries it are in
[FIELD_TEST.md](FIELD_TEST.md). Four questions:

| | Question | Answer |
|---|---|---|
| 1 | Does the server **show up** in the Xbox's LAN list? | **Yes** |
| 2 | Does the **Transfer** to the real server work? | **Yes** |
| 3 | Does the **iPhone** stand a chance? | Open: [see below](#iphone-without-a-paid-account) |
| 4 | Can you join a server **without HTTPS**? | **Yes**, on the one server tried |

On 23 December 2026 a real Xbox with Minecraft **26.71** found the Android phone and got onto a server that the app
reports as having no HTTPS.

## Phase 1 · Rust core ✅

- LAN discovery, including the messages with receipts of 26.70
- NetherNet session, mini server and Transfer
- Server status (`GET /v1/join`), for several servers at once
- Errors explained in words, in the phone's language, instead of numeric codes
- Automatic tests with a simulated console

## Phase 2 · Android app ✅

- List of servers with name, players and live status
- Adding and editing, with the address checked right away
- Play panel that shows every step, and what to do on the console
- Foreground service, so the system doesn't close the app while it waits for the console
- Explanations when something is wrong: no Wi-Fi, VPN, server offline, missing HTTPS
- New versions found on GitHub, downloaded, checked and installed from inside the app

## Phase 3 · iOS app

- [x] The same screens in SwiftUI, complete in the simulator
- [x] An IPA to install by hand, with [instructions](IPHONE.md)
- [ ] A real iPhone and a real console

## Phase 4 · Version 0.3.0

- [x] Choice of console, with its own drawings, words and guide
- [x] The list of servers survives every update, with tests that read the lists of past versions
- [x] Sharing a server with a link or a QR code, through [a page](index.html) that never learns the address
- [x] Moving servers by dragging them, or with the actions of the screen reader
- [x] Starting a server from the app's icon, and on Android from an icon of its own
- [x] Hard cases: Wi-Fi that drops and comes back, a VPN turned on halfway, the phone locked and in deep sleep, a
      console that doesn't get in
- [x] Very large text, tablets, the system's reduced motion
- [x] [A tool](../tools/minecraft.py) that says whether a new Minecraft changes something we rely on
- [ ] A PlayStation and a Switch, tried by someone who has them

Left out on purpose: announcing every server at once, and a linking service.

## Servers without HTTPS

This was meant to be a linking service, because others had reported that Xbox 26.70 refuses servers without HTTPS. Our
test says otherwise, so for now **there is nothing to build**: the app only mentions the missing HTTPS as a possible
cause if the Xbox doesn't get in. If a server turns up where it really is needed, the idea is
[further down](#if-https-were-needed-after-all).

## Phase 5 · Opening up

- [x] English and Italian
- [x] License
- [x] APK signed with a definitive key
- [x] First release, 0.2.1, while the repository is still private
- [ ] Repository public, with GitHub Pages serving `docs/` from `main`: shared links and the notice of new versions need
      both

## Risks

| Risk | Weight | How we deal with it |
|---|---|---|
| iPhone doesn't receive broadcasts | High | The app writes to every address in the home network; otherwise Android or a computer |
| Some Xbox insists on HTTPS | Low, after the field test | Linking service, only if it turns out to be needed |
| A Minecraft update breaks everything | Medium | Protocol isolated in the core, automatic tests, [`tools/minecraft.py`](../tools/minecraft.py) at every new version. If a newer console gets lost, the app says so |
| The `nethernet` library is young | Medium | Pinned version; our fixes offered to the original project |

## If HTTPS were needed after all

BedrockTogether asks only for an address and a port, and its [privacy policy][bt-privacy] mentions a signaling service
hosted on Cloudflare that sees the server's address. We infer that it does this:

```text
Xbox ──HTTPS──▶ linking service ──HTTP──▶ server      only the data needed to connect
Xbox ◀═══════════════ WebRTC ═══════════▶ server      the game itself, direct
```

On paper it holds, because the player's identity is tied to their DTLS certificate and not to whoever carries the
message: the service delivers it untouched. Such a service can live on a free address that already has HTTPS, so we
wouldn't need a domain either.

**Why not a bridge on the phone.** Passing the whole game through the phone looked like the natural alternative, but
whoever joins from the LAN doesn't present their identity, and servers with authentication turned on send them away.

## iPhone without a paid account

**Installing the app by hand works.** A free Apple Account has its [official limits][apple-free]: the profile expires
after 7 days and the app must be installed again, with at most 3 apps per device. [How to do it](IPHONE.md).

**The network is the problem.** The console looks for games with a broadcast, and on iOS receiving one takes the
[`com.apple.developer.networking.multicast`][apple-multicast] permission, which Apple grants on request. No official
page we have read says explicitly whether a free account can have it: we plan as if it couldn't. The simulator doesn't
show the problem, so seeing the app work there is not enough.

Ways out, in order:

1. **Write straight to the console.** This is what the app does now: it sends the server's card to every address in the
   home network, which iOS allows without that permission ([Apple's table][apple-tn]). It works with the simulated
   console; whether a real Xbox accepts an answer it didn't ask for is still to be seen.
2. **Announce from another device**: an Android phone, or a computer with the terminal program.
3. **A paid account** (99 $ a year) and a request for the permission.

## Giving the APK to friends

In Italy today sending the file is enough. Google is introducing [developer verification][android-verification]:
already active in four countries since September 2026, in the rest of the world from 2027, with no date for Italy. For
people who share with a few friends there is a free profile for up to 20 devices.

## Releases

Built on the Mac, without GitHub Actions. Each release carries two files:

- the **APK**, from `cd android && ./gradlew assembleRelease`
- the **IPA**, from `./ios/build-ipa.sh`

The app looks at GitHub's latest release to tell people there is a new version, so the tag must be the version number,
such as `v0.3.0`. The Android app downloads the file ending in `.apk`, and checks its size and SHA-256 against the ones
GitHub publishes. All this works only once the repository is public.

The APK is signed with the definitive key in `~/.bedrockbridge/`, which is not in the repository. Without that folder
Gradle uses the computer's debug key, which is fine for trying the app but not for a release. **The folder needs a
backup:** if the key is lost, nobody can update the app without uninstalling it first. The trial versions before 0.2.1
had the debug key, so they have to be uninstalled once.

[bt-privacy]: https://bedrocktogether.net/privacy/
[apple-free]: https://developer.apple.com/support/compare-memberships/
[apple-multicast]: https://developer.apple.com/documentation/bundleresources/entitlements/com.apple.developer.networking.multicast
[apple-tn]: https://developer.apple.com/documentation/technotes/tn3179-understanding-local-network-privacy
[android-verification]: https://developer.android.com/developer-verification
