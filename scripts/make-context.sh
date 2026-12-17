#!/usr/bin/env bash
# Membuat dist/KONTEKS.md: satu file berisi AGENTS + MAP + HANDOFF, untuk agen chat (Gemini, dll.)
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p dist
{
  echo "# KONTEKS PROYEK LICIK-HELPER (gabungan AGENTS.md + MAP.md + HANDOFF.md)"
  echo
  echo "Dibuat otomatis oleh scripts/make-context.sh. Jangan diedit; edit file aslinya."
  for f in AGENTS.md MAP.md HANDOFF.md; do
    echo; echo "---"; echo; echo "<!-- FILE: $f -->"; echo
    cat "$f"
  done
} > dist/KONTEKS.md
echo "OK: dist/KONTEKS.md ($(wc -c < dist/KONTEKS.md) byte)"
