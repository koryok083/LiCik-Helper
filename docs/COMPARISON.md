# Perbandingan Fitur: EtcherDroid vs burn2disk vs LiCik-Helper

## **Ringkasan Arsitektur**

| Aspek | EtcherDroid | burn2disk | LiCik-Helper |
|-------|-------------|-----------|--------------|
| **Library USB** | libaums 0.9.4 + LibUSB | libaums + RawUsbBlockDevice | libaums 0.9.4 |
| **Write Approach** | Direct BlockDeviceDriver | FAT32 format → UsbFile API | Direct BlockDeviceDriver |
| **Unmount Strategy** | Tidak unmount | Tidak unmount | Sempat coba unmount (gagal) |
| **Multi-LUN** | ✅ Iterate 0..maxLun | ❌ Single device | ❌ Single device |
| **Buffered Write** | ✅ Stream + async worker | ❌ Synchronous 64KB chunks | ❌ Synchronous 4MB chunks |
| **Verification** | ❌ Tidak ada | ✅ SHA-1 per file | ✅ SHA-256 full image |
| **Resume Support** | ❌ Tidak ada | ❌ Tidak ada | ❌ Tidak ada |
| **Root Support** | ❌ Tidak ada | ❌ Tidak ada | ✅ Via libsu |
| **SD Card Support** | ❌ Tidak ada | ✅ Via SAF (non-bootable) | ❌ Tidak ada |

---

## **1. Write Strategy (Paling Penting)**

### **EtcherDroid**: Direct BlockDeviceDriver
```kotlin
val driver = BlockDeviceDriverFactory.createBlockDevice(usbCommunication, lun = 0.toByte())
driver.init()
driver.write(blockNumber, buffer) // Raw block write
```

**Pro**:
- Langsung ke hardware, bypass filesystem
- Tidak perlu format dulu
- Stabil untuk raw image write

**Cons**:
- Tidak ada filesystem mount (tidak bisa copy file per file)

---

### **burn2disk**: Format FAT32 → UsbFile API
```kotlin
// 1. Format FAT32 dulu
Fat32Formatter(blockDevice).format(capacity, volumeLabel)

// 2. Mount filesystem
val fs = Fat32FileSystem.read(partitionDevice)
val root = fs.rootDirectory

// 3. Write via filesystem
val file = root.createFile("setup.exe")
file.write(offset, buffer)
file.flush()
```

**Pro**:
- Bootable USB untuk Windows installer (FAT32 + MBR)
- File-by-file write (bisa split WIM >4GB)
- Filesystem verification via SHA-1

**Cons**:
- Harus format dulu (destructive)
- Lebih lambat (filesystem overhead)
- Kompleks (MBR + FAT32 + boot sector)

---

### **LiCik-Helper**: Direct BlockDeviceDriver (seperti EtcherDroid)
```kotlin
val driver = getDriverFromPartition(partition)
driver.write(offset / blockSize, ByteBuffer.wrap(buffer, 0, length))
```

**Pro**:
- Raw block write, fastest
- Simple (no format, no filesystem)

**Cons**:
- Tidak ada filesystem (purely raw image)

---

## **2. Buffered Async Write (Performance Critical)**

### **EtcherDroid**: ✅ **Stream-based dengan background worker**
```kotlin
class BlockDeviceOutputStream(
    blockDev: BlockDeviceDriver,
    bufferBlocks: Long = 512, // ~2MB
    queueSize: Int = 4
) {
    private val mBlockChannel = Channel<Pair<Long, ByteBuffer>>(queueSize)
    private val mIoThreadJob = coroutineScope.launch(Dispatchers.IO) {
        while (true) {
            val (blockNumber, buffer) = blockChannel.receive()
            blockDev.write(blockNumber, buffer) // Background write
        }
    }
}
```

**Benefit**:
- UI tetap responsif (write di background thread)
- Double buffering (queue 4 items)
- Throughput lebih tinggi (tidak wait per chunk)

---

### **burn2disk**: ❌ **Synchronous 64KB chunks**
```kotlin
val buffer = ByteArray(64 * 1024)
while (remaining > 0) {
    raf.readFully(buffer, 0, toRead)
    target.write(offset, ByteBuffer.wrap(buffer, 0, toRead)) // Blocking
    offset += toRead
}
```

**Drawback**:
- UI freeze saat write
- Throughput rendah (wait per 64KB)

---

