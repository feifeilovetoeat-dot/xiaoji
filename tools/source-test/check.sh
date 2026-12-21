#!/bin/bash
# Mac integration smoke test. Uses an in-memory preferences adapter and synchronous callbacks.
set -eu
cd "$(dirname "$0")"
out=$(mktemp -d)
trap 'rm -rf -- "$out"' EXIT
lib="${LAYOUTLIB_JAR:-/Applications/Android Studio.app/Contents/plugins/design-tools/lib/layoutlib.jar}"
sourcepath=../../shared/android/java/cn/xiaoji/cinema
javac -d "$out" -cp "$lib" *.java "$sourcepath/Library.java" "$sourcepath/Sources.java"
java -cp "$out:$lib" cn.xiaoji.cinema.TestSources "${1:-https://www.360zy.com/api.php/provide/vod}"
