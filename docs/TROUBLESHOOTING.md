# Troubleshooting LiCik-Helper

## Error: "MAX_RECOVERY_ATTEMPTS Exceeded while trying to transfer command to device"

### Penyebab
Error ini dari library `libaums` saat gagal berkomunikasi dengan USB device. Penyebab umum:

1. **Device masih mounted** - Android OS masih mengakses filesystem
2. **USB permission tidak lengkap** - App tidak punya full access
3. **Device busy/slow** - Hardware lambat respond atau sedang diakses proses lain
4. **USB cable/hub bermasalah** - Signal quality rendah atau power tidak cukup
5. **Libaums timeout terlalu ketat** - Default timeout tidak cukup untuk device lambat

### Solusi Cepat

#### 1. Cabut-colok ulang USB (Hard Reset)
```
1. Cabut USB dari Android
2. Tunggu 5-10 detik
3. Colok ulang USB
4. Izinkan permission USB saat popup muncul (centang "Use by default")
5. Buka app dan coba lagi
```

#### 2. Unmount manual via Settings (jika auto unmount gagal)
```
Settings → Storage → USB drive → ⋮ → Eject/Unmount
```
Atau via terminal emulator (butuh root):
```bash
su
umount /mnt/media_rw/*
```

#### 3. Restart app dan device selection
- Force stop app: Settings → Apps → LiCik-Helper → Force stop
- Buka app lagi, refresh device list
- Pilih device lagi (permission baru)

#### 4. Gunakan backend Root (jika sudah root)
- Backend Root bypass libaums, langsung akses `/dev/block/sdX`
- Lebih stabil untuk device bermasalah
- Settings di app: pilih "Root" di selector backend

### Solusi Teknis (Developer)

#### Increase retry attempts & timeout
Current: 3 retry, 1s delay, 2s grace setelah unmount.

Jika masih gagal, edit `UsbBlockDevice.kt`:
```kotlin
Thread.sleep(5000) // Grace 5s setelah unmount
repeat(5) { attempt -> // 5 retry
    // ...
    if (attempt < 4) Thread.sleep(2000) // 2s delay antar retry
}
```

#### Force unmount via StorageManager
Current implementation unmount via reflection. Jika gagal, tambah fallback:
```kotlin
// Fallback: broadcast ACTION_MEDIA_UNMOUNTED
val intent = Intent(Intent.ACTION_MEDIA_UNMOUNTED, Uri.parse("file://${vol.path}"))
context.sendBroadcast(intent)
```

#### Bypass libaums - raw UsbDeviceConnection
Untuk device yang libaums tidak support, gunakan raw USB endpoint:
```kotlin
val connection = usbManager.openDevice(usbDevice)
val interface0 = usbDevice.getInterface(0)
connection.claimInterface(interface0, true)

// Bulk write endpoint
val endpoint = interface0.getEndpoint(1) // OUT endpoint
connection.bulkTransfer(endpoint, data, data.size, 5000)
```

## Error: "Tidak ada partisi (device kosong atau format tidak dikenal)"

### Penyebab
Libaums hanya support FAT32, exFAT, NTFS (via partition table MBR/GPT).
Device dengan format lain (ext4, btrfs, raw image tanpa partition table) tidak dikenali.

### Solusi
- Gunakan backend Root (akses raw `/dev/block/sdX` tanpa parse partition)
- Format ulang USB ke FAT32/exFAT via PC/Android

## Error: "Driver partisi tidak ditemukan"

### Penyebab
Reflection gagal menemukan `BlockDeviceDriver` di Partition object (API internal libaums berubah).

### Solusi
- Downgrade/upgrade libaums (current: 0.9.4)
- Gunakan backend Root

## Error: "Baterai lemah, penulisan dibatalkan"

Device <15% battery. Colok charger atau disable check di `WriteService.kt`:
```kotlin
// Comment out battery check
// if (ErrorDetector.isBatteryLow(this)) { ... }
```

## Error: "USB device terputus saat penulisan"

ErrorDetector mendeteksi USB disconnect. Penyebab:
- Cable loose
- Power tidak cukup (gunakan powered USB hub/OTG dengan power inject)
- Android mati/sleep (foreground service seharusnya prevent ini)

## Referensi

### Libaums Issues
- https://github.com/magnusja/libaums/issues/243 - MAX_RECOVERY_ATTEMPTS
- https://github.com/magnusja/libaums/issues/198 - Unmount before write
- https://github.com/magnusja/libaums/issues/157 - Init failures

### Android USB Host API
- https://developer.android.com/guide/topics/connectivity/usb/host
- https://source.android.com/devices/storage - Storage architecture
- https://developer.android.com/reference/android/os/storage/StorageManager

### EtcherDroid approach
- https://github.com/EtcherDroid/EtcherDroid - Similar USB writer app
- Menggunakan unmount via StorageManager sebelum write
- Retry logic untuk USB init

### Alternative libraries
- https://github.com/felHR85/UsbSerial - USB serial (bukan mass storage)
- Raw UsbDeviceConnection - no dependency, full control

## Tips Umum

### Device yang Work Well
- USB 2.0 flash drive (lebih lambat tapi lebih stabil)
- SanDisk, Kingston brand (chipset umum, well-supported)
- FAT32/exFAT format (paling compatible)

### Device Bermasalah
- USB 3.0/3.1 device di USB 2.0 OTG (negotiation issue)
- Multi-partition device (card reader dengan banyak slot)
- Device dengan hardware encryption
- Fake capacity USB (bad controller, sering disconnect)

### Hardware
- Gunakan OTG adapter original (quality cable matters)
- Powered USB hub jika device butuh >500mA
- Hindari charge sambil write (noise di USB power line)
