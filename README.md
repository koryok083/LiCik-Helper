# LiCik-Helper

Aplikasi Android untuk menulis image (IMG/ISO hybrid, juga .gz/.zip) ke flashdisk atau
kartu SD di card reader USB OTG, tanpa root. Rencana lengkap ada di `docs/RENCANA.md`.

## Build lewat terminal

Prasyarat: JDK 17, Android SDK (`ANDROID_HOME` terisi, platform 35), Gradle 8.10+.

```bash
gradle wrapper --gradle-version 8.10.2   # sekali saja, menghasilkan ./gradlew
./gradlew test                           # unit test (tanpa hardware)
./gradlew assembleDebug                  # APK: app/build/outputs/apk/debug/
```

## Build lewat GitHub Actions

Push ke `main` atau jalankan manual (`workflow_dispatch`): menjalankan test dan mengunggah
APK debug sebagai artifact. Tag `v*` menjalankan job rilis. Tanda tangan rilis memakai secret
`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` (opsional).

## Struktur

- `core/` mesin penulis (tanpa dependensi Android): `BlockDevice`, `ImageWriter`, `SafetyGuard`, `ImageSource`
- `usb/` backend non-root (libaums)
- `ui/` Compose: satu layar, tiga kartu
- Backend baru (root, Shizuku) = implementasi baru `BlockDevice`