### **LiCik-Helper**: ❌ **Synchronous 4MB chunks**
```kotlin
val buf = ByteArray(chunkSize) // 4MB
while (true) {
    val n = readFully(input, buf)
    target.write(offsetBytes, buf, n) // Blocking
    offsetBytes += n
}
```

**Drawback**:
- UI bisa freeze (foreground service saja tidak cukup)
- Chunk besar (4MB) → memory spike

---

## **3. Device Reconnect & Resume**

### **EtcherDroid**: ✅ **Device matching via VID/PID**
```kotlin
data class UsbMassStorageDeviceDescriptor(
    val usbDevice: UsbDevice,
    val usbInterface: UsbInterface,
    val inEndpoint: UsbEndpoint,
    val outEndpoint: UsbEndpoint
)

infix fun UsbDevice.matches(other: UsbDevice): Boolean {
    return manufacturerName == other.manufacturerName &&
        productName == other.productName &&
        vendorId == other.vendorId &&
        productId == other.productId &&
        serialNumber == other.serialNumber
}
```

**Benefit**:
- Bisa detect device sama setelah cabut-colok
- Resume write dari `writtenOffset` (track berapa bytes sudah sampai device)

---

### **burn2disk**: ❌ Tidak ada resume
- Write ulang dari awal jika gagal

---

### **LiCik-Helper**: ❌ Tidak ada resume
- Write ulang dari awal jika gagal

---

## **4. Multi-LUN Support (Card Reader)**

### **EtcherDroid**: ✅ **Iterate semua LUN**
```kotlin
val maxLun = ByteArray(1)
usbCommunication.controlTransfer(161, 254, 0, usbInterface.id, maxLun, 1)

for (lun in 0..maxLun[0]) {
    val blockDevice = BlockDeviceDriverFactory.createBlockDevice(
        usbCommunication, lun = lun.toByte()
    )
    try {
        blockDevice.init()
        mutableBlockDevices[lun] = blockDevice
    } catch (e: MediaNotInserted) {
        continue // Slot kosong
    }
}
```

**Benefit**:
- Support card reader dengan banyak slot
- User pilih slot mana yang mau ditulis

---

### **burn2disk**: ❌ Single device
- Hanya ambil device pertama

---

### **LiCik-Helper**: ❌ Single device
- Hanya ambil partisi pertama

---

## **5. Verification Strategy**

### **EtcherDroid**: ❌ **Tidak ada verifikasi**

---

### **burn2disk**: ✅ **SHA-1 per file**
```kotlin
suspend fun verify(isoFile: File, deviceId: Int) {
    val fs = Fat32FileSystem.read(partitionDevice)
    val root = fs.rootDirectory
    
    for (entry in isoEntries) {
        val usbFile = root.search(entry.fullPath)
        val isoHash = hashIsoExtent(raf, entry.extentLba, entry.sizeBytes)
        val usbHash = hashUsbFile(usbFile, entry.sizeBytes)
        if (isoHash != usbHash) {
            throw BurnException("HASH MISMATCH: ${entry.fullPath}")
        }
    }
}
```

**Benefit**:
- Verify file-by-file (granular)
- Skip WIM yang di-split (karena format berubah)

**Drawback**:
- Butuh mount filesystem (re-read boot sector)
- Lambat (hash per file)

---

### **LiCik-Helper**: ✅ **SHA-256 full image**
```kotlin
// Phase 1: Write + hash
sha.update(buf, 0, n)
target.write(offsetBytes, buf, n)

// Phase 2: Verify - baca ulang
target.read(pos, buf, padded)
vsha.update(buf, 0, want.toInt())

// Compare
if (writeHash != verifyHash) throw Exception("Verification failed")
```

**Benefit**:
- Full image integrity check
- Tidak butuh filesystem

**Drawback**:
- Lambat (read ulang full image)
- Tidak granular (tidak tau file mana yang corrupt)

---

## **6. Format & Bootable USB**

### **EtcherDroid**: ❌ **Tidak ada format**
- Langsung raw write (assume image sudah bootable)

---

### **burn2disk**: ✅ **FAT32 Formatter + MBR**
```kotlin
class Fat32Formatter(blockDevice: BlockDeviceDriver) {
    fun format(capacityBytes: Long, volumeLabel: String, onProgress: (Int) -> Unit) {
        // 1. Write MBR (partition table)
        val partitionStartLba = (1L shl 20) / blockSize // 1MB offset
        writeMBR(partitionStartLba, partitionSectors)
        
        // 2. Write FAT32 boot sector
        writeBootSector(partitionStartLba, volumeLabel)
        
        // 3. Initialize FAT
        writeFAT(partitionStartLba + 32, fatSize)
        
        // 4. Clear root directory
        clearRootDir(rootLba)
    }
}
```

