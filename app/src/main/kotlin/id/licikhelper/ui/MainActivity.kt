package id.licikhelper.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import id.licikhelper.core.Phase

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Request notification permission for Android 13+ (API 33+)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 999)
        }

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) { Screen(vm) }
            }
        }
    }
}

@Composable
private fun Screen(vm: MainViewModel) {
    val s by vm.state.collectAsState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.pickImage(uri)
    }
    val ready = s.imageName != null && s.selected >= 0 && !s.busy

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).safeDrawingPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("LiCik-Helper", style = MaterialTheme.typography.headlineMedium)

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("0. Backend", style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("usb" to "USB OTG", "root" to "Root").forEach { (key, label) ->
                        OutlinedButton(
                            onClick = { vm.selectBackend(key) },
                            modifier = Modifier.weight(1f),
                            colors = if (s.backend == key) ButtonDefaults.buttonColors() else ButtonDefaults.outlinedButtonColors()
                        ) { Text(label) }
                    }
                }
                if (s.backend == "root") {
                    Text(
                        if (s.rootAvailable) "✓ Root tersedia" else "✗ Root tidak tersedia (perlu Shizuku/su)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("1. Image", style = MaterialTheme.typography.titleMedium)
                Text(s.imageName?.let { "$it (${s.imageSize?.let(::fmt) ?: "?"})" } ?: "Belum dipilih")
                if (s.imageName != null) {
                    s.imagePartitions?.let { info ->
                        Text("Skema: ${info.type}", style = MaterialTheme.typography.labelMedium)
                        if (info.partitions.isNotEmpty()) {
                            Text("Partisi:", style = MaterialTheme.typography.labelSmall)
                            info.partitions.take(4).forEach { p ->
                                Text("  #${p.index}: ${p.label ?: p.type} (${p.sizeLBA * 512 / 1024 / 1024} MB)", style = MaterialTheme.typography.bodySmall)
                            }
                        } else {
                            Text("Tidak ada partisi terdeteksi", style = MaterialTheme.typography.labelSmall)
                        }
                    } ?: Text("Mendeteksi partisi...", style = MaterialTheme.typography.labelSmall)
                }
                s.isoInfo?.let { iso ->
                    Text("ISO: ${iso.label ?: "Tanpa label"}", style = MaterialTheme.typography.labelMedium)
                    if (iso.isHybrid) Text("✓ Hybrid ISO (MBR + ISO9660)", style = MaterialTheme.typography.labelSmall)
                    if (iso.bootable) Text("✓ Bootable", style = MaterialTheme.typography.labelSmall)
                }
                s.wimInfo?.let { wim ->
                    if (wim.isWim) {
                        Text("Windows Image (WIM)", style = MaterialTheme.typography.labelMedium)
                        wim.sizeBytes?.let { sz ->
                            Text("Ukuran: ${sz / 1024 / 1024 / 1024} GB", style = MaterialTheme.typography.labelSmall)
                        }
                        if (wim.needsSplit) Text("⚠️ Perlu split (>4GB)", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Button(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !s.busy) { Text("Pilih image") }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("2. Target", style = MaterialTheme.typography.titleMedium)
                if (s.targets.isEmpty()) Text("Tidak ada perangkat USB. Sambungkan lewat kabel OTG.")
                s.targets.forEachIndexed { i, t ->
                    Row(Modifier.fillMaxWidth().selectable(selected = i == s.selected, onClick = { vm.select(i) })) {
                        RadioButton(selected = i == s.selected, onClick = { vm.select(i) })
                        Text(t.label, Modifier.padding(top = 12.dp))
                    }
                }
                s.targetFormat?.let { fmt ->
                    Text("Format: $fmt", style = MaterialTheme.typography.labelMedium)
                }
                s.targetRemovable?.let { rem ->
                    Text(if (rem) "✓ Removable" else "✗ Internal storage (tidak aman)", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(onClick = vm::refresh, enabled = !s.busy) { Text("Deteksi ulang") }
            }
        }

        s.formatWarning?.let { warning ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("⚠️ Peringatan", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                    Text(warning, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("3. Tulis", style = MaterialTheme.typography.titleMedium)
                val p = s.progress
                if (p != null) {
                    val frac = p.totalBytes?.let { if (it > 0) p.doneBytes.toFloat() / it else 0f }
                    if (frac != null) LinearProgressIndicator(progress = { frac }, Modifier.fillMaxWidth())
                    else LinearProgressIndicator(Modifier.fillMaxWidth())
                    val tahap = when (p.phase) { Phase.WRITING -> "Menulis"; Phase.VERIFYING -> "Verifikasi"; Phase.DONE -> "Selesai" }
                    Text("$tahap: ${fmt(p.doneBytes)} @ ${fmt(p.bytesPerSecond)}/s")
                }
                s.message?.let { Text(it) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = vm::askConfirm,
                        enabled = ready
                    ) {
                        Text("Tulis")
                    }
                    if (s.busy) OutlinedButton(onClick = vm::cancelWrite) { Text("Batal") }
                    OutlinedButton(onClick = vm::shareLogs) { Text("Bagikan log") }
                }
            }
        }

        // Log section (expandable)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                OutlinedButton(
                    onClick = vm::toggleLog,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (s.logExpanded) "▼ Sembunyikan log" else "▶ Tampilkan log")
                }
                if (s.logExpanded) {
                    Spacer(Modifier.height(8.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = 300.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        ) {
                            Text(
                                s.logContent,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (s.confirming) {
        val t = s.targets.getOrNull(s.selected)?.label
        AlertDialog(
            onDismissRequest = vm::cancelConfirm,
            title = { Text("Hapus semua data?") },
            text = { Text("Semua data di \"$t\" akan hilang dan ditimpa oleh ${s.imageName}.") },
            confirmButton = { TextButton(onClick = vm::startWrite) { Text("Tulis sekarang") } },
            dismissButton = { TextButton(onClick = vm::cancelConfirm) { Text("Batal") } },
        )
    }
}

private fun fmt(b: Long): String = when {
    b >= 1L shl 30 -> "%.2f GiB".format(b / (1L shl 30).toDouble())
    b >= 1L shl 20 -> "%.1f MiB".format(b / (1L shl 20).toDouble())
    b >= 1L shl 10 -> "%.1f KiB".format(b / 1024.0)
    else -> "$b B"
}
