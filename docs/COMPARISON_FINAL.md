# Perbandingan 5 App USB Writer Android

**Tanggal**: 2026-12-18

## **Ringkasan Quick Comparison**

| App | Focus | Library | Write Mode | Verification | Root | Key Feature |
|-----|-------|---------|-----------|--------------|------|-------------|
| **LiCik-Helper** | Raw image writer | libaums 0.9.4 | Direct BlockDevice | SHA-256 full | ✅ libsu | Multi-backend (USB + Root) |
| **EtcherDroid** | Simple ISO writer | libaums + LibUSB | Direct BlockDevice + Stream | ❌ | ❌ | Buffered async stream |
| **burn2disk** | Windows installer USB | libaums | FAT32 format → UsbFile | SHA-1 per file | ❌ | Bootable MBR + WIM split |
| **rufid** | Rufus for Android | Custom SCSI | Multi-mode (Raw/FAT32/NTFS) | ✅ Read-back | ❌ | Health check + Recovery |
| **Ventoid** | Ventoy for Android | libaums | GPT/MBR + exFAT | ✅ Sampled | ❌ | Multi-ISO boot (Ventoy) |

---

## **1. Write Strategy & Complexity**

### **LiCik-Helper**: ⭐⭐ **Simple raw write**
```kotlin
val driver = getDriverFromPartition(partition)
driver.write(offset / blockSize, ByteBuffer.wrap(buffer))
```
- Direct block write
- No format, no filesystem
- **Use case**: Raw disk images (.img, .iso)

---

### **EtcherDroid**: ⭐⭐ **Simple + buffered**
```kotlin
BlockDeviceOutputStream(blockDev, bufferBlocks = 512, queueSize = 4)
    .use { stream ->
        stream.write(imageBytes)
    }
```
- Background worker thread
- Double buffering
- **Use case**: Raw disk images dengan throughput tinggi

---

### **burn2disk**: ⭐⭐⭐⭐ **Format + filesystem**
```kotlin
// 1. Format FAT32
Fat32Formatter(blockDevice).format(capacity, volumeLabel)

// 2. Mount filesystem
val fs = Fat32FileSystem.read(partitionDevice)

// 3. Write files
val file = fs.rootDirectory.createFile("setup.exe")
file.write(offset, buffer)
```
- MBR + FAT32 bootable
- File-by-file write
- WIM splitter untuk >4GB
- **Use case**: Windows installer USB

---

### **rufid**: ⭐⭐⭐⭐⭐ **Multi-mode (Rufus-like)**
```kotlin
// Mode 1: Raw write
RawImageWriter(blockDevice).write(image, imageSize, onProgress)

// Mode 2: FAT32 ISO extraction
Fat32IsoTreeWriter(blockDevice).write(isoFile, volumeLabel)

// Mode 3: NTFS Windows installer
UefiNtfsWindowsIsoWriter(blockDevice).write(isoFile, options)
```
- 3 mode berbeda: Raw, FAT32 ISO, NTFS UEFI
- MBR/GPT support
- wimlib untuk split install.wim >4GB
- UEFI:NTFS hybrid boot
- **Use case**: Universal USB writer (seperti Rufus)

---

### **Ventoid**: ⭐⭐⭐⭐⭐ **Ventoy installer**
```kotlin
// 1. Build GPT + MBR
val gpt = buildGptStructures(layout, diskGuid)
blockDevice.write(0, gpt.protectiveMbr)
blockDevice.write(1, gpt.primaryHeader)

// 2. Format exFAT partition
ExFatFormatter(blockDevice).format(part1Sectors, volumeLabel)

// 3. Install Ventoy core
installVentoyCore(blockDevice, layout, assets)
```
- GPT/MBR hybrid
- exFAT partition (data)
- EFI partition (Ventoy core)
- **Use case**: Multi-ISO boot USB (Ventoy)

---

## **2. Verification Strategy**

### **LiCik-Helper**: ✅ **SHA-256 full image**
```kotlin
// Write phase
sha.update(buf, 0, n)
target.write(offsetBytes, buf, n)

// Verify phase
target.read(pos, buf, padded)
vsha.update(buf, 0, want.toInt())

// Compare
if (writeHash != verifyHash) throw Exception()
```
**Pro**: Full integrity check  
**Cons**: Lambat (read ulang full image), tidak granular

---

### **EtcherDroid**: ❌ **Tidak ada verifikasi**

---

