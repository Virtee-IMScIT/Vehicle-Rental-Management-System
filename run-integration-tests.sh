#!/usr/bin/env bash
# Database-backed tests (needs MySQL running, sql/vrms_database.sql loaded, config/db.properties set).
# Prefer a scratch database:  sed 's/vrms_db/vrms_test/g' sql/vrms_database.sql | mysql -u root -p
set -e
cd "$(dirname "$0")"
./build.sh
rm -rf bin-test && mkdir -p bin-test
javac -encoding UTF-8 -cp "bin:lib/*" -d bin-test test/IntegrationTest.java
java -cp "bin-test:bin:lib/*" IntegrationTest
