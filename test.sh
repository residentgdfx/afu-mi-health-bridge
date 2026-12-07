#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
p=io/github/residentgdfx/afubridge
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -d "$tmp" \
  "src/main/java/$p/Reading.java" "src/main/java/$p/OpenScaleCsv.java" "src/test/java/$p/OpenScaleCsvTest.java"
java -ea -cp "$tmp" io.github.residentgdfx.afubridge.OpenScaleCsvTest
