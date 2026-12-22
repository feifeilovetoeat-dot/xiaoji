#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build
app="build/小集影视.app"
out="$app/Contents"
mkdir -p "$out/MacOS" "$out/Resources"
cp Resources/{calico.png,sources.json,featured.json} "$out/Resources/"
cp Info.plist "$out/"
icons=build/Calico.iconset
mkdir -p "$icons"
for n in 16 32 128 256 512; do
    sips -Z "$n" Resources/calico.png --out "$icons/icon_$n"x"$n.png" >/dev/null
    sips -Z $((2*n)) Resources/calico.png --out "$icons/icon_$n"x"$n@2x.png" >/dev/null
done
iconutil -c icns "$icons" -o "$out/Resources/Calico.icns"
for arch in arm64 x86_64; do
    xcrun swiftc -swift-version 5 -target "$arch-apple-macosx13.0" -O -whole-module-optimization Sources.swift Catalog.swift Player.swift Manage.swift App.swift -o "build/$arch"
done
lipo -create build/arm64 build/x86_64 -output "$out/MacOS/Xiaoji"
codesign -f -s - --timestamp=none "$app"
codesign --verify --strict --all-architectures "$app"
ditto -c -k --keepParent "$app" "build/Xiaoji-Mac-1.1.1.zip"
