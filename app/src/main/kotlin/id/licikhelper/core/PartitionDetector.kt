package id.licikhelper.core

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class PartitionInfo(
    val type: String, // "MBR", "GPT", "Unknown"
    val partitions: List<Partition>
)

data class Partition(
    val index: Int,
    val type: String,
    val startLBA: Long,
    val sizeLBA: Long,
    val label: String? = null
)

object PartitionDetector {
    fun detect(stream: InputStream): PartitionInfo {
        val header = ByteArray(512)
        stream.read(header)
        
        // Check MBR signature
        if (header[510].toInt() == 0x55 && header[511].toInt() and 0xFF == 0xAA) {
            // Check for GPT (protective MBR)
            if (header[450].toInt() and 0xFF == 0xEE) {
                return parseGPT(stream, header)
            }
            return parseMBR(header)
        }
        
        return PartitionInfo("Unknown", emptyList())
    }
    
    private fun parseMBR(header: ByteArray): PartitionInfo {
        val parts = mutableListOf<Partition>()
        for (i in 0..3) {
            val offset = 446 + i * 16
            val type = header[offset + 4].toInt() and 0xFF
            if (type == 0) continue
            
            val startLBA = readLE32(header, offset + 8)
            val sizeLBA = readLE32(header, offset + 12)
            
            parts.add(Partition(
                index = i + 1,
                type = "0x${type.toString(16).uppercase()}",
                startLBA = startLBA,
                sizeLBA = sizeLBA
            ))
        }
        return PartitionInfo("MBR", parts)
    }
    
    private fun parseGPT(stream: InputStream, mbr: ByteArray): PartitionInfo {
        // Read GPT header (LBA 1)
        val gptHeader = ByteArray(512)
        stream.read(gptHeader)
        
        // Verify GPT signature "EFI PART"
        val sig = String(gptHeader.copyOfRange(0, 8), Charsets.US_ASCII)
        if (sig != "EFI PART") {
            return PartitionInfo("Unknown", emptyList())
        }
        
        val numParts = readLE32(gptHeader, 80).toInt()
        val partEntrySize = readLE32(gptHeader, 84).toInt()
        val partTableLBA = readLE64(gptHeader, 72)
        
        // Skip to partition table (usually LBA 2, but read from header)
        // ponytail: simplified - assumes contiguous read; real impl should seek
        val parts = mutableListOf<Partition>()
        
        for (i in 0 until minOf(numParts, 128)) {
            val entry = ByteArray(partEntrySize)
            stream.read(entry)
            
            // Check if partition is used (type GUID not all zeros)
            if (entry.take(16).all { it == 0.toByte() }) continue
            
            val startLBA = readLE64(entry, 32)
            val endLBA = readLE64(entry, 40)
            val name = readUTF16LE(entry, 56, 36)
            
            parts.add(Partition(
                index = i + 1,
                type = "GPT",
                startLBA = startLBA,
                sizeLBA = endLBA - startLBA + 1,
                label = name.takeIf { it.isNotEmpty() }
            ))
        }
        
        return PartitionInfo("GPT", parts)
    }
    
    private fun readLE32(buf: ByteArray, off: Int): Long =
        ByteBuffer.wrap(buf, off, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
    
    private fun readLE64(buf: ByteArray, off: Int): Long =
        ByteBuffer.wrap(buf, off, 8).order(ByteOrder.LITTLE_ENDIAN).long
    
    private fun readUTF16LE(buf: ByteArray, off: Int, maxLen: Int): String {
        val chars = mutableListOf<Char>()
        for (i in 0 until maxLen step 2) {
            val c = readLE32(buf, off + i).toChar()
            if (c == '\u0000') break
            chars.add(c)
        }
        return chars.joinToString("")
    }
}