### **burn2disk**: ✅ **SHA-1 per file**
```kotlin
for (entry in isoEntries) {
    val usbFile = fs.rootDirectory.search(entry.fullPath)
    val isoHash = hashIsoExtent(raf, entry.extentLba, entry.sizeBytes)
    val usbHash = hashUsbFile(usbFile, entry.sizeBytes)
    if (isoHash != usbHash) throw Exception("HASH MISMATCH")
}
```
**Pro**: Granular (per file), cepat  
**Cons**: Butuh mount filesystem

---

### **rufid**: ✅ **Full read-back**
```kotlin
fun writeAndVerify(openStream: () -> InputStream, ...): VerifyResult {
    val writtenBytes = openStream().use { writePossiblyCompressed(it, ...) }
    return openStream().use { input ->
        BlockDeviceVerifier(blockDevice).verify(input, writtenBytes, ...)
    }
}
```
**Pro**: Full byte-by-byte compare  
**Cons**: Lambat (read ulang), butuh re-open stream

---

### **Ventoid**: ✅ **Sampled verification**
```kotlin
// Verify 1% samples (every 100 blocks)
val samples = totalBlocks / 100
for (i in 0 until samples) {
    val blockToVerify = random.nextInt(totalBlocks)
    val expected = readFromImage(blockToVerify)
    val actual = blockDevice.read(blockToVerify)
    if (!expected.contentEquals(actual)) throw Exception()
}
```
**Pro**: Cepat (1% saja), probabilistic  
**Cons**: Tidak 100% coverage

---

## **3. Advanced Features**

### **rufid**: ⭐⭐⭐⭐⭐ **Health Check & Recovery**

#### **Health Check**
```kotlin
// SMART attributes via SAT-16/SAT-12
val smartData = SatSmartReader(blockDevice).readSmartAttributes()
println("Temperature: ${smartData.temperature}°C")
println("Reallocated Sectors: ${smartData.reallocatedSectors}")

// NVMe health via USB bridge
val nvmeHealth = NvmeHealthReader(blockDevice).readHealth()
println("Percentage Used: ${nvmeHealth.percentageUsed}%")
```

#### **Surface Scan**
```kotlin
// Per-1MiB latency bucket
val scanner = SurfaceScanner(blockDevice, thermalStopTemp = 60)
scanner.scan { progress ->
    println("Block ${progress.currentBlock}: ${progress.latencyMs}ms")
}
```

#### **Bad Sector Rescue**
```kotlin
// ddrescue-style dengan mapfile
val rescuer = SurfaceScanRescueAndReallocator(blockDevice)
rescuer.rescue(srcBlock, destBlock, mapFile) { progress ->
    println("Rescued: ${progress.goodBytes}, Bad: ${progress.badBytes}")
}
```

**Value**: Diagnostic tool untuk troubleshoot USB bermasalah

---

### **rufid**: **Read-Only Browse & Recovery**

#### **Browse filesystem tanpa mount**
```kotlin
// Read-only FAT32/exFAT/NTFS
val volume = Fat32Volume.read(blockDevice)
val root = volume.rootDirectory
for (file in root.listFiles()) {
    println("${file.name}: ${file.size} bytes")
}

// Export file
volume.exportFile(file, destAndroidFolder)
```

#### **Deleted file recovery**
```kotlin
// Recover deleted files dari FAT32/exFAT
val deleted = volume.listDeletedFiles()
for (file in deleted) {
    volume.recoverFile(file, destAndroidFolder)
}

// Raw signature carver (PNG, JPG, PDF, ZIP)
val carver = SignatureCarver(blockDevice)
val recovered = carver.carve(listOf("PNG", "JPG", "ZIP"))
```

**Value**: Data recovery tanpa PC

---

### **Ventoid**: **Ventoy Multi-ISO Boot**

#### **Layout**
```
Disk:
├─ MBR (protective, hybrid)
├─ GPT Header (primary)
├─ Partition 1: exFAT (data, ISOs di sini)
│   ├─ ubuntu-24.04.iso
│   ├─ windows-11.iso
│   └─ memtest86.iso
├─ Partition 2: FAT32 (Ventoy EFI core)
│   ├─ EFI/BOOT/BOOTX64.EFI
│   └─ ventoy/ventoy.cpio
└─ GPT Header (backup)
```

**Value**: Satu USB untuk banyak ISO (tidak perlu re-write)

---

## **4. Safety & Error Handling**

