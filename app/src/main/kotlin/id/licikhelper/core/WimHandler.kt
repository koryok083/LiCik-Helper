package id.licikhelper.core

import java.io.InputStream

/**
 * Handle Windows Imaging Format (WIM). Install.wim sering >4GB dan perlu split untuk FAT32.
 * Magic: "MSWIM\0\0\0" di offset 0, size di offset 8 (little-endian long).
 */
object WimHandler {
    data class WimInfo(
        val isWim: Boolean,
        val sizeBytes: Long?,
        val needsSplit: Boolean  // true jika >4GB dan target FAT32
    )

    fun detect(stream: InputStream): WimInfo {
        val buf = ByteArray(16)
        val read = stream.read(buf)
        if (read < 16) return WimInfo(false, null, false)

        // Magic: "MSWIM\0\0\0"
        val magic = buf.sliceArray(0..7)
        val isWim = magic.contentEquals(byteArrayOf(
            'M'.code.toByte(), 'S'.code.toByte(), 'W'.code.toByte(), 'I'.code.toByte(),
            'M'.code.toByte(), 0, 0, 0
        ))

        if (!isWim) return WimInfo(false, null, false)

        // Size at offset 8-15 (little-endian long)
        val size = buf.sliceArray(8..15).let {
            (it[0].toLong() and 0xFF) or
            ((it[1].toLong() and 0xFF) shl 8) or
            ((it[2].toLong() and 0xFF) shl 16) or
            ((it[3].toLong() and 0xFF) shl 24) or
            ((it[4].toLong() and 0xFF) shl 32) or
            ((it[5].toLong() and 0xFF) shl 40) or
            ((it[6].toLong() and 0xFF) shl 48) or
            ((it[7].toLong() and 0xFF) shl 56)
        }

        val fat32Limit = 4L * 1024 * 1024 * 1024 - 1
        return WimInfo(true, size, size > fat32Limit)
    }

    // ponytail: split WIM via wimlib-imagex; prod: integrate wimlib native lib
    fun canSplit(): Boolean = false
}
