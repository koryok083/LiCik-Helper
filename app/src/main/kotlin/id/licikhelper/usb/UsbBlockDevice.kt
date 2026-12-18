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
                android.util.Log.i("UsbBlockDevice", "open: unmount selesai, tunggu 2s")
                Thread.sleep(2000) // Grace period lebih lama untuk flush
            } catch (e: Exception) {
                android.util.Log.w("UsbBlockDevice", "open: unmount exception (lanjut): ${e.message}")
            }

            android.util.Log.i("UsbBlockDevice", "open: mulai init")
            var lastError: Exception? = null
            repeat(3) { attempt ->
                try {
                    msd.init()
                    android.util.Log.i("UsbBlockDevice", "open: init selesai (attempt ${attempt + 1})")
                    lastError = null
                    return@repeat
                } catch (e: Exception) {
                    lastError = e
                    android.util.Log.w("UsbBlockDevice", "open: init attempt ${attempt + 1} gagal: ${e.message}")
                    if (attempt < 2) Thread.sleep(1000)
                }
            }
            if (lastError != null) {
                android.util.Log.e("UsbBlockDevice", "open: init gagal setelah 3 retry", lastError)
                throw IllegalStateException("USB init gagal: ${lastError.message}. Cabut dan colok ulang USB.", lastError)
            }

            android.util.Log.i("UsbBlockDevice", "open: ambil partisi")
            val partitions = msd.partitions
            if (partitions.isEmpty()) {
                throw IllegalStateException("Tidak ada partisi (device kosong atau format tidak dikenal)")
            }

            val partition = partitions[0]
            val driver = getDriverFromPartition(partition)
                ?: throw IllegalStateException("Driver partisi tidak ditemukan")
            android.util.Log.i("UsbBlockDevice", "open: gunakan partisi 0, blockSize=${driver.blockSize}")
            return UsbBlockDevice(msd, driver, msd.usbDevice)
        }

        private fun getDriverFromPartition(partition: Any): BlockDeviceDriver? {
            var c: Class<*>? = partition.javaClass
            while (c != null && c != Any::class.java) {
                for (f in c.declaredFields) {
                    if (f.type == BlockDeviceDriver::class.java) {
                        f.isAccessible = true
                        return f.get(partition) as? BlockDeviceDriver
                    }
                }
                c = c.superclass
            }
            return null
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
    }
}
