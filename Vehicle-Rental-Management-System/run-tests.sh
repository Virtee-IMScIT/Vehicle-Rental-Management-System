#!/usr/bin/env bash
# Builds the app and runs the self-contained test suite (no database needed).
set -e
cd "$(dirname "$0")"
./build.sh
rm -rf bin-test && mkdir -p bin-test
javac -encoding UTF-8 -cp "bin:lib/*" -d bin-test test/TestRunner.java
java -Djava.awt.headless=true -cp "bin-test:bin:lib/*" TestRunner
