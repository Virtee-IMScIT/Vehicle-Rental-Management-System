#!/usr/bin/env bash
# Compiles the application into ./bin  (needs a JDK 11+; javac must be on PATH)
set -e
cd "$(dirname "$0")"
rm -rf bin && mkdir -p bin
SOURCES="$(mktemp)"
find src -name '*.java' > "$SOURCES"
javac -encoding UTF-8 -cp "lib/*" -d bin @"$SOURCES"
rm -f "$SOURCES"
echo "Build OK -> bin/"
