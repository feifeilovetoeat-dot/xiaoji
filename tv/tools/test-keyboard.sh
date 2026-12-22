#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac -encoding UTF-8 -d "$out" src/main/java/cn/xiaoji/cinema/TvPinyin.java tools/TvPinyinTest.java
java -cp "$out" cn.xiaoji.cinema.TvPinyinTest src/main/assets/tv-pinyin.txt
