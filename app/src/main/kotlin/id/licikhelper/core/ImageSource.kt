package id.licikhelper.core

import com.github.luben.zstd.ZstdInputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream
import org.tukaani.xz.XZInputStream

class UnsupportedFormatException(message: String) : Exception(message)

/**
 * Sumber image. [rawSize] = ukuran file di disk; [sizeBytes] = ukuran setelah dekompresi
 * jika diketahui (null untuk gz/zip/xz/zst karena belum diketahui sebelum dibaca).
 */
class ImageSource(
    val name: String,
    val rawSize: Long,
    private val openRaw: () -> InputStream,
) {
    private val lower = name.lowercase()

    val isCompressed: Boolean get() = lower.endsWith(".gz") || lower.endsWith(".zip") || lower.endsWith(".xz") || lower.endsWith(".zst")
    val isIso: Boolean get() = lower.endsWith(".iso")
    val sizeBytes: Long? get() = if (isCompressed) null else rawSize

    fun open(): InputStream = when {
        lower.endsWith(".gz") -> GZIPInputStream(openRaw(), 1 shl 16)
        lower.endsWith(".zip") -> firstFileOfZip(openRaw())
        lower.endsWith(".xz") -> XZInputStream(openRaw())
        lower.endsWith(".zst") -> ZstdInputStream(openRaw())
        else -> openRaw()
    }

    private fun firstFileOfZip(raw: InputStream): InputStream {
        val zin = ZipInputStream(raw, Charsets.UTF_8)
        while (true) {
            val entry = zin.nextEntry ?: throw UnsupportedFormatException("ZIP tidak berisi file.")
            if (!entry.isDirectory) return zin
        }
    }
}
