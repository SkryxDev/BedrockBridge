#!/bin/sh
# Compiles the Rust core for the SDK Xcode asks for and generates the Swift code that calls it.
set -eu

root=$(cd "$(dirname "$0")/.." && pwd)
generated="$root/ios/Generated"
case "${PLATFORM_NAME:-iphonesimulator}" in
    iphoneos) target=aarch64-apple-ios ;;
    *) target=aarch64-apple-ios-sim ;;
esac

# Xcode's variables point to the iOS SDK and would break what must be compiled for the Mac.
clean() {
    env -i HOME="$HOME" PATH="$HOME/.cargo/bin:/opt/homebrew/bin:/usr/bin:/bin:/usr/sbin:/sbin" "$@"
}

cd "$root"
clean IPHONEOS_DEPLOYMENT_TARGET="${IPHONEOS_DEPLOYMENT_TARGET:-18.0}" \
    cargo build --release --locked -p bridge-ffi --lib --target "$target"
clean cargo build --locked -p bridge-ffi --lib

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
clean cargo run --quiet --locked -p bridge-ffi --features bindgen --bin uniffi-bindgen -- \
    generate --library target/debug/libbridge_ffi.dylib --language swift --no-format --out-dir "$work"
mv "$work/bridge_ffiFFI.modulemap" "$work/module.modulemap"

# Only changed files are touched, so Xcode does not recompile for nothing.
mkdir -p "$generated"
for file in bridge_ffi.swift bridge_ffiFFI.h module.modulemap; do
    cmp -s "$work/$file" "$generated/$file" || cp "$work/$file" "$generated/$file"
done
