#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/.."
exec java -Xmx4g -jar target/yomgaq.jar serve --report reports/kazan "$@"
