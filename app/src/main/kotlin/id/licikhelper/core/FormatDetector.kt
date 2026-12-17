package id.licikhelper.core

import java.io.InputStream

/**
 * Deteksi filesystem target (FAT32, NTFS, ext4, dll) dari boot sector.
 */
object FormatDetector {
    data class FormatInfo(
        val type: String,  // "FAT32", "NTFS", "ext4", "unknown"
        val maxFileSize: Long?  // null = unlimited
    )

    fun detect(device: BlockDevice): FormatInfo {
        // ponytail: hanya deteksi FAT32 dari boot sector; prod: tambah NTFS/ext4/exFAT
        val buf = ByteArray(512)
        try {
            device.read(0, buf, 512)

            // FAT32: bytes 82-89 = "FAT32   "
            if (buf.size >= 90) {
                val sig = buf.sliceArray(82..89).decodeToString()
                if (sig.startsWith("FAT32")) {
                    return FormatInfo("FAT32", 4L * 1024 * 1024 * 1024 - 1) // 4GB - 1
                }
            }

            // NTFS: bytes 3-10 = "NTFS    "
            if (buf.size >= 11) {
                val sig = buf.sliceArray(3..10).decodeToString()
                if (sig.startsWith("NTFS")) {
                    return FormatInfo("NTFS", null)
                }
            }

            return FormatInfo("unknown", null)
        } catch (e: Exception) {
            return FormatInfo("unknown", null)
        }
    }
}
