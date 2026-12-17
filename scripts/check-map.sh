#!/usr/bin/env bash
# Pastikan setiap file proyek disebut di MAP.md (cek nama file saja).
set -euo pipefail
cd "$(dirname "$0")/.."
missing=0
while IFS= read -r f; do
  b=$(basename "$f")
  case "$b" in strings.xml|gradle.properties|.gitignore) continue;; esac
  if ! grep -qF "$b" MAP.md; then echo "BELUM ADA DI MAP.md: $f"; missing=1; fi
done < <(find . -type f \( -name '*.kt' -o -name '*.kts' -o -name '*.xml' -o -name '*.sh' -o -name '*.yml' -o -name '*.md' \) \
  -not -path './dist/*' -not -path './.gradle/*' -not -path '*/build/*')
[ $missing -eq 0 ] && echo "MAP.md lengkap."
exit $missing
