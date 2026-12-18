package id.licikhelper.usb

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import id.licikhelper.core.BlockDevice
import me.jahnen.libaums.core.UsbMassStorageDevice
import me.jahnen.libaums.core.driver.BlockDeviceDriver
import me.jahnen.libaums.core.driver.BlockDeviceDriverFactory
import me.jahnen.libaums.core.usb.UsbCommunication
import me.jahnen.libaums.core.usb.UsbCommunicationFactory
import java.nio.ByteBuffer

/**
 * Backend non-root: USB mass storage lewat libaums (flashdisk atau SD di card reader OTG).
 */
class UsbBlockDevice private constructor(
    private val msd: UsbMassStorageDevice,
    private val driver: BlockDeviceDriver,
    private val communication: UsbCommunication,
    usb: UsbDevice,
) : BlockDevice {
    override val id: String = "usb:${usb.vendorId}:${usb.productId}:${usb.deviceName}"
    override val displayName: String = usb.productName ?: "USB ${usb.vendorId}:${usb.productId}"
    override val blockSize: Int = driver.blockSize
    override val sizeBytes: Long = driver.blocks * driver.blockSize
    override val isRemovable: Boolean = true

    override fun read(offset: Long, buffer: ByteArray, length: Int) {
        require(offset % blockSize == 0L && length % blockSize == 0) { "offset/length harus kelipatan blockSize" }
        driver.read(offset / blockSize, ByteBuffer.wrap(buffer, 0, length))
    }

    override fun write(offset: Long, buffer: ByteArray, length: Int) {
        require(offset % blockSize == 0L && length % blockSize == 0) { "offset/length harus kelipatan blockSize" }
        driver.write(offset / blockSize, ByteBuffer.wrap(buffer, 0, length))
    }

    override fun close() {
        try {
            driver.close()
            communication.close()
        } catch (e: Exception) {
            android.util.Log.w("UsbBlockDevice", "close error", e)
        }
        msd.close()
    }

    companion object {
        /** Blocking: panggil dari Dispatchers.IO. */
        fun open(msd: UsbMassStorageDevice, context: Context): UsbBlockDevice {
            val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
            val usbDevice = msd.usbDevice

            if (!usbManager.hasPermission(usbDevice)) {
                throw IllegalStateException("USB permission tidak dimiliki")
            }

            // Cari interface mass storage (class=8, subclass=6, protocol=80)
            var usbInterface: android.hardware.usb.UsbInterface? = null
            var outEndpoint: android.hardware.usb.UsbEndpoint? = null
            var inEndpoint: android.hardware.usb.UsbEndpoint? = null

            for (i in 0 until usbDevice.interfaceCount) {
                val iface = usbDevice.getInterface(i)
                if (iface.interfaceClass == 8 && iface.interfaceSubclass == 6 && iface.interfaceProtocol == 80) {
                    usbInterface = iface
                    for (j in 0 until iface.endpointCount) {
                        val ep = iface.getEndpoint(j)
                        if (ep.type == 2) { // BULK
                            if (ep.direction == 0) outEndpoint = ep else inEndpoint = ep
                        }
                    }
                    break
                }
            }

            if (usbInterface == null || outEndpoint == null || inEndpoint == null) {
                throw IllegalStateException("Interface mass storage tidak ditemukan")
            }

            // Create communication
            val communication = UsbCommunicationFactory.createUsbCommunication(
                usbManager, usbDevice, usbInterface, outEndpoint, inEndpoint
            )

            // Create driver (LUN 0)
            val driver = BlockDeviceDriverFactory.createBlockDevice(communication, 0.toByte())
            driver.init()

            return UsbBlockDevice(msd, driver, communication, usbDevice)
        }
    }
}
