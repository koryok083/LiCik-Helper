package id.licikhelper.core

import java.io.File
import java.io.InputStream

/**
 * Ekstrak dan handle ISO hybrid (Windows installer). Hybrid ISO punya:
 * - Offset 0x8001: PVD (Primary Volume Descriptor) dengan label
 * - Offset 0: MBR + bootcode (untuk boot dari USB)
 */
object IsoExtractor {
    data class IsoInfo(
        val isHybrid: Boolean,
        val isMbr: Boolean,
        val label: String?,
        val bootable: Boolean
    )

    fun detect(stream: InputStream): IsoInfo {
        val buf = ByteArray(32768)
        val read = stream.read(buf)
        if (read < 0x9000) return IsoInfo(false, false, null, false)

        // Deteksi MBR (hybrid ISO)
        val isMbr = buf.size >= 2 && buf[0x1FE] == 0x55.toByte() && buf[0x1FF] == 0xAA.toByte()

        // PVD di offset 0x8001 (sector 16)
        val pvdOffset = 0x8001
        if (read >= pvdOffset + 32) {
            // ISO 9660 PVD: byte 1 = 0x01, bytes 8-39 = volume label
            val isPvd = buf[pvdOffset] == 0x01.toByte()
            if (isPvd) {
                val label = buf.sliceArray((pvdOffset + 8)..(pvdOffset + 39))
                    .decodeToString(Charsets.US_ASCII)
                    .trimEnd('\u0000', ' ')
                return IsoInfo(isMbr, true, if (label.isEmpty()) null else label, true)
            }
        }

        return IsoInfo(isMbr, false, null, false)
    }

    // ponytail: ekstraksi penuh via mount/libarchive; prod: gunakan C library iso9660
    fun canProcess(isoInfo: IsoInfo): Boolean = isoInfo.isHybrid || isoInfo.bootable
}
