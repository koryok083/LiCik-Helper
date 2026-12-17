# KONTEKS PROYEK LICIK-HELPER (gabungan AGENTS.md + MAP.md + HANDOFF.md)

Dibuat otomatis oleh scripts/make-context.sh. Jangan diedit; edit file aslinya.

---

<!-- FILE: AGENTS.md -->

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

---

<!-- FILE: MAP.md -->

# MAP.md — peta file (sumber kebenaran struktur; jangan scan direktori)

Alur data: `MainActivity` → `MainViewModel` → `ImageWriter` → `BlockDevice` (impl: `UsbBlockDevice`, `FileBlockDevice`).
`core/` tidak boleh mengimpor Android. Backend baru (root/Shizuku) = implementasi baru `BlockDevice`.

## Tugas → file (buka hanya ini)

| Tugas | Buka |
| --- | --- |
| Ubah logika tulis/verifikasi/progres | `core/ImageWriter.kt` (+ `ImageWriterTest.kt`) |
| Tambah format kompresi (.xz/.zst) | `core/ImageSource.kt`, `app/build.gradle.kts` |
| Aturan keselamatan target | `core/SafetyGuard.kt` |
| Backend baru (root/Shizuku) | salin pola `usb/UsbBlockDevice.kt`; implement `core/BlockDevice.kt` |
| Perubahan UI / konfirmasi tekan-tahan | `ui/MainActivity.kt` |
| Alur izin USB, deteksi, state, mulai/batal tulis | `ui/MainViewModel.kt` |
| Foreground service | file baru `service/WriteService.kt`, `AndroidManifest.xml`, `MainViewModel.kt` |
| Izin/komponen manifest | `app/src/main/AndroidManifest.xml` |
| Versi dependensi/SDK/signing | `build.gradle.kts`, `app/build.gradle.kts` |
| CI/rilis | `.github/workflows/build.yml` |

## File (path relatif ke `app/src/main/kotlin/id/licikhelper/` kecuali disebut)

| File | Peran | API penting |
| --- | --- | --- |
| `core/BlockDevice.kt` | Antarmuka perangkat blok | `id, displayName, sizeBytes, blockSize, isRemovable, read(offset,buf,len), write(...), flush(), close()`; offset/len kelipatan `blockSize` |
| `core/FileBlockDevice.kt` | Perangkat tiruan berbasis file (test/backup) | `FileBlockDevice(file, sizeBytes, blockSize=512, isRemovable=true)` |
| `core/SafetyGuard.kt` | Pagar keselamatan | `check(target, imageSize?)`, `recheck(target, confirmedId, confirmedSize)`, `SafetyException` |
| `core/ImageSource.kt` | Sumber image + dekompresi `.gz`/`.zip` | `ImageSource(name, rawSize, openRaw)`, `.open()`, `.sizeBytes` (null jika terkompresi), `UnsupportedFormatException` |
| `core/ImageWriter.kt` | Tulis → padding blok → verifikasi SHA-256 | `ImageWriter(chunkSize=4MiB).write(source, target, confirmedId, confirmedSize, verify): Flow<Progress>`; `Progress(phase,doneBytes,totalBytes,bytesPerSecond,sha256)`; `Phase{WRITING,VERIFYING,DONE}` |
| `usb/UsbBlockDevice.kt` | Backend non-root via libaums | `UsbBlockDevice(msd, driver, usbDevice)` |
| `ui/MainViewModel.kt` | State, izin USB, deteksi, mulai/batal | `UiState`, `pickImage(uri)`, `refresh()`, `select(i)`, `askConfirm()`, `startWrite()`, `cancelWrite()` |
| `ui/MainActivity.kt` | UI Compose satu layar (3 kartu + dialog konfirmasi) | `MainActivity`, `Screen(vm)` |
| `app/src/test/kotlin/id/licikhelper/core/ImageWriterTest.kt` | 5 unit test tanpa hardware | tulis+verifikasi, gzip, image>target, non-removable, target berubah |
| `app/src/main/AndroidManifest.xml` | Manifest | fitur `usb.host`, activity `.ui.MainActivity` |
| `app/src/main/res/values{,-en}/strings.xml` | String (baru `app_name`) | — |
| `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties` | Build root | AGP 8.7.3, Kotlin 2.0.21 |
| `app/build.gradle.kts` | Modul app | compileSdk 35, minSdk 26, Compose BOM 2024.10.01, libaums 0.10.0, signing via env |
| `.github/workflows/build-ci.yml` | CI: test + APK debug; tag `v*` → rilis | Gradle 8.10.2, JDK 17, temurin |
| `scripts/make-zip.sh` | Buat `dist/licik-helper.zip` | — |
| `scripts/make-context.sh` | Gabung AGENTS+MAP+HANDOFF → `dist/KONTEKS.md` untuk agen chat | dipanggil `make-zip.sh` |
| `scripts/apply-blocks.py` | Terapkan balasan agen chat (blok `=== FILE: ... ===`) ke proyek | `--dry-run` |
| `PROMPT_AWAL.md` | Kalimat pembuka siap salin: agen kode dan agen chat (Gemini) | — |
| `scripts/check-map.sh` | Cek semua file tercatat di MAP.md | — |
| `AGENTS.md`, `CLAUDE.md`, `MAP.md`, `HANDOFF.md`, `README.md` | Dokumen agen/manusia (`CLAUDE.md` memuat AGENTS+MAP otomatis) | — |
| `CHANGELOG.md` | Catatan perubahan per versi; perbarui tiap perubahan | bagian `Belum dirilis` |
| `docs/RENCANA.md` | Rencana produk lengkap (jarang dibaca) | — |

