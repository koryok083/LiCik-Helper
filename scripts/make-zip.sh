#!/usr/bin/env bash
# Membuat zip proyek lengkap (tanpa build output) di dist/licik-helper.zip
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p dist
rm -f dist/licik-helper.zip
zip -r dist/licik-helper.zip . -x "dist/*" ".gradle/*" "build/*" "app/build/*" ".idea/*" "local.properties" "*.jks" "*.keystore" ".git/*"
bash scripts/make-context.sh
echo "OK: dist/licik-helper.zip"
