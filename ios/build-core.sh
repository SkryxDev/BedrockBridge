#!/bin/sh
# Compila il core Rust per l'SDK richiesto da Xcode e genera il codice Swift che lo chiama.
set -eu

root=$(cd "$(dirname "$0")/.." && pwd)
generated="$root/ios/Generated"
case "${PLATFORM_NAME:-iphonesimulator}" in
    iphoneos) target=aarch64-apple-ios ;;
    *) target=aarch64-apple-ios-sim ;;
esac

# Le variabili di Xcode puntano all'SDK di iOS e romperebbero ciò che va compilato per il Mac.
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

# Si toccano solo i file cambiati, così Xcode non ricompila per niente.
mkdir -p "$generated"
for file in bridge_ffi.swift bridge_ffiFFI.h module.modulemap; do
    cmp -s "$work/$file" "$generated/$file" || cp "$work/$file" "$generated/$file"
done