## Konvensi

- Paket `id.licikhelper`; sumber di `src/main/kotlin`, test di `src/test/kotlin`.
- Pesan error ke pengguna dalam bahasa Indonesia.
- Penulisan selalu: `SafetyGuard.check` → `recheck` → tulis → baca ulang + hash.

---

<!-- FILE: HANDOFF.md -->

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

- Versi 0.1.0 (kerangka): tulis image mentah lewat USB OTG, dekompresi `.gz`/`.zip`, verifikasi SHA-256,
  pagar keselamatan, UI satu layar. Rencana: `docs/RENCANA.md`.
- **Build hijau (Actions).** Build pertama (test + APK debug) berhasil, patch `ImageWriterTest.setLength` → `RandomAccessFile`. Error kompilasi selesai.
- Belum diuji di perangkat nyata (USB OTG, card reader).

## TODO berikutnya (urut)

1. Pastikan build hijau di Actions; perbaiki error.
2. Foreground service tipe `connectedDevice` agar penulisan tidak terhenti saat layar mati.
3. Konfirmasi tekan-tahan, deteksi jenis image dan skema partisi, tampilan isi partisi target.
4. Dekompresi `.xz` dan `.zst` (pustaka JVM murni atau NDK).
5. Riwayat dan log yang bisa dibagikan; penanganan kabel tercabut dan baterai lemah.
6. Versi 1.5: backend root (libsu), format FAT32/exFAT, backup ke image. Versi 2.0: ISO Windows.

## Riwayat

- 2026-12-17: proyek diganti nama menjadi LiCik-Helper (paket `id.licikhelper`, zip `licik-helper.zip`). Belum dikompilasi.
- 2026-12-17: telaah statis kode (tanpa kompilasi); perbaiki MainViewModel: init USB pindah ke Dispatchers.IO, perangkat selalu ditutup di finally, pembatalan ditangani. Build belum dijalankan.
- 2026-12-17: tambah PROMPT_AWAL.md (agen kode + agen chat), scripts/make-context.sh, scripts/apply-blocks.py.
- 2026-12-17: CLAUDE.md dilengkapi (impor AGENTS.md + MAP.md), CHANGELOG.md ditambahkan.
- 2026-12-17: tambah AGENTS.md, CLAUDE.md, MAP.md, scripts/check-map.sh agar agen langsung ke poin utama.
- 2026-12-17: kerangka awal dibuat dari rencana (Gradle KTS, Compose, libaums, workflow Actions, unit test inti).
