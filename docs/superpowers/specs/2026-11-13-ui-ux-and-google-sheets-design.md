# Design Document: Peningkatan UI/UX & Integrasi Google Sheets (Batch Sync)

**Tanggal:** 13 November 2026  
**Status:** Menunggu Persetujuan Operator  
**Lingkup:** Modifikasi non-breaking pada arsitektur existing (`scan-sn-ont`)

---

## 1. Latar Belakang & Tujuan (Intent & Why)
Aplikasi *Scan SN ONT* saat ini memiliki pondasi offline-first yang solid (CameraX + Room DB + Custom Excel Exporter). Untuk meningkatkan efisiensi dan kenyamanan kerja teknisi di lapangan:
- Tampilan antarmuka (UI/UX) diperbarui agar lebih modern, ergonomis, dan informatif saat dipakai di luar ruangan.
- Disediakan opsi integrasi langsung ke **Google Sheets** menggunakan Google Apps Script Webhook per sesi (batch), tanpa perlu memindahkan file Excel secara manual satu per satu.
- Arsitektur inti tetap dipertahankan 100%, tanpa penambahan library pihak ketiga yang membebani ukuran APK.

---

## 2. Sasaran & Batasan (Goals, Non-Goals, Anti-Goals)

### Goals
1. **Modernisasi UI/UX (Jetpack Compose + Material 3):**
   - **Beranda:** Floating Action Button (FAB) `+` untuk mulai sesi, kartu sesi dengan status chip (Hijau untuk "Selesai", Oranye untuk "Berjalan"), dan tata letak ringkas.
   - **Scanner:** Tombol Flashlight / Senter (Torch) on/off untuk scanning di tempat gelap (misal ODP / rak kabel), overlay frame bidik modern, dan floating counter transparan.
   - **Detail Sesi:** Penambahan kolom pencarian (*search bar*) untuk memfilter SN yang terscan, dan penambahan tombol aksi *"Kirim ke Google Sheets"*.
2. **Integrasi Google Sheets (Batch Sync):**
   - Menggunakan endpoint Webhook Google Apps Script (`doPost`).
   - Menyimpan URL webhook terakhir di `SharedPreferences` agar teknisi tidak perlu mengetik ulang setiap kali kirim.
   - Menampilkan status pengiriman (loading, sukses, atau pesan error jika offline/gagal).
   - Pengiriman dilakukan di background thread (`Dispatchers.IO`) menggunakan `HttpURLConnection` bawaan Android.
3. **Izin Internet:** Menambahkan `<uses-permission android:name="android.permission.INTERNET" />` pada `AndroidManifest.xml`.

### Non-Goals
- Tidak merombak sistem navigasi internal aplikasi (tetap mempertahankan single-activity declarative state `Layar.BERANDA`, `SCANNER`, `DETAIL`).
- Tidak menambahkan SDK berat seperti Google Sign-In, Firebase, Retrofit, atau OkHttp (menjaga APK tetap berukuran kecil dan cepat).
- Tidak mengubah database Room existing atau format export Excel/CSV yang sudah ada.

### Anti-Goals
- Aplikasi tidak boleh menjadi bergantung pada internet (*cloud-dependent*); aplikasi harus tetap 100% offline-first. Jika tidak ada internet, semua fitur scan, simpan, dan export file lokal tetap berjalan normal.

---

## 3. Pendekatan yang Dipertimbangkan (Approaches)

### Pendekatan 1 (Dipilih): Dialog Konfirmasi + SharedPreferences Caching
- Di layar Detail Sesi, terdapat tombol *"Kirim ke Google Sheets"*.
- Saat ditekan, muncul Dialog interaktif yang menampilkan input URL Webhook (otomatis terisi dari `SharedPreferences` bila sudah pernah diisi sebelumnya).
- Pengguna tinggal menekan tombol *"Kirim"*, sistem menampilkan progress indicator, mengirim data JSON, dan memberi notifikasi toast/dialog saat selesai.
- **Alasan Pemilihan:** Sangat praktis di lapangan, fleksibel bila teknisi perlu mengalihkan pengiriman ke link spreadsheet berbeda tanpa harus masuk ke menu pengaturan terpisah, dan tidak mengubah alur halaman yang ada.

### Pendekatan 2 (Ditolak): Menu Pengaturan Terpisah di TopAppBar Beranda
- URL Webhook disetel di satu menu Settings terpisah. Di Detail Sesi, tombol langsung menembak URL tanpa konfirmasi.
- **Kelemahan:** Menambah kompleksitas navigasi dan menyulitkan jika dalam 1 hari teknisi mengerjakan 2 proyek yang menggunakan Google Sheets berbeda.

---

## 4. Rincian Teknis Implementasi

### A. Komponen Jaringan & Sync (`sync/SheetsSyncHelper.kt`)
- Membuat helper object `SheetsSyncHelper`:
  - Menerima `context`, `webhookUrl`, `namaSesi`, dan `List<ScanItem>`.
  - Membuka koneksi `HttpURLConnection` dengan method `POST`, `Content-Type: application/json`.
  - Format Payload JSON:
    ```json
    {
      "sesi": "Pemasangan Blok A",
      "waktuKirim": "2026-11-13 10:30:00",
      "total": 2,
      "items": [
        {"no": 1, "sn": "ZTEG12345678", "waktu": "13/11/2026 10:25:01"},
        {"no": 2, "sn": "ZTEG87654321", "waktu": "13/11/2026 10:27:45"}
      ]
    }
    ```
  - Mengikuti redirect HTTP (Google Apps Script sering merespons 302 menuju `script.googleusercontent.com`).
  - Mengembalikan `Result<String>` (sukses atau pesan error).

### B. Template Google Apps Script untuk Pengguna
Akan disertakan dokumentasi script sederhana yang dipasang di Google Sheets oleh teknisi/admin:
```javascript
function doPost(e) {
  var sheet = SpreadsheetApp.getActiveSpreadsheet().getActiveSheet();
  var data = JSON.parse(e.postData.contents);
  if (sheet.getLastRow() === 0) {
    sheet.appendRow(["No", "SN ONT", "Waktu Scan", "Sesi"]);
  }
  data.items.forEach(function(item) {
    sheet.appendRow([item.no, item.sn, item.waktu, data.sesi]);
  });
  return ContentService.createTextOutput("OK").setMimeType(ContentService.MimeType.TEXT);
}
```

### C. Kamera: Flashlight / Torch Toggle
- Di `ScannerScreen`, simpan instance `Camera` dari hasil `provider.bindToLifecycle(...)`.
- State `var torchAktif by remember { mutableStateOf(false) }`.
- Tombol icon senter di pojok kanan atas preview kamera: memanggil `camera?.cameraControl?.enableTorch(!torchAktif)`.

### D. Detail Sesi: Pencarian & Pengelompokan Aksi
- State `var kataKunci by remember { mutableStateOf("") }`.
- Tampilan daftar SN disaring berdasarkan `item.sn.contains(kataKunci, ignoreCase = true)`.
- Tombol aksi dikelompokkan:
  - Salin Teks / Salin Bernomor
  - Export Excel (.xlsx) / Export CSV
  - Kirim ke Google Sheets (Material 3 filled button dengan icon cloud/sync berwarna hijau aksen).

---

## 5. Ukuran Pekerjaan & Rencana Selanjutnya
- **Kategori:** Medium refinement (1 helper class baru + penyesuaian UI pada 3 composable di `MainActivity.kt` + update `AndroidManifest.xml`).
- Setelah dokumen desain ini disetujui, kita akan masuk ke fase pembuatan implementasi secara bertahap.
