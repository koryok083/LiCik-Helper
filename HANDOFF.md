# HANDOFF: status dan antrean tugas

> Pintu masuk agen: `AGENTS.md`. Peta file: `MAP.md`. Jangan scan direktori.

Pemilik berpindah-pindah agen AI karena keterbatasan token. Proyek ini berpindah tangan
lewat **file zip**. Zip adalah sumber kebenaran.

## Kalimat pembuka sesi agen baru

Versi lengkap (agen kode dan agen chat seperti Gemini) ada di `PROMPT_AWAL.md`. Ringkas untuk agen kode:

```
Proyek LiCik-Helper ada di zip terlampir. Ekstrak, baca AGENTS.md lalu MAP.md saja.
Jangan scan direktori. Kerjakan TODO teratas di HANDOFF.md.
Setelah selesai: perbarui MAP.md, HANDOFF.md, CHANGELOG.md, jalankan
bash scripts/check-map.sh lalu bash scripts/make-zip.sh, dan kirim zip terbaru.
```

Agen chat tanpa akses file: unggah `dist/KONTEKS.md` (dibuat `scripts/make-context.sh`), terapkan balasannya dengan `scripts/apply-blocks.py`.

## Aturan wajib

1. Setiap kali membuat atau mengubah file apa pun, **buat ulang zip lengkap** (`scripts/make-zip.sh`
   atau `zip -r` setara) dan kirim ke pemilik. Jangan hanya menampilkan potongan kode.
2. Perbarui bagian "Status" dan "Riwayat" di bawah pada setiap perubahan, supaya agen berikutnya
   tahu posisi terakhir tanpa membaca semua kode.
3. Build hanya lewat terminal (`gradle`/`./gradlew`) dan GitHub Actions. Jangan mengandalkan Android Studio.
4. Jangan menulis klaim "sudah lolos build" kecuali benar-benar sudah dijalankan; tulis apa yang diuji dan di mana.
5. Pemilik berbahasa Indonesia: jawab dan tulis catatan dalam bahasa Indonesia.

## Status

- **Versi 1.0.0** (rilis pertama, commit 9975237): USB OTG, root backend (libsu 5.2.2), dekompresi `.gz`/`.zip`/`.xz`/`.zst`, verifikasi SHA-256, pagar keselamatan, UI satu layar, foreground service, konfirmasi long-press, deteksi partisi MBR/GPT, format detection (FAT32/NTFS/exFAT/ext4), ISO hybrid detection, WIM detection.
- **9 bug fixes UI** (commit ad09d3f, 8f59112, d897d3d):
  - LongPressButton crash: Box+combinedClickable (bukan Button), import clip & background
  - Format target & removable tidak tampil: tambah targetFormat/targetRemovable ke UiState, detect saat select
  - Error message hilang: tampilkan s.message di card 3
  - Partisi fallback: "Mendeteksi..." / "Tidak ada partisi"
  - Share log crash: FLAG_ACTIVITY_NEW_TASK di Intent.createChooser
  - POST_NOTIFICATIONS freeze: request permission di onCreate untuk Android 13+
  - minSdk turun ke 24 (Android 7.0+)
- **Priority 1 features** (uncommitted): WakeLock (PARTIAL_WAKE_LOCK 1h), rolling speed (5-sample avg), ETA di notif.
- **UsbBlockDevice fix** (uncommitted): remove LibUSB fallback, pass communication ke constructor.
- Build lokal: perlu Gradle wrapper 8.10.2, JDK 17, Android SDK 35. Build via GitHub Actions (`build-ci.yml`).
- Belum diuji di perangkat nyata (USB OTG, card reader, root).

## TODO berikutnya (urut)

1. ✅ Pastikan build hijau di Actions; perbaiki error. (c78772f, 2a88dd5)
2. ✅ Foreground service tipe `connectedDevice` agar penulisan tidak terhenti saat layar mati. (c47d736)
3. ✅ Konfirmasi tekan-tahan, deteksi jenis image dan skema partisi. (44f8beb, b7a1d2e)
4. ✅ Dekompresi `.xz` dan `.zst` (pustaka JVM murni: xz 1.9, zstd-jni 1.5.6-3). (1b4158f)
5. ✅ Riwayat dan log yang bisa dibagikan. (886d511)
6. ✅ Penanganan error (kabel tercabut, baterai lemah). (8336f21)
7. ✅ v1.5: Backend root (libsu 5.2.3), UI selector, write via RootBlockDevice. (6f64cf5, 6b88667, 0764953)
8. ⏳ Tampilan isi partisi target — kompleks, butuh akses perangkat hidup.
9. ✅ FAT32 format detection dan handling. (fdbc1be)
10. Versi 2.0: ISO Windows support, NTFS format.

## Riwayat

- 2026-12-17 19:11: FormatDetector expansion - tambah exFAT, ext4 detection, improve warnings. Commit `d555a44`.
- 2026-12-17 19:06: WIM detection untuk Windows installer - deteksi >4GB, tampilkan split warning. Commit `e6896c3`.
- 2026-12-17 18:59: fix IsoExtractor charset API - gunakan String(bytes, charset). Commit `bd0c970`.
- 2026-12-17 18:51: ISO detection (hybrid ISO + Windows installer support, v2.0 start). Commit `2ecbf69`.
- 2026-12-17: fix MainActivity Card API - gunakan Material3 CardDefaults.cardColors. Commit `39d1f33`.
- 2026-12-17: fix MainViewModel unresolved references: tambah import UsbBlockDevice, ganti `app` → `getApplication()`. Commit `b311a07`.
- 2026-12-17: FAT32 format detection ditambahkan - tampilkan peringatan jika image >4GB pada target FAT32. Commit `fdbc1be`.
- 2026-12-17: fix 4 compilation error (RootBlockDevice read signature, shell `\$NF` escape, `return@launch` di withContext, MainViewModel.select). Commit `c6bddcd`.
- 2026-12-17: fix libsu dependency version 5.2.3→5.2.2 (versi 5.2.3 tidak tersedia di GitHub releases). Commit `a64b7a3`.
- 2026-12-17: proyek diganti nama menjadi LiCik-Helper (paket `id.licikhelper`, zip `licik-helper.zip`). Belum dikompilasi.
- 2026-12-17: telaah statis kode (tanpa kompilasi); perbaiki MainViewModel: init USB pindah ke Dispatchers.IO, perangkat selalu ditutup di finally, pembatalan ditangani. Build belum dijalankan.
- 2026-12-17: tambah PROMPT_AWAL.md (agen kode + agen chat), scripts/make-context.sh, scripts/apply-blocks.py.
- 2026-12-17: CLAUDE.md dilengkapi (impor AGENTS.md + MAP.md), CHANGELOG.md ditambahkan.
- 2026-12-17: tambah AGENTS.md, CLAUDE.md, MAP.md, scripts/check-map.sh agar agen langsung ke poin utama.
- 2026-12-17: kerangka awal dibuat dari rencana (Gradle KTS, Compose, libaums, workflow Actions, unit test inti).