**Benefit**:
- Bootable Windows installer USB
- FAT32 filesystem (bisa browse dari PC/Android)

**Use case**: 
- Windows installer ISO → bootable USB
- Split WIM >4GB → .swm parts

---

### **LiCik-Helper**: ❌ **Tidak ada format**
- Raw write saja (bootable tergantung image)

---

## **7. Error Handling & Diagnostics**

### **EtcherDroid**: ⭐ **Custom exception types**
```kotlin
class UsbCommunicationTimeoutException : Exception()
class UsbCommunicationException : Exception()
```

---

### **burn2disk**: ⭐⭐⭐ **Full diagnostic tool**
```kotlin
suspend fun diagnose(deviceId: Int): String {
    // Read MBR
    val mbr = readSector(0)
    sb.appendLine("Partition type (byte 450): 0x${hex(mbr.get(450))} (should be 0x0C)")
    
    // Read boot sector
    val boot = readSector(partitionStartLba)
    sb.appendLine("Bytes per sector: ${le16(boot, 11)} (should be 512)")
    
    // Read FAT
    val fat = readSector(fatLba)
    sb.appendLine("Entry 0: ${hexRange(fat, 0, 3)} (should be F8 FF FF 0F)")
    
    // Read root directory
    val rootDir = readSector(rootLba)
    sb.appendLine("Volume label: '${String(label, Charsets.US_ASCII)}'")
    
    return sb.toString()
}
```

**Benefit**:
- Pinpoint exact sector yang salah
- User bisa kirim diagnostic report
- Developer bisa debug tanpa hardware

---

### **LiCik-Helper**: ⭐ **Generic exception + log file**
```kotlin
log.error("Gagal menulis", e)
// Log file: /data/data/id.licikhelper/files/logs/write_*.log
```

**Drawback**:
- Tidak ada low-level diagnostic
- User tidak tau sector mana yang corrupt

---

## **8. Progress & Speed Tracking**

### **EtcherDroid**: ✅ **Rolling speed + ETA**
```kotlin
private data class SpeedSample(val timeMs: Long, val bytesWritten: Long)
private val speedSamples = ArrayDeque<SpeedSample>()

private fun rollingSpeedMBps(): Float {
    val oldest = speedSamples.first()
    val newest = speedSamples.last()
    val sec = (newest.timeMs - oldest.timeMs) / 1000f
    return (newest.bytesWritten - oldest.bytesWritten) / sec / (1024f * 1024f)
}

private fun etaSeconds(bytesWritten: Long, totalBytes: Long): Int {
    val mbps = rollingSpeedMBps()
    val remainingBytes = totalBytes - bytesWritten
    return (remainingBytes / (mbps * 1024f * 1024f)).toInt()
}
```

---

### **burn2disk**: ✅ **Rolling speed + ETA** (sama seperti EtcherDroid)

---

### **LiCik-Helper**: ✅ **Instant speed (per chunk)**
```kotlin
val speed = (doneBytes - prevBytes) / elapsedSeconds
Progress(phase, doneBytes, totalBytes, bytesPerSecond = speed, sha256)
```

**Drawback**:
- Speed fluktuatif (tidak smooth)
- Tidak ada ETA

---

## **9. WakeLock (Battery Optimization)**

### **EtcherDroid**: ❌ **Tidak ada WakeLock**

---

### **burn2disk**: ✅ **PARTIAL_WAKE_LOCK**
```kotlin
val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Burn2Disk::BurnWakeLock")
wakeLock.acquire(60 * 60 * 1000L) // 1 hour safety timeout
```

**Benefit**:
- CPU tetap jalan saat screen off
- Foreground service saja tidak cukup (bisa di-throttle)

---

### **LiCik-Helper**: ❌ **Foreground service saja**
```kotlin
startForeground(NOTIFICATION_ID, notification)
// Tidak ada WakeLock explicit
```

**Drawback**:
- Bisa throttle saat battery saver mode

---

## **10. SD Card Support**

