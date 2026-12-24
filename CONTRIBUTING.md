# Contributing

Thanks for wanting to help. You don't need to know how to program: the most useful thing right now is **a trial with a
console we don't have**.

## Trying it on your console

It works on a real Xbox. A **PlayStation**, a **Nintendo Switch** and an **iPhone** with any console are still to be
tried. Follow [this guide](docs/FIELD_TEST.md), it takes ten minutes, then
[open an issue](https://github.com/SkryxDev/BedrockBridge/issues) with what it asks for, whether it went well or not.

Before attaching the log, have a look at it: it contains no passwords, but it does contain your server's address and
those of your home network. Remove what you'd rather not publish.

## Reporting a problem

Write which console and which version of Minecraft, which phone, what you expected and what happened instead. A photo of
the screen and the log (**Settings → Log → Share**) often settle it right away.

## Changing the code

How the project is built and how to compile it is in the [README](README.md#architecture). A few habits:

- **All the logic goes in Rust**, in `crates/bridge-core`. Kotlin and Swift only draw and talk to the system.
- **What changes in one app changes in the other too**, unless the system doesn't allow it.
- **Every text exists in English and Italian**: `strings.xml` on Android, `Localizable.xcstrings` on iOS and
  `crates/bridge-ffi/src/words.rs` for the core's messages. Code, comments and commits are in English.
- **No tracking, no advertising, no accounts.** The app contacts only the local network, the servers in the list, and
  GitHub for updates.
- The interface is dark only, in JetBrains Mono, and has to hold up with very large text and with a screen reader.

Before opening a pull request:

```bash
cargo fmt --check && cargo clippy --workspace --all-targets && cargo test --workspace
cd android && ./gradlew :app:testDebugUnitTest
```

On a Mac, the iPhone tests run from Xcode with **Product → Test**. Close BedrockBridge in the simulator first: it uses
the same port as the tests.

If you add or update a library, run `tools/libraries.py`: it rewrites the list of licenses shown in the app. It must be
compatible with the GPL 3.0.

### Trying it without a console

The terminal program does what the phone does, and a simulated console joins it:

```bash
cargo run -p bridge-cli -- start play.example.com
BRIDGE_HOST=127.0.0.1:7551 BRIDGE_CONSOLE=127.0.0.1 cargo test -p bridge-core --test join -- --ignored
```

## When a new Minecraft comes out

```bash
python3 tools/minecraft.py
```

It compares the packets we use with [the ones Mojang describes](https://github.com/Mojang/bedrock-protocol-docs), for the
newest release and the newest preview. If it finds a difference, the place to look is
`crates/bridge-core/src/handshake.rs`, with the recorded packets in `templates.rs`. LAN discovery and HTTPS are not in
those descriptions, so a trial on a real console is always needed. When it goes well, raise `NEWEST_TRIED` in
`handshake.rs`.

## License

By contributing you agree that your code is distributed under the [GPL 3.0](LICENSE), like the rest of the project.
