package id.licikhelper.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import id.licikhelper.R
import id.licikhelper.core.ImageSource
import id.licikhelper.core.ImageWriter
import id.licikhelper.core.LogWriter
import id.licikhelper.core.Phase
import id.licikhelper.core.SafetyGuard
import id.licikhelper.ui.MainActivity
import id.licikhelper.usb.UsbBlockDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.jahnen.libaums.core.UsbMassStorageDevice

class WriteService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var currentJob: kotlinx.coroutines.Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: return START_NOT_STICKY
        when (action) {
            ACTION_START_WRITE -> handleStartWrite(intent)
            ACTION_CANCEL_WRITE -> handleCancelWrite()
        }
        return START_NOT_STICKY
    }

    private fun handleStartWrite(intent: Intent) {
        val imageUri = intent.getParcelableExtra<android.net.Uri>(EXTRA_IMAGE_URI) ?: return
        val imageSize = intent.getLongExtra(EXTRA_IMAGE_SIZE, 0L)
        val imageName = intent.getStringExtra(EXTRA_IMAGE_NAME) ?: "image"
        val deviceIndex = intent.getIntExtra(EXTRA_DEVICE_INDEX, -1)
        val backend = intent.getStringExtra(EXTRA_BACKEND) ?: "usb"
        val log = LogWriter(this)

        // Check battery before start
        if (ErrorDetector.isBatteryLow(this)) {
            log.warn("Baterai lemah (< 15%), pembatalan")
            sendBroadcast(Intent(ACTION_WRITE_ERROR).putExtra(EXTRA_ERROR, "Baterai lemah, penulisan dibatalkan"))
            stopSelf()
            return
        }

        startForegroundNotif("Menyiapkan penulisan...")
        acquireWakeLock()
        log.info("Mulai tulis ($backend): $imageName → device #$deviceIndex")

        // Register error detector
        ErrorDetector.registerErrorDetector(this) { errorMsg ->
            log.error(errorMsg)
            currentJob?.cancel()
            sendBroadcast(Intent(ACTION_WRITE_ERROR).putExtra(EXTRA_ERROR, errorMsg))
        }

        currentJob = scope.launch {
            try {
                val ctx = this@WriteService
                val source = ImageSource(imageName, imageSize) { ctx.contentResolver.openInputStream(imageUri)!! }
                var dev: id.licikhelper.core.BlockDevice? = null

                try {
                    dev = when (backend) {
                        "root" -> withContext(Dispatchers.IO) {
                            val devices = id.licikhelper.root.RootBlockDevice.listDevices()
                            devices.getOrNull(deviceIndex)
                        }
                        else -> {
                            val um = ctx.getSystemService(Context.USB_SERVICE) as android.hardware.usb.UsbManager
                            val devs = UsbMassStorageDevice.getMassStorageDevices(ctx)
                            val msd = devs.getOrNull(deviceIndex)
                            if (msd != null) withContext(Dispatchers.IO) { UsbBlockDevice.open(msd, ctx) } else null
                        }
                    }
                    if (dev == null) {
                        log.error("Device #$deviceIndex tidak ditemukan")
                        sendBroadcast(Intent(ACTION_WRITE_ERROR).putExtra(EXTRA_ERROR, "Perangkat tidak ditemukan"))
                        return@launch
                    }

                    log.info("Device terbuka: ${dev.displayName} (${dev.sizeBytes} bytes)")

                    SafetyGuard.check(dev, imageSize)
                    SafetyGuard.recheck(dev, dev.id, dev.sizeBytes)

                    val speedSamples = mutableListOf<Long>() // rolling speed window
                    ImageWriter().write(source, dev, dev.id, dev.sizeBytes).collect { p ->
                        // rolling speed: last 5 samples (5s @ 1 sample/s)
                        val bps = p.bytesPerSecond ?: 0L
                        speedSamples.add(bps)
                        if (speedSamples.size > 5) speedSamples.removeAt(0)
                        val avgBps = if (speedSamples.isNotEmpty()) speedSamples.average().toLong() else bps

                        updateNotif(p.copy(bytesPerSecond = avgBps))
                        sendBroadcast(Intent(ACTION_WRITE_PROGRESS).apply {
                            putExtra(EXTRA_PHASE, p.phase.name)
                            putExtra(EXTRA_DONE_BYTES, p.doneBytes)
                            putExtra(EXTRA_TOTAL_BYTES, p.totalBytes)
                            putExtra(EXTRA_BPS, avgBps)
                            putExtra(EXTRA_SHA256, p.sha256)
                        })
                    }
                    log.info("Tulis selesai. SHA-256: ${dev.sizeBytes}")
                    sendBroadcast(Intent(ACTION_WRITE_DONE).putExtra(EXTRA_SHA256, dev.sizeBytes.toString()))
                } catch (e: Exception) {
                    log.error("Gagal menulis", e)
                    sendBroadcast(Intent(ACTION_WRITE_ERROR).putExtra(EXTRA_ERROR, e.message ?: "Gagal menulis"))
                } finally {
                    withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { dev?.close() }
                }
            } catch (e: Exception) {
                log.error("Kesalahan internal", e)
                sendBroadcast(Intent(ACTION_WRITE_ERROR).putExtra(EXTRA_ERROR, "Kesalahan internal: ${e.message}"))
            }
            stopSelf()
        }
    }

    private fun handleCancelWrite() {
        currentJob?.cancel()
        stopSelf()
    }

    private fun startForegroundNotif(text: String) {
        ensureNotifChannel()
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("LiCik-Helper")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(
                PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            )
            .addAction(0, "Batal", PendingIntent.getService(this, 1, Intent(this, WriteService::class.java).setAction(ACTION_CANCEL_WRITE), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .build()
        if (Build.VERSION.SDK_INT >= 31) {
            startForeground(NOTIF_ID, notif, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun updateNotif(p: id.licikhelper.core.Progress) {
        ensureNotifChannel()
        val pct = if ((p.totalBytes ?: 0) > 0) (p.doneBytes * 100 / p.totalBytes!!).toInt() else 0
        val mbps = (p.bytesPerSecond ?: 0L) / 1024 / 1024

        // ETA
        val eta = if ((p.bytesPerSecond ?: 0L) > 0 && p.totalBytes != null && p.doneBytes < p.totalBytes) {
            val remain = p.totalBytes - p.doneBytes
            val secs = remain / (p.bytesPerSecond ?: 1L)
            if (secs < 60) "${secs}s" else "${secs / 60}m"
        } else ""

        val text = "${p.phase.name}: $pct% ($mbps MB/s)${if (eta.isNotEmpty()) " • $eta" else ""}"
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("LiCik-Helper")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setProgress(100, pct, false)
            .setOngoing(true)
            .build()
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIF_ID, notif)
    }

    private fun ensureNotifChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Penulisan Image", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    override fun onDestroy() {
        releaseWakeLock()
        scope.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LiCikHelper::WriteWakeLock").apply {
            setReferenceCounted(false)
            acquire(60 * 60 * 1000L) // 1 hour max
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    companion object {
        const val CHANNEL_ID = "write_service"
        const val NOTIF_ID = 42
        const val ACTION_START_WRITE = "id.licikhelper.action.START_WRITE"
        const val ACTION_CANCEL_WRITE = "id.licikhelper.action.CANCEL_WRITE"
        const val ACTION_WRITE_PROGRESS = "id.licikhelper.action.WRITE_PROGRESS"
        const val ACTION_WRITE_DONE = "id.licikhelper.action.WRITE_DONE"
        const val ACTION_WRITE_ERROR = "id.licikhelper.action.WRITE_ERROR"
        const val EXTRA_IMAGE_URI = "image_uri"
        const val EXTRA_IMAGE_SIZE = "image_size"
        const val EXTRA_IMAGE_NAME = "image_name"
        const val EXTRA_DEVICE_INDEX = "device_index"
        const val EXTRA_BACKEND = "backend"
        const val EXTRA_PHASE = "phase"
        const val EXTRA_DONE_BYTES = "done_bytes"
        const val EXTRA_TOTAL_BYTES = "total_bytes"
        const val EXTRA_BPS = "bps"
        const val EXTRA_SHA256 = "sha256"
        const val EXTRA_ERROR = "error"
    }
}
