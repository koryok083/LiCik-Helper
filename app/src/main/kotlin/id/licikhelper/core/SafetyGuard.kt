package id.licikhelper.core

class SafetyException(message: String) : Exception(message)

/** Pagar keselamatan: dipanggil sebelum menulis, dan sekali lagi tepat sebelum byte pertama. */
object SafetyGuard {
    fun check(target: BlockDevice, imageSize: Long?) {
        if (!target.isRemovable) throw SafetyException("Target bukan media removable; penulisan diblokir.")
        if (target.sizeBytes <= 0L) throw SafetyException("Kapasitas target tidak valid.")
        if (target.blockSize <= 0) throw SafetyException("Ukuran blok target tidak valid.")
        if (imageSize != null && imageSize > target.sizeBytes) {
            throw SafetyException("Image ($imageSize B) lebih besar dari target (${target.sizeBytes} B).")
        }
    }

    /** Pastikan identitas dan kapasitas target tidak berubah sejak pengguna mengonfirmasi. */
    fun recheck(target: BlockDevice, confirmedId: String, confirmedSize: Long) {
        if (target.id != confirmedId || target.sizeBytes != confirmedSize) {
            throw SafetyException("Target berubah sejak dikonfirmasi; penulisan dibatalkan.")
        }
    }
}