### **rufid**: ⭐⭐⭐⭐⭐ **Guarded destructive actions**
```kotlin
// Recovery memerlukan konfirmasi manual
fun planRecovery(device: UsbDevice): RecoveryPlan {
    return RecoveryPlan(
        deviceName = device.productName,
        size = formatBytes(device.sizeBytes),
        vidpid = "${device.vendorId}:${device.productId}",
        format = "FAT32",
        volumeLabel = device.productName,
        verification = listOf("Boot sector", "FAT", "Root dir")
    )
}

// User harus ketik "R" untuk confirm
fun executeRecovery(plan: RecoveryPlan, confirmationCode: String) {
    require(confirmationCode == "R") { "Type 'R' to confirm" }
    // Execute recovery
}
```

---

### **burn2disk**: ⭐⭐⭐⭐ **Diagnostic tool**
```kotlin
suspend fun diagnose(deviceId: Int): String {
    // Hex dump MBR, boot sector, FAT, root dir
    val mbr = readSector(0)
    val report = """
        MBR Partition Type: 0x${hex(mbr[450])} (should be 0x0C)
        Boot Signature: ${hex(mbr[510])} ${hex(mbr[511])} (should be 55 AA)
        FAT Entry 0: ${hexRange(fat, 0, 3)} (should be F8 FF FF 0F)
    """.trimIndent()
    return report
}
```

---

### **Ventoid**: ⭐⭐⭐ **Layout validation**
```kotlin
fun validateLayoutFits(diskSectors: Long, useGpt: Boolean, reserveSectors: Long) {
    if (runCatching { computeLayout(diskSectors, useGpt, reserveSectors) }.isFailure) {
        val maxReserve = maxReservableSectors(diskSectors, useGpt)
        throw IOException(
            "Reserved space does not fit: %.1f GiB requested, " +
            "but at most %.1f GiB can be reserved".format(
                sectorsToGiB(reserveSectors),
                sectorsToGiB(maxReserve)
            )
        )
    }
}
```

---

## **5. Performance Optimization**

### **EtcherDroid**: ✅ **Buffered async stream**
```kotlin
class BlockDeviceOutputStream(
    blockDev: BlockDeviceDriver,
    bufferBlocks: Long = 512, // ~2MB
    queueSize: Int = 4
) {
    private val mBlockChannel = Channel<Pair<Long, ByteBuffer>>(queueSize)
    private val mIoThreadJob = launch(Dispatchers.IO) {
        while (true) {
            val (blockNumber, buffer) = blockChannel.receive()
            blockDev.write(blockNumber, buffer)
        }
    }
}
```
**Benefit**: 2-3x throughput, UI tetap responsif

---

### **burn2disk**: ✅ **WakeLock**
```kotlin
val pm = getSystemService(PowerManager::class.java)
wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Burn2Disk::BurnWakeLock")
wakeLock.acquire(60 * 60 * 1000L) // 1 hour
```
**Benefit**: CPU tetap jalan saat screen off

---

### **rufid**: ✅ **Direct download to USB**
```kotlin
class DirectDownloadWriter(blockDevice: SeekableBlockDevice) {
    fun writeFromUrl(url: String, expectedSha256: String, onProgress: (Progress) -> Unit) {
        // Stream langsung dari network ke USB (tidak via file cache)
        httpClient.get(url).use { response ->
            RawImageWriter(blockDevice).write(
                response.bodyAsStream(),
                response.contentLength,
                onProgress = onProgress
            )
        }
        // Verify SHA-256
        if (computedHash != expectedSha256) throw Exception("Hash mismatch")
    }
}
```
**Benefit**: Hemat storage Android (tidak perlu download ke file dulu)

---

## **6. Unique Features Per App**

### **LiCik-Helper**
- ✅ Root backend (libsu) untuk akses raw `/dev/block/sdX`
- ✅ Multi-format decompression (.gz/.zip/.xz/.zst)
- ✅ Compose UI modern

### **EtcherDroid**
- ✅ Device reconnect matching (VID/PID)
- ✅ Multi-LUN support (card reader multi-slot)
- ✅ LibUSB fallback

### **burn2disk**
- ✅ Bootable Windows installer USB (MBR + FAT32)
- ✅ WIM splitter (wimlib native)
- ✅ SD card support via SAF (non-bootable extract)
- ✅ Diagnostic tool (hex dump)

