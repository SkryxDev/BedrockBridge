#!/bin/sh
# Builds the IPA for a real iPhone in dist/. It is not signed: whoever installs it signs it with their own Apple
# Account, as docs/IPHONE.md explains.
set -eu

root=$(cd "$(dirname "$0")/.." && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

xcodebuild -quiet -project "$root/ios/BedrockBridge.xcodeproj" -scheme BedrockBridge -configuration Release \
    -destination 'generic/platform=iOS' -derivedDataPath "$root/ios/build" \
    CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO CODE_SIGN_IDENTITY="" build

app="$root/ios/build/Build/Products/Release-iphoneos/BedrockBridge.app"

# The simulator would also find libraries left on the Mac; an iPhone only has what is inside the app.
if otool -L "$app/BedrockBridge" | tail -n +2 | grep -vE '^[[:space:]]+(/usr/lib|/System|@rpath)/'; then
    echo "The app depends on a library that is not on the iPhone." >&2
    exit 1
fi

version=$(/usr/libexec/PlistBuddy -c 'Print CFBundleShortVersionString' "$app/Info.plist")
mkdir "$work/Payload"
cp -R "$app" "$work/Payload/"
mkdir -p "$root/dist"
ipa="$root/dist/BedrockBridge-$version.ipa"
rm -f "$ipa"
(cd "$work" && zip -qry "$ipa" Payload)
echo "$ipa"
