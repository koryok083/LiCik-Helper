package id.licikhelper.usb

import android.hardware.usb.UsbDevice
import id.licikhelper.core.BlockDevice
import me.jahnen.libaums.core.driver.BlockDeviceDriver
import me.jahnen.libaums.core.UsbMassStorageDevice
import java.nio.ByteBuffer

/** Backend non-root: USB mass storage lewat libaums (flashdisk atau SD di card reader OTG). */
class UsbBlockDevice(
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
        driver.read(offset, ByteBuffer.wrap(buffer, 0, length))
    }

    override fun write(offset: Long, buffer: ByteArray, length: Int) {
        driver.write(offset, ByteBuffer.wrap(buffer, 0, length))
    }

    override fun close() = msd.close()
}
