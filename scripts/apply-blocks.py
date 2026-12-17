#!/usr/bin/env python3
"""Terapkan balasan agen chat ke proyek.

Pemakaian: python3 scripts/apply-blocks.py balasan.txt [--dry-run]

Format balasan agen (satu blok per file, isi file LENGKAP):
=== FILE: app/src/main/kotlin/id/licikhelper/core/ImageWriter.kt ===
...isi file...
=== END ===
Boleh dibungkus pagar kode ``` di dalam blok; akan dibuang otomatis.
Hapus file: blok dengan isi tepat `DELETE`.
"""
import re, sys
from pathlib import Path

root = Path(__file__).resolve().parent.parent
args = [a for a in sys.argv[1:] if not a.startswith("--")]
dry = "--dry-run" in sys.argv
if len(args) != 1:
    sys.exit(__doc__)

text = Path(args[0]).read_text(encoding="utf-8")
pat = re.compile(r"^=== FILE: (.+?) ===\n(.*?)\n?^=== END ===", re.M | re.S)
blocks = pat.findall(text)
if not blocks:
    sys.exit("Tidak ada blok '=== FILE: ... ===' ... '=== END ===' ditemukan.")

# Validasi semua path dulu; tidak ada yang ditulis jika satu saja tidak aman.
for rel, _ in blocks:
    rel = rel.strip()
    p = (root / rel).resolve()
    if rel.startswith("/") or ".." in Path(rel).parts or root not in p.parents:
        sys.exit(f"DITOLAK (path tidak aman): {rel}. Tidak ada file yang ditulis.")

for rel, body in blocks:
    rel = rel.strip()
    p = (root / rel).resolve()
    lines = body.split("\n")
    if lines and lines[0].startswith("```"):
        lines = lines[1:]
    if lines and lines[-1].strip() == "```":
        lines = lines[:-1]
    content = "\n".join(lines).rstrip("\n") + "\n"
    if content.strip() == "DELETE":
        print(("[dry] " if dry else "") + f"hapus  {rel}")
        if not dry and p.exists():
            p.unlink()
        continue
    print(("[dry] " if dry else "") + f"tulis  {rel} ({len(content)} byte)")
    if not dry:
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text(content, encoding="utf-8")

print("Selesai. Lanjut: bash scripts/check-map.sh && bash scripts/make-zip.sh")
  
