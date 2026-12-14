#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/.."
mvn -B -ntp verify
exec java -Xmx6g -jar target/yomgaq.jar run "$@"
