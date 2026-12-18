package id.licikhelper.root

import com.topjohnwu.superuser.Shell
import id.licikhelper.core.BlockDevice
import java.io.File

/**
 * Backend root untuk akses blok device via su/Shizuku.
 * Minimal implementation untuk proof-of-concept.
 */
class RootBlockDevice(
    private val devicePath: String, // e.g. "/dev/block/sda1"
    override val id: String,
    override val displayName: String,
) : BlockDevice {
    override val sizeBytes: Long get() {
        val result = Shell.cmd("blockdev --getsize64 $devicePath").exec()
        return result.out.firstOrNull()?.toLongOrNull() ?: 0L
    }
    override val blockSize: Int = 512
    override val isRemovable: Boolean = true

    override fun read(offsetBytes: Long, buf: ByteArray, len: Int) {
        // ponytail: simplified shell-based read; prod: use dd or native lib
        val result = Shell.cmd("dd if=$devicePath bs=1 skip=$offsetBytes count=$len 2>/dev/null | xxd -p").exec()
        val hex = result.out.joinToString("")
        val bytes = hex.chunked(2).mapNotNull { it.toIntOrNull(16)?.toByte() }
        bytes.forEachIndexed { i, b -> if (i < len) buf[i] = b }
    }

    override fun write(offsetBytes: Long, buf: ByteArray, len: Int) {
        // Unmount semua partisi dari device ini sebelum write
        if (offsetBytes == 0L) {
            unmountDevice()
        }
        // ponytail: simplified; prod: use dd or direct ioctl
        val hex = buf.take(len).joinToString("") { "%02x".format(it) }
        Shell.cmd("printf '\\x${hex.chunked(2).joinToString("\\x")}' | dd of=$devicePath bs=1 seek=$offsetBytes 2>/dev/null").exec()
    }

    private fun unmountDevice() {
        // Unmount semua mount point dari device ini (sda -> sda1, sda2, ...)
        val baseDev = devicePath.substringAfterLast("/").replace(Regex("\\d+$"), "")
        Shell.cmd("umount /dev/block/${baseDev}* 2>/dev/null || true").exec()
    }

    override fun flush() {
        Shell.cmd("sync").exec()
    }

    override fun close() {
        // No-op
    }

    companion object {
        /**
         * List block devices accessible via root.
         */
        fun listDevices(): List<RootBlockDevice> {
            val result = Shell.cmd("ls -la /dev/block/sd* /dev/block/mmc* 2>/dev/null | awk '{print \$NF}'").exec()
            return result.out.mapNotNull { path ->
                try {
                    RootBlockDevice(
                        path,
                        id = path.hashCode().toString(),
                        displayName = File(path).name
                    )
                } catch (e: Exception) {
                    null
                }
            }
        }

        /**
         * Check if Shizuku/su available.
         */
        fun isRootAvailable(): Boolean {
            return try {
                Shell.cmd("id").exec().isSuccess
            } catch (e: Exception) {
                false
            }
        }
    }
}
