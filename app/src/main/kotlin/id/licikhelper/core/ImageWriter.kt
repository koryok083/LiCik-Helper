package id.licikhelper.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.security.MessageDigest

enum class Phase { WRITING, VERIFYING, DONE }

data class Progress(
    val phase: Phase,
    val doneBytes: Long,
    val totalBytes: Long?,
    val bytesPerSecond: Long,
    val sha256: String? = null,
)

/** Mesin penulis: tulis aliran image ke [BlockDevice], lalu baca ulang dan cocokkan SHA-256. */
class ImageWriter(private val chunkSize: Int = 4 * 1024 * 1024) {

    fun write(
        source: ImageSource,
        target: BlockDevice,
        confirmedId: String = target.id,
        confirmedSize: Long = target.sizeBytes,
        verify: Boolean = true,
    ): Flow<Progress> = flow {
        SafetyGuard.check(target, source.sizeBytes)
        SafetyGuard.recheck(target, confirmedId, confirmedSize)

        val bs = target.blockSize
        require(chunkSize % bs == 0) { "chunkSize harus kelipatan blockSize" }
        val sha = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(chunkSize)
        var offset = 0L
        var imageBytes = 0L
        val start = System.nanoTime()
        fun speed(done: Long): Long {
            val s = (System.nanoTime() - start) / 1e9
            return if (s > 0) (done / s).toLong() else 0L
        }

        source.open().use { input ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = readFully(input, buf)
                if (n <= 0) break
                sha.update(buf, 0, n)
                // Padding nol sampai kelipatan blockSize untuk potongan terakhir.
                val padded = ((n + bs - 1) / bs) * bs
                if (padded > n) java.util.Arrays.fill(buf, n, padded, 0)
                if (offset + padded > target.sizeBytes) {
                    throw SafetyException("Image melebihi kapasitas target saat menulis.")
                }
                target.write(offset, buf, padded)
                offset += padded
                imageBytes += n
                emit(Progress(Phase.WRITING, imageBytes, source.sizeBytes, speed(imageBytes)))
                if (n < buf.size) break
            }
        }
        target.flush()
        val expected = sha.digest().toHex()

        if (verify) {
            val vsha = MessageDigest.getInstance("SHA-256")
            var pos = 0L
            val vstart = System.nanoTime()
            while (pos < imageBytes) {
                currentCoroutineContext().ensureActive()
                val want = minOf(chunkSize.toLong(), imageBytes - pos)
                val padded = (((want + bs - 1) / bs) * bs).toInt()
                target.read(pos, buf, padded)
                vsha.update(buf, 0, want.toInt())
                pos += want
                val s = (System.nanoTime() - vstart) / 1e9
                emit(Progress(Phase.VERIFYING, pos, imageBytes, if (s > 0) (pos / s).toLong() else 0L))
            }
            val actual = vsha.digest().toHex()
            if (actual != expected) throw SafetyException("Verifikasi gagal: hash tidak cocok.")
        }
        emit(Progress(Phase.DONE, imageBytes, imageBytes, speed(imageBytes), expected))
    }.flowOn(Dispatchers.IO)

    private fun readFully(input: java.io.InputStream, buf: ByteArray): Int {
        var total = 0
        while (total < buf.size) {
            val r = input.read(buf, total, buf.size - total)
            if (r < 0) break
            total += r
        }
        return total
    }

    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }
}