### **burn2disk**: ✅ **Via SAF (Storage Access Framework)**
```kotlin
class SdCardBurnEngine {
    suspend fun burn(isoFile: File, sdCardUri: Uri) {
        val destRoot = DocumentFile.fromTreeUri(context, sdCardUri)
        val destFolder = destRoot.createDirectory(folderName)
        
        // Extract ISO file by file
        for (entry in isoEntries) {
            val destFile = parent.createFile("application/octet-stream", entry.name)
            context.contentResolver.openOutputStream(destFile.uri)?.use { out ->
                isoRaf.seek(entry.extentLba * ISO_SECTOR)
                // Copy file
            }
        }
    }
}
```

**Benefit**:
- Tidak butuh root
- Extract ISO contents ke SD card (non-bootable)

**Use case**:
- Raspberry Pi (boot dari file)
- Carry ISO contents tanpa raw image

---

### **LiCik-Helper**: ❌ **Tidak support SD card**

---

## **Rekomendasi Fitur untuk LiCik-Helper**

### **Priority 1 (Critical - Reliability)**
1. ✅ **Buffered Async Write** (dari EtcherDroid)
   - Background worker thread
   - Double buffering (queue 4 items)
   - **Impact**: UI responsif, throughput 2-3x lebih cepat
   - **Effort**: High (rewrite ImageWriter)

2. ✅ **WakeLock** (dari burn2disk)
   - PARTIAL_WAKE_LOCK untuk prevent throttle
   - **Impact**: Write tidak gagal saat screen off
   - **Effort**: Low (1 file, 10 baris)

3. ✅ **Device Reconnect & Resume** (dari EtcherDroid)
   - Track `writtenOffset` vs `bufferedOffset`
   - Match device via VID/PID
   - **Impact**: Resume dari offset terakhir jika disconnect
   - **Effort**: High (rewrite error handling + state management)

---

### **Priority 2 (Performance - UX)**
4. ✅ **Rolling Speed + ETA** (dari burn2disk)
   - ArrayDeque<SpeedSample> untuk smooth speed
   - ETA calculation dari rolling average
   - **Impact**: Better UX (user tau berapa lama lagi)
   - **Effort**: Low (10-20 baris di ImageWriter)

5. ✅ **Multi-LUN Support** (dari EtcherDroid)
   - Iterate 0..maxLun
   - User pilih slot card reader
   - **Impact**: Support card reader multi-slot
   - **Effort**: Medium (rewrite device detection)

---

### **Priority 3 (Diagnostics - Developer)**
6. ✅ **Diagnostic Tool** (dari burn2disk)
   - Read MBR, boot sector, FAT, root dir
   - Hex dump + interpretation
   - **Impact**: User bisa kirim diagnostic report
   - **Effort**: Medium (1 file baru, 200 baris)

7. ✅ **Custom Exception Types** (dari burn2disk)
   - `UsbCommunicationTimeoutException`
   - `PartitionNotFoundException`
   - `VerificationFailedException`
   - **Impact**: Better error messages
   - **Effort**: Low (5-10 exception classes)

---

### **Priority 4 (Advanced - Optional)**
8. ⚠️ **FAT32 Format + Bootable USB** (dari burn2disk)
   - MBR + FAT32 formatter
   - Bootable Windows installer USB
   - **Impact**: Support Windows ISO → bootable USB
   - **Effort**: Very High (500+ baris, complex)
   - **Trade-off**: Scope creep (LiCik fokus raw image)

9. ⚠️ **SD Card via SAF** (dari burn2disk)
   - Extract ISO contents ke SD card
   - Non-bootable, file-by-file copy
   - **Impact**: Support SD card tanpa root
   - **Effort**: Medium (100 baris)
   - **Trade-off**: Not bootable (less useful)

---

## **Kesimpulan: Apa yang WAJIB diimplementasi**

| Fitur | Priority | Effort | ROI |
|-------|----------|--------|-----|
| Buffered Async Write | P1 | High | ⭐⭐⭐⭐⭐ |
| WakeLock | P1 | Low | ⭐⭐⭐⭐⭐ |
| Device Reconnect & Resume | P1 | High | ⭐⭐⭐⭐ |
| Rolling Speed + ETA | P2 | Low | ⭐⭐⭐⭐ |
| Multi-LUN Support | P2 | Medium | ⭐⭐⭐ |
| Diagnostic Tool | P3 | Medium | ⭐⭐⭐ |
| Custom Exception Types | P3 | Low | ⭐⭐ |

**Next Step**: Approve implementasi Priority 1 (Buffered Async Write, WakeLock, Resume)?
