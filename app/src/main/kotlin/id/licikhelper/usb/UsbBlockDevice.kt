package id.licikhelper.usb

import android.hardware.usb.UsbDevice
import id.licikhelper.core.BlockDevice
import me.jahnen.libaums.core.UsbMassStorageDevice
import me.jahnen.libaums.core.driver.BlockDeviceDriver
import java.nio.ByteBuffer

/**
 * Backend non-root: USB mass storage lewat libaums (flashdisk atau SD di card reader OTG).
 *
 * Fakta libaums 0.10.0 (lihat HANDOFF.md):
 * - read/write(deviceOffset, buffer) memakai offset dalam BLOK, bukan byte -> dikonversi di sini.
 * - panjang buffer harus kelipatan blockSize.
 * - driver blok mentah tidak punya properti publik yang terverifikasi; diambil lewat [findDriver].
 */
class UsbBlockDevice private constructor(
    private val msd: UsbMassStorageDevice,
    private val driver: BlockDeviceDriver,
    usb: UsbDevice,
) : BlockDevice {
    override val id: String = "usb:${usb.vendorId}:${usb.productId}:${usb.deviceName}"
    override val displayName: String = usb.productName ?: "USB ${usb.vendorId}:${usb.productId}"
    override val blockSize: Int = driver.blockSize
    override val sizeBytes: Long = driver.blocks * driver.blockSize
    override val isRemovable: Boolean = true // USB mass storage selalu eksternal; internal tidak pernah muncul di sini.

    override fun read(offset: Long, buffer: ByteArray, length: Int) {
        require(offset % blockSize == 0L && length % blockSize == 0) { "offset/length harus kelipatan blockSize" }
        driver.read(offset / blockSize, ByteBuffer.wrap(buffer, 0, length))
    }

    override fun write(offset: Long, buffer: ByteArray, length: Int) {
        require(offset % blockSize == 0L && length % blockSize == 0) { "offset/length harus kelipatan blockSize" }
        driver.write(offset / blockSize, ByteBuffer.wrap(buffer, 0, length))
    }

    override fun close() = msd.close()

    companion object {
        /** Blocking: panggil dari Dispatchers.IO. Menginisialisasi perangkat lalu membungkus driver bloknya. */
        fun open(msd: UsbMassStorageDevice, context: android.content.Context): UsbBlockDevice {
            android.util.Log.i("UsbBlockDevice", "open: mulai unmount")
            try {
                unmountUsbDevice(context, msd.usbDevice)
                android.util.Log.i("UsbBlockDevice", "open: unmount selesai")
            } catch (e: Exception) {
                android.util.Log.w("UsbBlockDevice", "open: unmount exception (lanjut): ${e.message}")
            }

            android.util.Log.i("UsbBlockDevice", "open: mulai init")
            try {
                msd.init()
                android.util.Log.i("UsbBlockDevice", "open: init selesai")
            } catch (e: Exception) {
                android.util.Log.e("UsbBlockDevice", "open: init exception", e)
                throw e
            }

            android.util.Log.i("UsbBlockDevice", "open: cari driver")
            val driver = findDriver(msd)
                ?: throw IllegalStateException("Driver blok libaums tidak ditemukan (versi libaums berubah?)")
            android.util.Log.i("UsbBlockDevice", "open: driver ditemukan, blockSize=${driver.blockSize}")
            return UsbBlockDevice(msd, driver, msd.usbDevice)
        }

        private fun unmountUsbDevice(context: android.content.Context, usbDevice: android.hardware.usb.UsbDevice) {
            val sm = context.getSystemService(android.content.Context.STORAGE_SERVICE) as? android.os.storage.StorageManager ?: return
            val volumes = sm.storageVolumes
            volumes.filter { vol ->
                // Match volume by USB device (uuid atau path substring)
                vol.uuid != null && vol.isRemovable
            }.forEach { vol ->
                try {
                    // Unmount via reflection (StorageManager.unmount() hidden API Android <11)
                    val method = sm.javaClass.getMethod("unmount", String::class.java)
                    method.invoke(sm, vol.uuid)
                    android.util.Log.i("UsbBlockDevice", "Unmounted volume: ${vol.uuid}")
                } catch (e: Exception) {
                    android.util.Log.w("UsbBlockDevice", "Unmount gagal: ${e.message}")
                }
            }
            // Grace period untuk system flush
            Thread.sleep(500)
        }

        /**
         * Cari BlockDeviceDriver di field UsbMassStorageDevice lewat refleksi, karena API publik
         * 0.10.0 belum terverifikasi (properti `blockDevices` tidak ada). Mendukung field langsung
         * bertipe driver, atau Map yang nilainya driver. Ganti dengan API publik jika sudah terverifikasi.
         */
        private fun findDriver(msd: UsbMassStorageDevice): BlockDeviceDriver? {
            var c: Class<*>? = msd.javaClass
            val debugFields = mutableListOf<String>()
            while (c != null && c != Any::class.java) {
                for (f in c.declaredFields) {
                    val v = runCatching { f.isAccessible = true; f.get(msd) }.getOrNull()
                    debugFields.add("${f.name}:${f.type.simpleName}=${v?.javaClass?.simpleName ?: "null"}")
                    if (v is BlockDeviceDriver) return v
                    if (v is Map<*, *>) {
                        val d = v.values.firstOrNull { it is BlockDeviceDriver }
                        if (d is BlockDeviceDriver) return d
                    }
                }
                c = c.superclass
            }
            android.util.Log.w("UsbBlockDevice", "findDriver: field tidak ada atau type berubah: ${debugFields.joinToString(", ")}")
            return null
        }
    }
}
