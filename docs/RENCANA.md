# Rencana aplikasi Android pembuat SD card bootable

Dec 17, 2026 · @Wikilow

## Ringkasan

Aplikasi ini membuat kartu SD dan flashdisk bootable langsung dari ponsel Android, dengan alur tiga langkah: pilih image, pilih target, tulis. Mode non-root menjadi fondasi, sedangkan root membuka akses ke slot SD internal.

[EtchDroid](https://github.com/EtchDroid/EtchDroid) sudah menulis image tanpa root, tetapi tidak mendukung slot SD internal maupun ISO Windows resmi. Pembeda aplikasi ini: dukungan slot internal (root), ISO Windows resmi, format/partisi, dan antarmuka yang lebih informatif.

## Batasan root dan non-root

Tanpa root, penulisan image hanya bisa ke media yang tersambung lewat USB OTG. Kartu SD perlu dipasang di card reader USB.

| Kemampuan | Non-root (USB OTG) | Shizuku (izin ADB) | Root |
| --- | --- | --- | --- |
| Tulis image ke flashdisk atau SD di reader | Ya | Ya, lewat jalur USB | Ya |
| Tulis image ke slot SD internal | Tidak | Tidak | Ya, jika kernel mengizinkan |
| Format atau partisi slot SD internal | Hanya lewat menu Pengaturan Android | Mungkin, lewat perintah `sm` | Ya |
| Persiapan pengguna | Kabel OTG | Aktifkan Shizuku setiap habis reboot | Perangkat sudah di-root |

Dukungan [perintah `sm` lewat ADB](https://gist.github.com/mvidaldp/84926c3e6e0d980a9833d8dbee93f0c8) berbeda antarvendor, jadi mode Shizuku perlu diuji dulu di perangkat nyata.

## Fitur per versi

Versi pertama cukup menulis image mentah dengan andal. Windows menyusul karena paling rumit.

| Versi | Fitur | Mode |
| --- | --- | --- |
| 1.0 | Tulis IMG dan ISO hybrid Linux, verifikasi hasil, deteksi target, riwayat log | Non-root |
| 1.0 | Dekompresi langsung `.zip`, `.gz`, `.xz`, `.zst` saat menulis | Non-root |
| 1.5 | Slot SD internal, format FAT32/exFAT, backup kartu ke file image | Root |
| 2.0 | ISO Windows resmi: GPT/MBR, pemecahan `install.wim` di atas 4 GB | Non-root dan root |
| 2.0 | Uji kapasitas palsu, unduh image resmi dengan cek SHA-256 | Semua |
| Nanti | Mode Shizuku, multiboot | Sesuai hasil uji |

## Arsitektur dan teknologi

Logika penulisan dipisahkan dari cara mengakses perangkat, sehingga mode baru cukup menambah satu backend.

*Diagram: Satu mesin penulis, tiga jalur akses (arsitektur · antarmuka, mesin, 3 backend)*

- Kotlin, Coroutines, Flow, dan Hilt.
- [libaums](https://github.com/magnusja/libaums) (Apache-2.0) untuk akses USB mass storage. Dukungan filesystem bawaannya hanya FAT32.
- libsu untuk root, Shizuku API untuk mode ADB.
- C/C++ (NDK) untuk format exFAT/NTFS dan `wimlib`.
- Foreground service tipe `connectedDevice` agar proses tidak terhenti.
- Lisensi: rencanakan GPL-3.0 jika memakai kode EtchDroid atau pustaka GPL. Modul libusb berlisensi LGPL.

## Desain dan alur pengguna

Satu layar utama berisi tiga kartu berurutan, dan tombol Tulis aktif setelah semuanya terisi.

1. **Image:** pilih file, lalu aplikasi menampilkan jenis, ukuran, dan skema partisi yang terdeteksi.
2. **Target:** tampilkan nama, kapasitas, jalur (USB atau internal), dan isi partisi saat ini.
3. **Opsi:** disarankan otomatis, dengan mode lanjutan untuk GPT/MBR dan filesystem.
4. **Konfirmasi:** sebutkan nama target dan data yang akan hilang, lalu tekan tahan untuk memulai.
5. **Progres:** tampilkan kecepatan, sisa waktu, tahap tulis dan verifikasi, serta notifikasi.
6. **Hasil:** berhasil atau gagal, dengan penjelasan dan log yang bisa dibagikan.

Gaya visual: Material You, tema gelap, label mode (Non-root atau Root) selalu terlihat, dan bahasa Indonesia serta Inggris.

## Keamanan data dan pengujian

Risiko terbesar adalah menimpa perangkat yang salah, terutama pada mode root.

- Hanya tampilkan media removable. Penyimpanan internal ponsel diblokir di level kode.
- Cek ulang identitas dan kapasitas target tepat sebelum menulis.
- Unmount dulu, lalu baca ulang dan cocokkan hash setelah menulis.
- Tolak image yang lebih besar dari kapasitas target.
- Tangani kabel tercabut, baterai lemah, dan aplikasi ditutup sistem.

Pengujian dimulai dengan file image sebagai perangkat tiruan, sehingga unit test tidak butuh hardware. Setelah itu uji di beberapa merek ponsel, reader USB, dan kartu SD, lalu boot hasilnya di PC (UEFI dan BIOS) serta Raspberry Pi.

## Roadmap, distribusi, dan risiko

Perkiraan menuju versi 1.0 sekitar 10 minggu untuk satu developer penuh waktu, dan sekitar 26 minggu sampai versi 2.0.

| Minggu | Tahap | Selesai jika |
| --- | --- | --- |
| 1–2 | Prototipe tulis mentah lewat USB | ISO Linux bisa boot di PC |
| 3–6 | Mesin penulis, verifikasi, dekompresi | Hash cocok di 3 ponsel berbeda |
| 7–10 | UI, penanganan error, beta lalu rilis 1.0 | Penguji beta berhasil tanpa bantuan |
| 11–16 | Versi 1.5: root, format, backup | Slot internal lolos uji di perangkat root |
| 17–26 | Versi 2.0: ISO Windows | Installer Windows 11 bisa boot |

**Distribusi:** Google Play, F-Droid, dan GitHub. Sejak 30 September 2026, [verifikasi developer Android](https://developer.android.com/developer-verification/guides) berlaku bertahap di Indonesia. Daftarkan identitas dan nama paket sebelum beta publik.

| Risiko | Penanganan |
| --- | --- |
| Ponsel atau reader tidak stabil saat menulis | Backend libusb sebagai cadangan, daftar perangkat teruji |
| Daya OTG tidak cukup | Pesan yang jelas, sarankan hub berdaya |
| Kernel atau SELinux memblokir mode root | Deteksi kemampuan saat awal, sembunyikan fitur yang gagal |
| Pengguna kehilangan data | Konfirmasi berlapis dan peringatan isi target |
