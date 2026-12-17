package id.licikhelper.core

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LogEntry(
    val timestamp: Long,
    val level: String, // "INFO", "WARN", "ERROR"
    val message: String
)

class LogWriter(context: Context) {
    private val logsDir = File(context.filesDir, "logs")
    private val logFile: File
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    init {
        logsDir.mkdirs()
        val fileName = "licik-${System.currentTimeMillis() / 1000}.log"
        logFile = File(logsDir, fileName)
    }

    fun info(msg: String) = log("INFO", msg)
    fun warn(msg: String) = log("WARN", msg)
    fun error(msg: String) = log("ERROR", msg)
    fun error(msg: String, ex: Throwable) = log("ERROR", "$msg: ${ex.message}")

    private fun log(level: String, msg: String) {
        val entry = LogEntry(System.currentTimeMillis(), level, msg)
        val line = "${dateFormat.format(Date(entry.timestamp))} [$level] $msg\n"
        logFile.appendText(line)
    }

    fun getLogFile(): File = logFile

    fun clearOldLogs(maxAgeMs: Long = 7 * 24 * 60 * 60 * 1000L) {
        logsDir.listFiles()?.forEach { f ->
            if (System.currentTimeMillis() - f.lastModified() > maxAgeMs) {
                f.delete()
            }
        }
    }

    fun getAllLogs(): List<File> = logsDir.listFiles()?.toList() ?: emptyList()
}
