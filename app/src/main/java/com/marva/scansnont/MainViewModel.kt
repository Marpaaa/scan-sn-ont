package com.marva.scansnont

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.marva.scansnont.data.AppDatabase
import com.marva.scansnont.data.ScanDao
import com.marva.scansnont.data.ScanItem
import com.marva.scansnont.data.ScanSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Hasil percobaan menyimpan satu SN. */
enum class HasilScan {
    /** SN baru, berhasil disimpan. */
    DITAMBAH,

    /** SN sudah ada di sesi ini (perbandingan case-insensitive). */
    DUPLIKAT,

    /** SN kosong setelah di-trim; tidak disimpan. */
    KOSONG
}

/**
 * ViewModel + akses data (DAO Room) untuk seluruh aplikasi.
 *
 * - [semuaSesi]: riwayat sesi, terbaru di atas.
 * - [jumlahScanPerSesi]: jumlah SN tiap sesi, untuk ditampilkan di Beranda.
 * - [sesiAktif]: sesi yang sedang dibuka (dipilih di Beranda/Detail,
 *   atau sesi yang baru dibuat). Null bila tidak ada sesi yang dipilih.
 * - [scanAktif]: daftar SN sesi aktif, terbaru di atas.
 *
 * Notifikasi "Terscan" (banner hijau + beep + getar) ditampilkan oleh
 * MainActivity berdasarkan nilai kembalian [tambahScan]: bila hasilnya
 * [HasilScan.DITAMBAH] tampilkan "Terscan & tersimpan!", bila
 * [HasilScan.DUPLIKAT] tampilkan banner kuning "SN ini sudah terscan".
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val dao: ScanDao = AppDatabase.getInstance(application).scanDao()

    /** Id sesi yang sedang dibuka/dipindai. */
    private val sesiAktifId = MutableStateFlow<Long?>(null)

    val semuaSesi: StateFlow<List<ScanSession>> = dao.getAllSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sesiAktif: StateFlow<ScanSession?> = sesiAktifId
        .flatMapLatest { id ->
            if (id == null) flowOf(null) else dao.getSessionById(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val scanAktif: StateFlow<List<ScanItem>> = sesiAktifId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else dao.getScansBySession(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Jumlah SN per sesi, dihitung ulang setiap kali daftar sesi berubah.
     * Dipakai Beranda untuk menampilkan "N SN" di tiap kartu sesi.
     */
    val jumlahScanPerSesi: StateFlow<Map<Long, Int>> = semuaSesi
        .flatMapLatest { daftar ->
            if (daftar.isEmpty()) {
                flowOf(emptyMap())
            } else {
                combine(
                    daftar.map { sesi ->
                        dao.getScansBySession(sesi.id)
                    }
                ) { daftarScan ->
                    daftar.mapIndexed { posisi, sesi ->
                        sesi.id to daftarScan[posisi].size
                    }.toMap()
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /** Pilih sesi untuk dibuka (Detail / Scanner). Null = tidak ada yang dipilih. */
    fun pilihSesi(id: Long?) {
        sesiAktifId.value = id
    }

    /**
     * Mulai sesi baru, lalu panggil [onCreated] dengan id sesi yang baru.
     * Nama kosong otomatis menjadi "Sesi <tanggal>".
     */
    fun mulaiSesi(nama: String, catatan: String, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val namaAkhir = nama.trim().ifBlank {
                "Sesi " + java.text.SimpleDateFormat(
                    "dd/MM/yyyy HH:mm",
                    java.util.Locale("id", "ID")
                ).format(java.util.Date())
            }
            val id = dao.insertSession(
                ScanSession(
                    nama = namaAkhir,
                    catatan = catatan.trim(),
                    mulaiPada = System.currentTimeMillis(),
                    selesaiPada = null,
                    selesai = false
                )
            )
            sesiAktifId.value = id
            onCreated(id)
        }
    }

    /**
     * Cek apakah SN sudah ada di sesi aktif (tanpa menyimpan).
     * Dipakai scanner: bila duplikat, langsung tampilkan banner —
     * tidak perlu dialog konfirmasi.
     */
    suspend fun cekDuplikat(snMentah: String): Boolean {
        val sesiId = sesiAktifId.value ?: return false
        val sn = snMentah.trim()
        if (sn.isEmpty()) return false
        return dao.countDuplicate(sesiId, sn) > 0
    }

    /**
     * Tambah satu SN ke sesi aktif.
     * SN di-trim dan dibandingkan case-insensitive dengan SN yang
     * sudah ada di sesi yang sama; duplikat ditolak (tidak disimpan).
     * Mengembalikan [HasilScan] supaya UI bisa menampilkan banner
     * yang tepat ("Terscan & tersimpan!" atau "SN ini sudah terscan").
     */
    suspend fun tambahScan(snMentah: String): HasilScan {
        val sesiId = sesiAktifId.value ?: return HasilScan.KOSONG
        val sn = snMentah.trim()
        if (sn.isEmpty()) return HasilScan.KOSONG
        if (dao.countDuplicate(sesiId, sn) > 0) return HasilScan.DUPLIKAT
        dao.insertScan(
            ScanItem(
                sessionId = sesiId,
                sn = sn,
                waktuScan = System.currentTimeMillis()
            )
        )
        return HasilScan.DITAMBAH
    }

    /** Akhiri sesi aktif: tandai selesai dan catat waktu selesainya. */
    fun akhiriSesi() {
        viewModelScope.launch {
            val sesi = sesiAktif.value ?: return@launch
            if (!sesi.selesai) {
                dao.updateSession(
                    sesi.copy(
                        selesai = true,
                        selesaiPada = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    /** Buka lagi sesi yang sudah selesai untuk lanjut scan. */
    fun lanjutkanSesi(id: Long) {
        viewModelScope.launch {
            val sesi = dao.getSessionByIdOnce(id) ?: return@launch
            if (sesi.selesai) {
                dao.updateSession(sesi.copy(selesai = false, selesaiPada = null))
            }
            sesiAktifId.value = id
        }
    }

    /** Hapus satu SN dari sesi. */
    fun hapusScan(item: ScanItem) {
        viewModelScope.launch { dao.deleteScan(item) }
    }

    /** Hapus satu sesi beserta seluruh SN di dalamnya (CASCADE). */
    fun hapusSesi(sesi: ScanSession) {
        viewModelScope.launch {
            dao.deleteSession(sesi)
            if (sesiAktifId.value == sesi.id) sesiAktifId.value = null
        }
    }

    /** Hapus banyak sesi sekaligus (untuk hapus massal di Riwayat Sesi). */
    fun hapusSesiBanyak(ids: List<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            dao.deleteSessionsByIds(ids)
            if (sesiAktifId.value in ids) sesiAktifId.value = null
        }
    }

    /** Daftar SN satu sesi, terlama ke terbaru (untuk export berurutan). */
    suspend fun getScansUntukExport(sessionId: Long): List<ScanItem> {
        return dao.getScansBySessionOnce(sessionId)
    }

    /**
     * Susun teks berisi daftar SN dari sesi-sesi terpilih, untuk dibagikan
     * lewat menu share bawaan Android (WhatsApp, email, catatan, dsb).
     *
     * Urutan mengikuti urutan sesi di riwayat; SN di dalam tiap sesi
     * diurutkan terlama ke terbaru agar sama dengan hasil export.
     */
    suspend fun teksShareSesi(ids: List<Long>): String {
        if (ids.isEmpty()) return ""
        val daftarSesi = semuaSesi.value.filter { it.id in ids }
        val formatTanggal = java.text.SimpleDateFormat(
            "dd/MM/yyyy HH:mm",
            java.util.Locale("id", "ID")
        )
        val hasil = StringBuilder()
        daftarSesi.forEachIndexed { posisi, sesi ->
            val scans = dao.getScansBySessionOnce(sesi.id)
            if (posisi > 0) hasil.append("\n\n")
            hasil.append("Sesi: ").append(sesi.nama).append('\n')
            hasil.append("Tanggal: ").append(formatTanggal.format(java.util.Date(sesi.mulaiPada))).append('\n')
            hasil.append("Jumlah: ").append(scans.size).append(" SN")
            if (scans.isEmpty()) {
                hasil.append("\n(belum ada SN)")
            } else {
                scans.forEachIndexed { nomor, item ->
                    hasil.append('\n').append(nomor + 1).append(". ").append(item.sn)
                }
            }
        }
        return hasil.toString()
    }
}
