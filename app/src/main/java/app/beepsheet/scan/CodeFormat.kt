package app.beepsheet.scan

import zxingcpp.BarcodeReader.Format

/** Formats the app reads, in the order shown in settings. */
enum class CodeFormat(val zx: Format, val label: String, val is2D: Boolean) {
    QR(Format.QR_CODE, "QR Code", true),
    MICRO_QR(Format.MICRO_QR_CODE, "Micro QR", true),
    RMQR(Format.RMQR_CODE, "rMQR", true),
    DATA_MATRIX(Format.DATA_MATRIX, "Data Matrix", true),
    AZTEC(Format.AZTEC, "Aztec", true),
    PDF417(Format.PDF_417, "PDF417", true),
    EAN_8(Format.EAN_8, "EAN-8", false),
    EAN_13(Format.EAN_13, "EAN-13", false),
    UPC_A(Format.UPC_A, "UPC-A", false),
    UPC_E(Format.UPC_E, "UPC-E", false),
    CODE_128(Format.CODE_128, "Code 128", false),
    CODE_39(Format.CODE_39, "Code 39", false),
    CODE_93(Format.CODE_93, "Code 93", false),
    ITF(Format.ITF, "ITF", false),
    CODABAR(Format.CODABAR, "Codabar", false);

    companion object {
        fun enabled(disabled: Set<String>): Set<Format> =
            entries.filter { it.name !in disabled }.map { it.zx }.toSet()

        fun label(format: Format): String = entries.firstOrNull { it.zx == format }?.label ?: format.name
    }
}
