package com.marva.scansnont.scanner

import android.annotation.SuppressLint
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage

/**
 * Analyzer CameraX yang membaca barcode dengan ML Kit.
 *
 * - Memakai semua format barcode (FORMAT_ALL_FORMATS) supaya barcode
 *   SN ONT apa pun — Code 128, Code 39, QR, dan lain-lain — terbaca.
 * - [onBarcode] dipanggil hanya untuk hasil pertama di tiap frame
 *   yang berhasil dibaca (rawValue diutamakan, displayValue sebagai
 *   cadangan). Frame yang tidak berisi barcode tidak memanggil apa pun.
 * - Jeda (cooldown) antar scan TIDAK diatur di sini, melainkan di
 *   MainActivity: setelah satu scan berhasil, scan berikutnya baru
 *   diproses setelah ~1500 ms, supaya barcode yang sama tidak
 *   terbaca berulang kali selama kamera masih mengarah ke sana.
 * - [imageProxy] selalu ditutup di addOnCompleteListener, baik
 *   berhasil maupun gagal, supaya aliran frame CameraX tidak macet.
 */
class BarcodeAnalyzer(
    private val onBarcode: (String) -> Unit
) : ImageAnalysis.Analyzer {

    private val scanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
    )

    @SuppressLint("UnsafeOptInUsageError")
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }
        val inputImage = InputImage.fromMediaImage(
            mediaImage,
            imageProxy.imageInfo.rotationDegrees
        )
        scanner.process(inputImage)
            .addOnSuccessListener { barcodes ->
                // Ambil hasil pertama saja di tiap frame.
                val value = barcodes.firstOrNull()?.rawValue
                    ?: barcodes.firstOrNull()?.displayValue
                if (!value.isNullOrBlank()) {
                    onBarcode(value.trim())
                }
            }
            .addOnCompleteListener {
                // Selalu tutup frame, apa pun hasilnya.
                imageProxy.close()
            }
    }
}
