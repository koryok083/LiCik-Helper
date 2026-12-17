package id.licikhelper.core

import java.io.File
import java.io.RandomAccessFile

/** Perangkat tiruan berbasis file, untuk unit test tanpa hardware. */
class FileBlockDevice(
    file: File,
    override val sizeBytes: Long = file.length(),
    override val blockSize: Int = 512,
    override val isRemovable: Boolean = true,
    override val displayName: String = file.name,
) : BlockDevice {
    override val id: String = "file:" + file.absolutePath
    private val raf = RandomAccessFile(file, "rw").also { if (it.length() < sizeBytes) it.setLength(sizeBytes) }

    override fun read(offset: Long, buffer: ByteArray, length: Int) {
        raf.seek(offset)
        raf.readFully(buffer, 0, length)
    }

    override fun write(offset: Long, buffer: ByteArray, length: Int) {
        raf.seek(offset)
        raf.write(buffer, 0, length)
    }

    override fun flush() = raf.fd.sync()
    override fun close() = raf.close()
}
