package id.licikhelper.usb

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbManager
import id.licikhelper.core.BlockDevice
import me.jahnen.libaums.core.UsbMassStorageDevice
import me.jahnen.libaums.core.driver.BlockDeviceDriver
import me.jahnen.libaums.core.driver.BlockDeviceDriverFactory
import me.jahnen.libaums.core.usb.UsbCommunication
import me.jahnen.libaums.core.usb.UsbCommunicationFactory
import me.jahnen.libaums.libusbcommunication.LibusbCommunicationCreator
import java.nio.ByteBuffer

/**
 * Backend non-root: USB mass storage lewat libaums (flashdisk atau SD di card reader OTG).
 *
 * Implementasi mengikuti EtcherDroid:
 * - Langsung akses BlockDeviceDriver (tidak unmount dulu)
 * - LibUSB fallback untuk device yang driver Android gagal
 * - Multi-partition support (ambil partisi pertama)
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
        if (::communication.isInitialized) {
            try {
                communication.close()
            } catch (e: Exception) {
                android.util.Log.w("UsbBlockDevice", "Failed to close USB communication", e)
            }
        }
        msd.close()
    }

    private lateinit var communication: UsbCommunication

    companion object {
        init {
            // Setup LibUSB fallback
            UsbCommunicationFactory.apply {
                registerCommunication(LibusbCommunicationCreator())
                underlyingUsbCommunication = UsbCommunicationFactory.UnderlyingUsbCommunication.OTHER
            }
        }

        /** Blocking: panggil dari Dispatchers.IO. */
        fun open(msd: UsbMassStorageDevice, context: Context): UsbBlockDevice {
            android.util.Log.i("UsbBlockDevice", "open: setup device via UsbCommunicationFactory")

            val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
            val usbDevice = msd.usbDevice

            if (!usbManager.hasPermission(usbDevice)) {
                throw IllegalStateException("USB permission tidak dimiliki")
            }

            // Dapatkan interface dan endpoint
            val interfaceCount = usbDevice.interfaceCount
            var interfaceIndex = -1
            var outEndpointIndex = -1
            var inEndpointIndex = -1

            for (i in 0 until interfaceCount) {
                val usbInterface = usbDevice.getInterface(i)
                if (usbInterface.interfaceClass == 8 &&
                    usbInterface.interfaceSubclass == 6 &&
                    usbInterface.interfaceProtocol == 80) {
                    interfaceIndex = i
                    for (j in 0 until usbInterface.endpointCount) {
                        val endpoint = usbInterface.getEndpoint(j)
                        if (endpoint.type == 3) { // BULK
                            if (endpoint.direction == 1) { // OUT
                                outEndpointIndex = j
                            } else {
                                inEndpointIndex = j
                            }
                        }
                    }
                }
            }

            if (interfaceIndex < 0) {
                throw IllegalStateException("Tidak menemukan USB interface mass storage")
            }

            val usbInterface = usbDevice.getInterface(interfaceIndex)
            val outEndpoint = usbInterface.getEndpoint(outEndpointIndex)
            val inEndpoint = usbInterface.getEndpoint(inEndpointIndex)

            // Create USB communication
            communication = UsbCommunicationFactory.createUsbCommunication(
                usbManager, usbDevice, usbInterface, outEndpoint, inEndpoint
            )

            android.util.Log.i("UsbBlockDevice", "open: communication created")

            // Get max LUN
            val maxLun = ByteArray(1)
            communication.controlTransfer(161, 254, 0, usbInterface.id, maxLun, 1)
            android.util.Log.i("UsbBlockDevice", "open: max LUN = ${maxLun[0].toInt()}")

            // Get BlockDeviceDriver untuk partisi pertama (LUN 0)
            val driver = BlockDeviceDriverFactory.createBlockDevice(communication, lun = 0.toByte())
            try {
                driver.init()
            } catch (e: Exception) {
                android.util.Log.e("UsbBlockDevice", "open: driver init failed", e)
                throw IllegalStateException("Failed to initialize block device: ${e.message}", e)
            }

            android.util.Log.i("UsbBlockDevice", "open: driver initialized, blockSize=${driver.blockSize}, blocks=${driver.blocks}")

            return UsbBlockDevice(msd, driver, usbDevice)
        }
    }
}
