package com.marva.scansnont.scanner

import android.annotation.SuppressLint
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage

/**
 * Analyzer CameraX yang membaca barcode dengan ML Kit — diselaraskan dengan v2.5.
 *
 * - Memakai semua format barcode (FORMAT_ALL_FORMATS) supaya barcode
 *   SN ONT apa pun — Code 128, Code 39, QR, dan lain-lain — terbaca.
 * - Hanya barcode yang pusatnya di DALAM kotak bidik yang diterima
 *   ("Hanya barcode di dalam kotak yang terbaca" — bantuan v2.5).
 *   Zona kotak mengikuti ukuran kotak yang tampil di layar lewat
 *   [kotakWFrac]/[kotakHFrac] (fraksi lebar/tinggi preview), bukan lagi
 *   0.78 x 0.20 yang paten dan tidak mengikuti kotak yang diatur pengguna.
 * - Nilai barcode harus lolos [FilterSn.valid] (aturan v2.5, dilonggarkan:
 *   titik diizinkan, maks 32 karakter) supaya barcode lain yang kebetulan
 *   masuk kotak (mis. MAC address) tidak ikut tersimpan sebagai SN.
 * - Dari semua kandidat di dalam kotak, dipilih yang PALING TENGAH
 *   (jarak pusatnya ke pusat layar paling kecil). Dengan begini
 *   pengguna menentukan sendiri barcode mana yang discan dengan
 *   mengarahkannya ke tengah kotak.
 * - [imageProxy] selalu ditutup di addOnCompleteListener, baik
 *   berhasil maupun gagal, supaya aliran frame CameraX tidak macet.
 */
class BarcodeAnalyzer(
    private val onBarcode: (String) -> Unit
) : ImageAnalysis.Analyzer {

    /** Fraksi lebar kotak bidik terhadap lebar preview (diatur dari MainActivity). */
    var kotakWFrac: Float = 0.78f

    /** Fraksi tinggi kotak bidik terhadap tinggi preview (diatur dari MainActivity). */
    var kotakHFrac: Float = 0.20f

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
                // boundingBox ML Kit memakai koordinat gambar yang sudah diputar
                // (sesuai tampilan portrait), jadi lebar/tinggi frame ikut rotasi.
                val rot = imageProxy.imageInfo.rotationDegrees
                val frameW = if (rot == 90 || rot == 270) imageProxy.height.toFloat() else imageProxy.width.toFloat()
                val frameH = if (rot == 90 || rot == 270) imageProxy.width.toFloat() else imageProxy.height.toFloat()

                // Area kotak bidik dalam koordinat frame (0..1).
                val kotakW = kotakWFrac * frameW
                val kotakH = kotakHFrac * frameH
                val kotakLeft = (frameW - kotakW) / 2f
                val kotakRight = kotakLeft + kotakW
                val kotakTop = (frameH - kotakH) / 2f
                val kotakBottom = kotakTop + kotakH

                val pusatX = frameW / 2f
                val pusatY = frameH / 2f

                val kandidat = barcodes
                    .mapNotNull { barcode ->
                        val nilai = (barcode.rawValue ?: barcode.displayValue)?.trim()
                        if (nilai.isNullOrBlank() || !FilterSn.valid(nilai)) null else barcode to nilai
                    }
                    .filter { (barcode, _) ->
                        val box = barcode.boundingBox ?: return@filter false
                        val cx = box.exactCenterX()
                        val cy = box.exactCenterY()
                        cx in kotakLeft..kotakRight && cy in kotakTop..kotakBottom
                    }
                    .minByOrNull { (barcode, _) ->
                        val box = barcode.boundingBox ?: return@minByOrNull Float.MAX_VALUE
                        val dx = box.exactCenterX() - pusatX
                        val dy = box.exactCenterY() - pusatY
                        dx * dx + dy * dy
                    }

                val value = kandidat?.second
                if (!value.isNullOrBlank()) {
                    onBarcode(value)
                }
            }
            .addOnCompleteListener {
                // Selalu tutup frame, apa pun hasilnya.
                imageProxy.close()
            }
    }
}
