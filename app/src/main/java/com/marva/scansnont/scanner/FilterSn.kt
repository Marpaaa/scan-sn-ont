package com.marva.scansnont.scanner

/**
 * Filter SN ala v2.5 (FilterSn.valid), dilonggarkan sedikit.
 *
 * Aturan v2.5 yang asli (didekompilasi dari APK): nilai harus cocok dengan
 * regex `^[A-Za-z0-9-]{6,24}$` DAN mengandung minimal satu huruf DAN satu angka.
 * Masalahnya: SN ONT asli Marva ada yang mengandung titik dan lebih panjang dari
 * 24 karakter (contoh: "00020101021126570011ID.DANA", 27 karakter) — di v2.5 SN
 * seperti itu DITOLAK diam-diam dan tidak pernah ke-scan.
 *
 * Di sini aturannya sama, kecuali titik diizinkan dan panjang maks 32 karakter,
 * supaya SN asli tetap lolos sementara barcode lain (mis. MAC address) tetap ditolak.
 */
object FilterSn {
    private val POLA = Regex("^[A-Za-z0-9.-]{6,32}$")

    fun valid(nilai: String): Boolean {
        val s = nilai.trim()
        if (!POLA.matches(s)) return false
        return s.any { it.isLetter() } && s.any { it.isDigit() }
    }
}
