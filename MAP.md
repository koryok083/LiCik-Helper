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
| `core/LogWriter.kt` | Log penulisan ke file, clear otomatis | `info(msg)`, `warn(msg)`, `error(msg, ex)`, `getLogFile()`, `getAllLogs()`, `clearOldLogs()` |
| `core/PartitionDetector.kt` | Parse MBR/GPT dari image | `detect(stream)`, `PartitionInfo(type, partitions)` |
| `core/FormatDetector.kt` | Deteksi filesystem target (FAT32/NTFS/exFAT/ext4) | `detect(device)`, `FormatInfo(type, maxFileSize)` |
| `core/IsoExtractor.kt` | Deteksi hybrid ISO (Windows installer) | `detect(stream)`, `IsoInfo(isHybrid, isMbr, label, bootable)` |
| `core/WimHandler.kt` | Deteksi Windows Imaging Format (.wim) | `detect(stream)`, `WimInfo(isWim, sizeBytes, needsSplit)` |
| `core/ImageSource.kt` | Sumber image + dekompresi `.gz`/`.zip` | `ImageSource(name, rawSize, openRaw)`, `.open()`, `.sizeBytes` (null jika terkompresi), `UnsupportedFormatException` |
| `core/ImageWriter.kt` | Tulis → padding blok → verifikasi SHA-256 | `ImageWriter(chunkSize=4MiB).write(source, target, confirmedId, confirmedSize, verify): Flow<Progress>`; `Progress(phase,doneBytes,totalBytes,bytesPerSecond,sha256)`; `Phase{WRITING,VERIFYING,DONE}` |
| `usb/UsbBlockDevice.kt` | Backend non-root via libaums | `open(msd, context)` direct BlockDeviceDriver; no LibUSB fallback |
| `root/RootBlockDevice.kt` | Backend root via libsu (v1.5) | `listDevices()`, `isRootAvailable()`, read/write via Shell |
| `service/ErrorDetector.kt` | Deteksi USB disconnect, battery low | `isBatteryLow(ctx)`, `registerErrorDetector(ctx, onError)` |
| `service/WriteService.kt` | Foreground service `connectedDevice` | `ACTION_START_WRITE`, `ACTION_CANCEL_WRITE`, broadcast progress/done/error |
| `ui/MainViewModel.kt` | State, izin USB, deteksi, mulai/batal | `UiState`, `pickImage(uri)`, `refresh()`, `select(i)`, `askConfirm()`, `startWrite()`, `cancelWrite()` |
| `ui/MainActivity.kt` | UI Compose satu layar (3 kartu + dialog konfirmasi) | `MainActivity`, `Screen(vm)` |
| `app/src/test/kotlin/id/licikhelper/core/ImageWriterTest.kt` | 5 unit test tanpa hardware | tulis+verifikasi, gzip, image>target, non-removable, target berubah |
| `app/src/main/AndroidManifest.xml` | Manifest | fitur `usb.host`, activity `.ui.MainActivity` |
| `app/src/main/res/values{,-en}/strings.xml` | String (baru `app_name`) | — |
| `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties` | Build root | AGP 8.7.3, Kotlin 2.0.21 |
| `app/build.gradle.kts` | Modul app | compileSdk 35, minSdk 26, Compose BOM 2024.10.01, libaums 0.10.0, xz 1.9, zstd-jni 1.5.6-3, signing via env |
| `.github/workflows/build-ci.yml` | CI: test + APK debug; tag `v*` → rilis | Gradle 8.10.2, JDK 17, temurin |
| `scripts/make-zip.sh` | Buat `dist/licik-helper.zip` | — |
| `scripts/setup-android-sdk.sh` | Setup Android SDK lokal untuk build (JDK + cmdline-tools) | JAVA_HOME, ANDROID_HOME, sdkmanager |
| `scripts/make-context.sh` | Gabung AGENTS+MAP+HANDOFF → `dist/KONTEKS.md` untuk agen chat | dipanggil `make-zip.sh` |
| `scripts/apply-blocks.py` | Terapkan balasan agen chat (blok `=== FILE: ... ===`) ke proyek | `--dry-run` |
| `PROMPT_AWAL.md` | Kalimat pembuka siap salin: agen kode dan agen chat (Gemini) | — |
| `scripts/check-map.sh` | Cek semua file tercatat di MAP.md | — |
| `AGENTS.md`, `CLAUDE.md`, `MAP.md`, `HANDOFF.md`, `README.md` | Dokumen agen/manusia (`CLAUDE.md` memuat AGENTS+MAP otomatis) | — |
| `CHANGELOG.md` | Catatan perubahan per versi; perbarui tiap perubahan | bagian `Belum dirilis` |
| `docs/RENCANA.md` | Rencana produk lengkap (jarang dibaca) | — |
| `docs/TROUBLESHOOTING.md` | Panduan troubleshooting USB errors, libaums issues, workaround | — |
| `docs/COMPARISON.md` | Perbandingan EtcherDroid vs burn2disk vs LiCik-Helper, rekomendasi fitur prioritas | — |
| `docs/COMPARISON_FINAL.md` | Perbandingan lengkap 5 app (+ rufid + Ventoid), unique features, priority recommendations | — |

## Konvensi

- Paket `id.licikhelper`; sumber di `src/main/kotlin`, test di `src/test/kotlin`.
- Pesan error ke pengguna dalam bahasa Indonesia.
- Penulisan selalu: `SafetyGuard.check` → `recheck` → tulis → baca ulang + hash.
