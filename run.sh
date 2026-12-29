#!/usr/bin/env bash
# Starts VRMS. Build first (./build.sh) and configure config/db.properties (see README).
cd "$(dirname "$0")"
[ -d bin ] || ./build.sh
exec java -cp "bin:lib/*" com.vrms.main.MainApp
