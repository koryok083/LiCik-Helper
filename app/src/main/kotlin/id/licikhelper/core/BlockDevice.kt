package id.licikhelper.core

import java.io.Closeable

/**
 * Abstraksi perangkat blok. Mesin penulis hanya bergantung pada antarmuka ini,
 * sehingga backend baru (root, Shizuku) cukup menambah satu implementasi.
 */
interface BlockDevice : Closeable {
    val id: String
    val displayName: String
    val sizeBytes: Long
    val blockSize: Int
    val isRemovable: Boolean

    /** Baca [length] byte mulai [offset] ke [buffer]. offset dan length kelipatan [blockSize]. */
    fun read(offset: Long, buffer: ByteArray, length: Int)

    /** Tulis [length] byte dari [buffer] mulai [offset]. offset dan length kelipatan [blockSize]. */
    fun write(offset: Long, buffer: ByteArray, length: Int)

    fun flush() {}
}
