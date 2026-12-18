package id.licikhelper.ui

import android.app.Application
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import id.licikhelper.core.FormatDetector
import id.licikhelper.core.IsoExtractor
import id.licikhelper.core.LogWriter
import id.licikhelper.core.WimHandler
import id.licikhelper.core.Phase
import id.licikhelper.core.PartitionDetector
import id.licikhelper.core.PartitionInfo
import id.licikhelper.core.Progress
import id.licikhelper.service.WriteService
import id.licikhelper.usb.UsbBlockDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.jahnen.libaums.core.UsbMassStorageDevice

data class UsbEntry(val msd: UsbMassStorageDevice, val label: String)

data class UiState(
    val imageName: String? = null,
    val imageSize: Long? = null,
    val imageUri: Uri? = null,
    val imagePartitions: PartitionInfo? = null,
    val isoInfo: IsoExtractor.IsoInfo? = null,
    val wimInfo: WimHandler.WimInfo? = null,
    val backend: String = "usb", // "usb" atau "root"
    val rootAvailable: Boolean = false,
    val targets: List<UsbEntry> = emptyList(),
    val selected: Int = -1,
    val confirming: Boolean = false,
    val targetFormat: String? = null,
    val targetRemovable: Boolean? = null,
    val formatWarning: String? = null,
    val progress: Progress? = null,
    val message: String? = null,
    val busy: Boolean = false,
    val logExpanded: Boolean = false,
    val logContent: String = "",
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    private val action = "id.licikhelper.USB_PERMISSION"

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { refresh() }
    }

    private val writeReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                WriteService.ACTION_WRITE_PROGRESS -> {
                    val phase = Phase.valueOf(i.getStringExtra(WriteService.EXTRA_PHASE) ?: "WRITING")
                    val done = i.getLongExtra(WriteService.EXTRA_DONE_BYTES, 0)
                    val total = i.getLongExtra(WriteService.EXTRA_TOTAL_BYTES, 0)
                    val bps = i.getLongExtra(WriteService.EXTRA_BPS, 0)
                    val sha256 = i.getStringExtra(WriteService.EXTRA_SHA256)
                    _state.value = _state.value.copy(
                        progress = Progress(phase, done, total, bps, sha256),
                        busy = phase != Phase.DONE
                    )
                }
                WriteService.ACTION_WRITE_DONE -> {
                    val sha256 = i.getStringExtra(WriteService.EXTRA_SHA256) ?: ""
                    _state.value = _state.value.copy(
                        busy = false,
                        message = "Berhasil. SHA-256: $sha256"
                    )
                }
                WriteService.ACTION_WRITE_ERROR -> {
                    val error = i.getStringExtra(WriteService.EXTRA_ERROR) ?: "Gagal"
                    _state.value = _state.value.copy(busy = false, message = error)
                }
            }
        }
    }

    init {
        ContextCompat.registerReceiver(
            app, usbReceiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        val writeFilter = IntentFilter().apply {
            addAction(WriteService.ACTION_WRITE_PROGRESS)
            addAction(WriteService.ACTION_WRITE_DONE)
            addAction(WriteService.ACTION_WRITE_ERROR)
        }
        ContextCompat.registerReceiver(app, writeReceiver, writeFilter, ContextCompat.RECEIVER_NOT_EXPORTED)
        refresh()
        refreshRoot()
    }

    fun pickImage(uri: Uri) {
        val ctx = getApplication<Application>()
        var name = "image"
        var size = 0L
        ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) }
                c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }?.let { size = c.getLong(it) }
            }
        }
        _state.value = _state.value.copy(imageName = name, imageSize = size, imageUri = uri, message = null, imagePartitions = null)

        // Detect partitions, ISO, and WIM in background
        viewModelScope.launch {
            val partInfo = withContext(Dispatchers.IO) {
                try { ctx.contentResolver.openInputStream(uri)?.use { PartitionDetector.detect(it) } } catch (e: Exception) { null }
            }
            val isoInfo = withContext(Dispatchers.IO) {
                if (name.endsWith(".iso", ignoreCase = true)) {
                    try { ctx.contentResolver.openInputStream(uri)?.use { IsoExtractor.detect(it) } } catch (e: Exception) { null }
                } else null
            }
            val wimInfo = withContext(Dispatchers.IO) {
                if (name.endsWith(".wim", ignoreCase = true)) {
                    try { ctx.contentResolver.openInputStream(uri)?.use { WimHandler.detect(it) } } catch (e: Exception) { null }
                } else null
            }
            _state.value = _state.value.copy(imagePartitions = partInfo, isoInfo = isoInfo, wimInfo = wimInfo)
        }
    }

    fun refresh() {
        val ctx = getApplication<Application>()
        val um = ctx.getSystemService(Context.USB_SERVICE) as UsbManager
        val devs = UsbMassStorageDevice.getMassStorageDevices(ctx)
        val entries = devs.map { UsbEntry(it, it.usbDevice.productName ?: "USB ${it.usbDevice.deviceName}") }
        entries.forEach { e ->
            if (!um.hasPermission(e.msd.usbDevice)) {
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val pi = PendingIntent.getBroadcast(ctx, 0, Intent(action).setPackage(ctx.packageName), flags)
                um.requestPermission(e.msd.usbDevice, pi)
            }
        }
        _state.value = _state.value.copy(targets = entries, selected = if (entries.isEmpty()) -1 else _state.value.selected.coerceAtLeast(0))
    }

    fun selectBackend(backend: String) {
        _state.value = _state.value.copy(backend = backend)
    }

    fun select(index: Int) {
        _state.value = _state.value.copy(selected = index)

        // Deteksi format target
        val target = _state.value.targets.getOrNull(index)
        val imageSize = _state.value.imageSize
        if (target != null && imageSize != null) {
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    val device = when (_state.value.backend) {
                        "root" -> id.licikhelper.root.RootBlockDevice.listDevices().getOrNull(index)
                        else -> {
                            val msd = UsbMassStorageDevice.getMassStorageDevices(getApplication()).getOrNull(index)
                            msd?.let { UsbBlockDevice.open(it, getApplication()) }
                        }
                    }

                    val (formatType, removable, warning) = device?.use { dev ->
                        val format = FormatDetector.detect(dev)
                        val warn = when {
                            format.type == "FAT32" && format.maxFileSize != null && imageSize > format.maxFileSize ->
                                "Target berformat FAT32 (batas 4GB). Image ${imageSize / 1024 / 1024 / 1024}GB tidak akan muat."
                            format.type == "unknown" ->
                                "Format target tidak dikenali. Lanjutkan dengan hati-hati."
                            else -> null
                        }
                        Triple(format.type, dev.isRemovable, warn)
                    } ?: Triple(null, null, null)

                    _state.value = _state.value.copy(
                        targetFormat = formatType,
                        targetRemovable = removable,
                        formatWarning = warning
                    )
                } catch (e: Exception) {
                    // Ignore format detection error
                }
            }
        } else {
            _state.value = _state.value.copy(formatWarning = null)
        }
    }

    fun refreshRoot() {
        viewModelScope.launch {
            val available = withContext(Dispatchers.IO) {
                try {
                    id.licikhelper.root.RootBlockDevice.isRootAvailable()
                } catch (e: Exception) {
                    false
                }
            }
            _state.value = _state.value.copy(rootAvailable = available)
        }
    }
    fun askConfirm() { _state.value = _state.value.copy(confirming = true) }
    fun cancelConfirm() { _state.value = _state.value.copy(confirming = false) }
    fun cancelWrite() {
        val ctx = getApplication<Application>()
        ctx.startService(Intent(ctx, WriteService::class.java).setAction(WriteService.ACTION_CANCEL_WRITE))
    }

    fun shareLogs() {
        val ctx = getApplication<Application>()
        val logs = LogWriter(ctx).getAllLogs()
        if (logs.isEmpty()) {
            _state.value = _state.value.copy(message = "Belum ada log.")
            return
        }

        val latestLog = logs.maxByOrNull { it.lastModified() } ?: return
        val content = latestLog.readText()
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "LiCik-Helper Log - ${latestLog.name}")
            putExtra(Intent.EXTRA_TEXT, content)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(Intent.createChooser(shareIntent, "Bagikan log").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun toggleLog() {
        val expanded = !_state.value.logExpanded
        _state.value = _state.value.copy(logExpanded = expanded)
        if (expanded) {
            viewModelScope.launch(Dispatchers.IO) {
                val ctx = getApplication<Application>()
                val logs = LogWriter(ctx).getAllLogs()
                val content = if (logs.isEmpty()) {
                    "Belum ada log."
                } else {
                    logs.sortedByDescending { it.lastModified() }
                        .take(1)
                        .joinToString("\n\n") { it.readText() }
                }
                withContext(Dispatchers.Main) {
                    _state.value = _state.value.copy(logContent = content)
                }
            }
        }
    }

    fun startWrite() {
        val st = _state.value
        val uri = st.imageUri ?: return
        val size = st.imageSize ?: 0L
        val name = st.imageName ?: "image"
        val idx = st.selected
        if (idx < 0 || idx >= st.targets.size) return

        _state.value = st.copy(confirming = false, busy = true, message = null, progress = null)

        val ctx = getApplication<Application>()
        val intent = Intent(ctx, WriteService::class.java).apply {
            action = WriteService.ACTION_START_WRITE
            putExtra(WriteService.EXTRA_IMAGE_URI, uri)
            putExtra(WriteService.EXTRA_IMAGE_SIZE, size)
            putExtra(WriteService.EXTRA_IMAGE_NAME, name)
            putExtra(WriteService.EXTRA_DEVICE_INDEX, idx)
            putExtra(WriteService.EXTRA_BACKEND, st.backend)
        }
        ContextCompat.startForegroundService(ctx, intent)
    }

    override fun onCleared() {
        val app = getApplication<Application>()
        app.unregisterReceiver(usbReceiver)
        app.unregisterReceiver(writeReceiver)
    }
}
