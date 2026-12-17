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
import id.licikhelper.core.ImageSource
import id.licikhelper.core.ImageWriter
import id.licikhelper.core.Phase
import id.licikhelper.core.Progress
import id.licikhelper.usb.UsbBlockDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.jahnen.libaums.core.UsbMassStorageDevice

data class UsbEntry(val msd: UsbMassStorageDevice, val label: String)

data class UiState(
    val imageName: String? = null,
    val imageSize: Long? = null,
    val targets: List<UsbEntry> = emptyList(),
    val selected: Int = -1,
    val confirming: Boolean = false,
    val progress: Progress? = null,
    val message: String? = null,
    val busy: Boolean = false,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    private var source: ImageSource? = null
    private var job: Job? = null
    private val action = "id.licikhelper.USB_PERMISSION"

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { refresh() }
    }

    init {
        ContextCompat.registerReceiver(
            app, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        refresh()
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
        source = ImageSource(name, size) { ctx.contentResolver.openInputStream(uri)!! }
        _state.value = _state.value.copy(imageName = name, imageSize = source!!.sizeBytes ?: size, message = null)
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

    fun select(i: Int) { _state.value = _state.value.copy(selected = i) }
    fun askConfirm() { _state.value = _state.value.copy(confirming = true) }
    fun cancelConfirm() { _state.value = _state.value.copy(confirming = false) }
    fun cancelWrite() { job?.cancel() }

    fun startWrite() {
        val st = _state.value
        val src = source ?: return
        val entry = st.targets.getOrNull(st.selected) ?: return
        _state.value = st.copy(confirming = false, busy = true, message = null, progress = null)
        job = viewModelScope.launch {
            var dev: UsbBlockDevice? = null
            try {
                // I/O USB tidak boleh di thread utama.
                dev = withContext(Dispatchers.IO) {
                    entry.msd.init()
                    val driver = entry.msd.blockDevices[0] ?: error("Perangkat tidak punya blok data.")
                    UsbBlockDevice(entry.msd, driver, entry.msd.usbDevice)
                }
                ImageWriter().write(src, dev, dev.id, dev.sizeBytes)
                    .collect { p ->
                        _state.value = _state.value.copy(
                            progress = p,
                            busy = p.phase != Phase.DONE,
                            message = if (p.phase == Phase.DONE) "Berhasil. SHA-256: ${p.sha256}" else null,
                        )
                    }
            } catch (e: kotlinx.coroutines.CancellationException) {
                _state.value = _state.value.copy(busy = false, message = "Dibatalkan.")
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(busy = false, message = "Gagal: ${e.message}")
            } finally {
                withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { dev?.close() }
            }
        }
    }

    override fun onCleared() {
        getApplication<Application>().unregisterReceiver(receiver)
    }
}
