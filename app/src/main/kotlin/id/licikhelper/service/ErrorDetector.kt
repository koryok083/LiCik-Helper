package id.licikhelper.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.BatteryManager
import androidx.core.content.ContextCompat

object ErrorDetector {
    const val ACTION_USB_DISCONNECT = "id.licikhelper.action.USB_DISCONNECT"
    const val ACTION_BATTERY_LOW = "id.licikhelper.action.BATTERY_LOW"

    fun registerErrorDetector(ctx: Context, onError: (String) -> Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                when (intent.action) {
                    UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                        val device = intent.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)
                        onError("USB terputus: ${device?.productName ?: device?.deviceName ?: "unknown"}")
                    }
                    Intent.ACTION_BATTERY_LOW -> {
                        onError("Baterai lemah, penulisan dibatalkan")
                    }
                    Intent.ACTION_POWER_DISCONNECTED -> {
                        onError("Charger tercabut, baterai rendah")
                    }
                }
            }
        }

        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(Intent.ACTION_BATTERY_LOW)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }

        ContextCompat.registerReceiver(ctx, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    fun isBatteryLow(ctx: Context): Boolean {
        val intent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (scale > 0) (level * 100) / scale else -1
        return pct < 15
    }
}