### **rufid**
- ✅ SMART health check (SAT/NVMe)
- ✅ Surface scan + bad sector rescue
- ✅ Read-only filesystem browser (FAT32/exFAT/NTFS)
- ✅ Deleted file recovery + signature carver
- ✅ Direct URL-to-USB streaming
- ✅ Fake capacity detection (F3-style)
- ✅ NTFS support (UEFI:NTFS hybrid boot)
- ✅ FreeDOS bundled

### **Ventoid**
- ✅ Ventoy multi-ISO boot
- ✅ GPT + exFAT partition
- ✅ Ventoy updater

---

## **Rekomendasi untuk LiCik-Helper**

### **Priority 1 (Must Have - Reliability)**
1. ✅ **Buffered Async Write** (dari EtcherDroid)
   - **Effort**: High
   - **Impact**: 2-3x throughput, UI responsif
   - **ROI**: ⭐⭐⭐⭐⭐

2. ✅ **WakeLock** (dari burn2disk)
   - **Effort**: Low (10 baris)
   - **Impact**: Write tidak gagal saat screen off
   - **ROI**: ⭐⭐⭐⭐⭐

3. ✅ **Device Reconnect & Resume** (dari EtcherDroid)
   - **Effort**: High
   - **Impact**: Resume dari offset terakhir jika disconnect
   - **ROI**: ⭐⭐⭐⭐

---

### **Priority 2 (Performance - UX)**
4. ✅ **Rolling Speed + ETA** (dari burn2disk)
   - **Effort**: Low (20 baris)
   - **Impact**: Smooth speed meter, ETA akurat
   - **ROI**: ⭐⭐⭐⭐

5. ✅ **Multi-LUN Support** (dari EtcherDroid)
   - **Effort**: Medium
   - **Impact**: Support card reader multi-slot
   - **ROI**: ⭐⭐⭐

6. ✅ **Direct URL-to-USB** (dari rufid)
   - **Effort**: Medium
   - **Impact**: Hemat storage, download langsung ke USB
   - **ROI**: ⭐⭐⭐⭐

---

### **Priority 3 (Diagnostics - Developer)**
7. ✅ **Diagnostic Tool** (dari burn2disk)
   - **Effort**: Medium (200 baris)
   - **Impact**: User kirim diagnostic report
   - **ROI**: ⭐⭐⭐

8. ✅ **SMART Health Check** (dari rufid)
   - **Effort**: High (SAT/NVMe protocol)
   - **Impact**: Troubleshoot USB bermasalah
   - **ROI**: ⭐⭐⭐

---

### **Priority 4 (Advanced - Optional)**
9. ⚠️ **Bootable Windows USB** (dari burn2disk)
   - **Effort**: Very High (500+ baris)
   - **Trade-off**: Scope creep (LiCik fokus raw image)

10. ⚠️ **Ventoy Multi-ISO** (dari Ventoid)
    - **Effort**: Very High (GPT + exFAT + Ventoy core)
    - **Trade-off**: Complex, butuh Ventoy assets

11. ⚠️ **Filesystem Browser + Recovery** (dari rufid)
    - **Effort**: Very High (FAT32/exFAT/NTFS parser)
    - **Trade-off**: Scope creep (LiCik fokus write)

---

## **Kesimpulan**

| Metric | LiCik | EtcherDroid | burn2disk | rufid | Ventoid |
|--------|-------|-------------|-----------|-------|---------|
| **Simplicity** | ⭐⭐⭐⭐ | ⭐⭐⭐⭐⭐ | ⭐⭐⭐ | ⭐⭐ | ⭐⭐ |
| **Performance** | ⭐⭐⭐ | ⭐⭐⭐⭐⭐ | ⭐⭐⭐ | ⭐⭐⭐⭐ | ⭐⭐⭐ |
| **Features** | ⭐⭐⭐ | ⭐⭐ | ⭐⭐⭐⭐ | ⭐⭐⭐⭐⭐ | ⭐⭐⭐⭐⭐ |
| **Safety** | ⭐⭐⭐ | ⭐⭐ | ⭐⭐⭐⭐ | ⭐⭐⭐⭐⭐ | ⭐⭐⭐⭐ |
| **Diagnostics** | ⭐⭐ | ⭐ | ⭐⭐⭐⭐ | ⭐⭐⭐⭐⭐ | ⭐⭐⭐ |

**LiCik-Helper** positioning: **Simple raw image writer dengan root support**

**Next step**: Implementasi Priority 1 (Buffered Async Write + WakeLock + Resume)?
