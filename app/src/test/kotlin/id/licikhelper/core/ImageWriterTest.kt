package id.licikhelper.core

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.GZIPOutputStream

class ImageWriterTest {
    private fun tmp(size: Long = 0): File = File.createTempFile("blk", ".img").apply { deleteOnExit(); if (size > 0) RandomAccessFile(this, "rw").use { it.setLength(size) } }
    private fun data(n: Int) = ByteArray(n) { (it * 31 + 7).toByte() }

    @Test fun writesAndVerifiesRawImage() = runBlocking {
        val img = data(1_300_000)
        val dev = FileBlockDevice(tmp(4 * 1024 * 1024))
        val src = ImageSource("a.img", img.size.toLong()) { img.inputStream() }
        val out = ImageWriter(chunkSize = 512 * 1024).write(src, dev).toList()
        assertEquals(Phase.DONE, out.last().phase)
        val back = ByteArray(img.size.let { ((it + 511) / 512) * 512 })
        dev.read(0, back, back.size)
        assertArrayEquals(img, back.copyOf(img.size))
    }

    @Test fun decompressesGzip() = runBlocking {
        val img = data(700_000)
        val bos = ByteArrayOutputStream().also { GZIPOutputStream(it).use { g -> g.write(img) } }
        val gz = bos.toByteArray()
        val dev = FileBlockDevice(tmp(2 * 1024 * 1024))
        val src = ImageSource("a.img.gz", gz.size.toLong()) { gz.inputStream() }
        val last = ImageWriter(chunkSize = 256 * 1024).write(src, dev).toList().last()
        assertEquals(img.size.toLong(), last.doneBytes)
    }

    @Test(expected = SafetyException::class) fun rejectsImageLargerThanTarget(): Unit = runBlocking {
        val img = data(2_000_000)
        val dev = FileBlockDevice(tmp(1_000_000))
        ImageWriter().write(ImageSource("a.img", img.size.toLong()) { img.inputStream() }, dev).toList()
        Unit
    }

    @Test(expected = SafetyException::class) fun blocksNonRemovable(): Unit = runBlocking {
        val dev = FileBlockDevice(tmp(1_000_000), isRemovable = false)
        ImageWriter().write(ImageSource("a.img", 10) { ByteArray(10).inputStream() }, dev).toList()
        Unit
    }

    @Test(expected = SafetyException::class) fun detectsTargetChange(): Unit = runBlocking {
        val dev = FileBlockDevice(tmp(1_000_000))
        ImageWriter().write(ImageSource("a.img", 10) { ByteArray(10).inputStream() }, dev, confirmedId = "other").toList()
        Unit
    }
}
