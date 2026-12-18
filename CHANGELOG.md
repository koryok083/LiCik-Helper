# CHANGELOG

Format: [Keep a Changelog](https://keepachangelog.com/id-ID/1.1.0/), versi mengikuti `versionName` di `app/build.gradle.kts`.
Perbarui file ini pada **setiap** perubahan (bagian `Belum dirilis`), lalu pindahkan ke versi baru saat rilis.

## Belum dirilis

### Ditambahkan
- **Priority 1 features** (COMPARISON_FINAL.md):
  - WakeLock: PARTIAL_WAKE_LOCK 1 jam untuk mencegah CPU throttle saat tulis
  - Rolling speed: rata-rata 5 sampel terakhir untuk kecepatan stabil
  - ETA: estimasi waktu tersisa di notifikasi berdasarkan rolling speed
- `docs/TROUBLESHOOTING.md`: panduan lengkap troubleshooting USB errors, referensi libaums issues
- `docs/COMPARISON.md`: perbandingan EtcherDroid vs burn2disk, rekomendasi fitur prioritas
- `docs/COMPARISON_FINAL.md`: analisis lengkap 5 app (+ rufid + Ventoid), unique features matrix

### Diubah
- **UsbBlockDevice**: remove LibUSB fallback (tidak ada di libaums 0.9.4):
  - Direct BlockDeviceDriver via `BlockDeviceDriverFactory.createBlockDevice()`
  - Pass communication ke constructor (fix duplicate field)
  - Simplified endpoint detection (BULK type=2, direction=0 untuk OUT)
- **WriteService**: 
  - WakeLock acquire/release untuk mencegah sleep saat write
  - Rolling speed calculation (5-sample moving average)
  - ETA display di notification
- Downgrade libaums 0.10.0 → 0.9.4 (API stable)
- UI: ganti long-press button jadi button biasa "Tulis" dengan dialog konfirmasi
- UI: tambah expandable log section (▶ Tampilkan log / ▼ Sembunyikan log)
- UI: log ditampilkan inline dengan scroll, max height 300dp, monospace font

### Diperbaiki
- **USB non-root**: komunikasi langsung via BlockDeviceDriver (tanpa unmount, seperti EtcherDroid)
- **Root backend**: unmount otomatis semua partisi device sebelum write
- UsbBlockDevice: detail logging untuk diagnosa init/driver failure
- Build error: unresolved LibusbCommunicationCreator (removed from libaums 0.9.4)

### Diperbaiki (sesi sebelumnya)
- Tekan-tahan button tidak jalan: LongPressButton ganti dari Button ke Box+combinedClickable (primary onClick empty)
- Format target (FAT32/NTFS/exFAT/ext4) tidak tampil: tambah `targetFormat` & `targetRemovable` ke UiState (MainViewModel.kt), tampilkan di card 2 (MainActivity.kt)
- Removable check tidak tampil: tampilkan "✓ Removable" atau "✗ Internal storage (tidak aman)"
- Error message tidak muncul: tambah tampilan `s.message` di card 3
- Button bagikan log tidak ada: tambah button "Bagikan log" di card 3
- Partisi tidak muncul: tambah fallback "Mendeteksi partisi..." & "Tidak ada partisi terdeteksi" (MainActivity.kt line ~131)
- Select target: deteksi format & removable saat user pilih device (MainViewModel.kt line ~162)
- Crash saat bagikan log: tambah FLAG_ACTIVITY_NEW_TASK ke Intent.createChooser
- Freeze saat flashing: request POST_NOTIFICATIONS permission untuk Android 13+ (API 33+)
- minSdk turun ke 24 (Android 7.0+) dari 26

## [1.0.0] - 2026-12-17

Rilis pertama: USB OTG, root backend, dekompresi, verifikasi SHA-256, Windows ISO/WIM support.

### Diubah
- Nama proyek menjadi **LiCik-Helper**; paket/applicationId menjadi `id.licikhelper`; zip menjadi `dist/licik-helper.zip`.

### Ditambahkan
- FormatDetector: tambah exFAT dan ext4 detection, improve warning messages (d555a44)
- WimHandler: deteksi Windows Imaging Format (install.wim), ukuran, warning jika >4GB split diperlukan (e6896c3)
- IsoExtractor: deteksi hybrid ISO (MBR + ISO9660), label volume, bootable flag - support Windows installer (2ecbf69)
- FormatDetector: deteksi FAT32 target, warning jika image >4GB (fdbc1be)

### Diperbaiki
- IsoExtractor: charset API - gunakan String(bytes, charset) bukan decodeToString (bd0c970)
- MainActivity: Card API - gunakan Material3 CardDefaults.cardColors (39d1f33)
- MainViewModel: unresolved references - tambah import UsbBlockDevice, ganti `app` → `getApplication()` (b311a07)
- Kompilasi: RootBlockDevice.read return Unit (bukan Int), shell escape `\$NF`, `return@launch` di withContext diganti null check, MainViewModel.select() ditambahkan (c6bddcd)
- Libsu dependency: gunakan versi 5.2.2 (versi 5.2.3 tidak ada di GitHub releases) (a64b7a3)
- JitPack repository ditambahkan ke `settings.gradle.kts` untuk resolve libsu (80d7289)
- `MainViewModel`: inisialisasi USB tidak lagi di thread utama; perangkat selalu ditutup (juga saat gagal/dibatalkan); pesan "Dibatalkan".
- ImageWriterTest: replace `File.setLength` → `RandomAccessFile.setLength`; unit test kompilasi hijau (2a88dd5)

### Ditambahkan
- Foreground service `WriteService` tipe `connectedDevice`: penulisan tetap berjalan saat layar mati (c47d736)
- Long-press confirmation pada tombol "Tulis" (44f8beb)
- Partition detection (MBR/GPT): parse dan tampilkan skema + daftar partisi dari image (b7a1d2e)
- XZ dan Zstandard decompression: `.xz` dan `.zst` formats sekarang didukung (1b4158f)
- Logging dan log sharing: write events dicatat, bisa dibagikan via intent (886d511)
- Error detection: USB disconnect + battery low warning, otomatis cancel write (8336f21)
- v1.5 Root backend: libsu 5.2.3 integration, UI backend selector (USB OTG / Root), RootBlockDevice via Shell (6f64cf5, 6b88667, 0764953)

## [0.1.0] - 2026-12-17

Kerangka awal. Belum pernah dikompilasi atau diuji di perangkat nyata.

### Ditambahkan
- Mesin penulis (`core/`): `BlockDevice`, `FileBlockDevice`, `SafetyGuard`, `ImageSource`, `ImageWriter`.
- Tulis image mentah dengan padding blok, lalu verifikasi baca-ulang SHA-256.
- Dekompresi langsung `.gz` dan `.zip`; `.xz`/`.zst` ditolak dengan pesan jelas.
- Pagar keselamatan: tolak target non-removable, image lebih besar dari target, dan target yang berubah sejak dikonfirmasi.
- Backend non-root USB OTG lewat libaums (`usb/UsbBlockDevice`).
- UI Compose satu layar (Image, Target, Tulis), dialog konfirmasi, progres dan kecepatan.
- 5 unit test tanpa hardware.
- Build Gradle Kotlin DSL; workflow GitHub Actions (test + APK debug, rilis pada tag `v*`).
- `HANDOFF.md`, `README.md`, `docs/RENCANA.md`, `scripts/make-zip.sh`.
