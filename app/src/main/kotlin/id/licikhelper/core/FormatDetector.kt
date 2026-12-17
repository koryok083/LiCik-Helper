package id.licikhelper.core

import java.io.InputStream

/**
 * Deteksi filesystem target (FAT32, NTFS, ext4, dll) dari boot sector.
 */
object FormatDetector {
    data class FormatInfo(
        val type: String,  // "FAT32", "NTFS", "exFAT", "ext4", "unknown"
        val maxFileSize: Long?  // null = unlimited
    )

    fun detect(device: BlockDevice): FormatInfo {
        val buf = ByteArray(1024)
        try {
            device.read(0, buf, buf.size)

            // FAT32: bytes 82-89 = "FAT32   "
            if (buf.size >= 90) {
                val sig = String(buf.sliceArray(82..89))
                if (sig.startsWith("FAT32")) {
                    return FormatInfo("FAT32", 4L * 1024 * 1024 * 1024 - 1) // 4GB - 1
                }
            }

            // NTFS: bytes 3-10 = "NTFS    "
            if (buf.size >= 11) {
                val sig = String(buf.sliceArray(3..10))
                if (sig.startsWith("NTFS")) {
                    return FormatInfo("NTFS", null)
                }
            }

            // exFAT: bytes 3-10 = "EXFAT   "
            if (buf.size >= 11) {
                val sig = String(buf.sliceArray(3..10))
                if (sig.startsWith("EXFAT")) {
                    return FormatInfo("exFAT", null) // 16 EB max
                }
            }

            // ext4: magic 0xEF53 at offset 0x438 (superblock offset 1024 + 56)
            if (buf.size >= 1024) {
                val magic = ((buf[0x438].toInt() and 0xFF) or ((buf[0x439].toInt() and 0xFF) shl 8))
                if (magic == 0xEF53) {
                    return FormatInfo("ext4", null)
                }
            }

            return FormatInfo("unknown", null)
        } catch (e: Exception) {
            return FormatInfo("unknown", null)
        }
    }
}
