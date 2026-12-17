# AGENTS.md — BACA INI SAJA DULU (±1 menit)

Proyek: **LiCik-Helper**, app Android penulis image ke flashdisk/SD via USB OTG (non-root).
Bahasa kerja: Indonesia. Build hanya lewat terminal + GitHub Actions.

## Cara kerja (hemat token)

1. **Jangan** menjalankan `ls`/`find`/`tree` atau membaca seluruh repo. Daftar file lengkap + isinya ada di `MAP.md`.
2. Baca `MAP.md` → cari baris tugasmu di tabel "Tugas → file" → buka **hanya** file itu.
3. Status dan antrean tugas ada di `HANDOFF.md` (bagian Status dan TODO). Kerjakan TODO nomor teratas kecuali pemilik meminta lain.
4. `docs/RENCANA.md` hanya dibaca bila perlu keputusan produk; jangan dibaca rutin.

## Aturan wajib

- Setiap ada file baru/berubah: perbarui `MAP.md` (baris file itu), `HANDOFF.md` (Status + Riwayat), dan `CHANGELOG.md` (bagian Belum dirilis), jalankan `scripts/check-map.sh`, lalu **buat ulang zip** (`scripts/make-zip.sh`) dan kirim ke pemilik. Pemilik pindah-pindah agen; zip = sumber kebenaran.
- Jangan klaim "build lolos" tanpa benar-benar menjalankan build; tulis apa yang diuji.
- Jangan ubah versi dependensi tanpa alasan; versi ada di `build.gradle.kts` dan `app/build.gradle.kts`.

## Perintah

```
gradle wrapper --gradle-version 8.10.2   # sekali
./gradlew test assembleDebug
bash scripts/check-map.sh                # semua file tercatat di MAP.md?
bash scripts/make-zip.sh                 # -> dist/licik-helper.zip
```
