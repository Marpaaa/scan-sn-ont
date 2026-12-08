# Scan SN ONT — Project Android Studio (Native, Kotlin + Jetpack Compose)

Aplikasi Android untuk scan SN (serial number) ONT (modem fiber) memakai
kamera HP. Setiap scan otomatis tersimpan di dalam sesi, lalu hasil scan
bisa disalin sebagai teks atau di-export ke Excel (.xlsx) / CSV.

> **Versi web** aplikasi ini sudah ada sebelumnya. Project ini adalah
> implementasi **native Android**-nya di Android Studio, dengan alur yang sama.

## Alur aplikasi

1. **Mulai Sesi Scan** — beri nama sesi (boleh kosong, nanti terisi otomatis
   tanggal + jam) dan catatan opsional.
2. **Scan** — arahkan kamera ke barcode SN ONT. Setiap barcode yang terbaca
   otomatis tersimpan dan muncul notifikasi besar **"Terscan & tersimpan!"**
   disertai bunyi beep dan getar. Ada jeda ~1,5 detik antar scan supaya
   barcode yang sama tidak terbaca berulang kali.
   - SN yang sama di dalam satu sesi **ditolak otomatis** sebagai duplikat
     (banner kuning "SN ini sudah terscan").
   - Bila barcode rusak / kamera tidak bisa dipakai, gunakan **Input Manual**.
3. **Sudahi Scan** — sesi ditandai Selesai. Sesi yang sudah selesai bisa
   dibuka lagi dengan tombol **Lanjut Scan**.
4. **Detail Sesi** — lihat daftar SN (SN + waktu scan, hapus per item),
   **Salin Teks** (satu SN per baris), **Salin Bernomor** (`1. SN…`),
   **Export Excel (.xlsx)**, **Export CSV**, atau **Hapus Sesi**.

Hasil export tersimpan di penyimpanan aplikasi
(`Android/data/com.marva.scansnont/files/Documents/`) dan langsung
ditawarkan untuk dibagikan (WhatsApp, Gmail, Drive, dan lain-lain)
lewat FileProvider.

## Spesifikasi teknis

| Item | Nilai |
|---|---|
| Bahasa | Kotlin |
| UI | Jetpack Compose (Material 3) |
| Package | `com.marva.scansnont` |
| Nama aplikasi | Scan SN ONT |
| minSdk / targetSdk / compileSdk | 24 / 34 / 34 |
| Android Gradle Plugin | 8.5.2 |
| Kotlin | 1.9.24 |
| Gradle | 8.7 (wrapper sudah disertakan) |
| CameraX | 1.3.4 (core, camera2, lifecycle, view) |
| ML Kit Barcode Scanning | 17.3.0 (semua format barcode) |
| Room | 2.6.1 (runtime + ktx, kapt) |
| Compose BOM | 2024.06.00 |

**Excel tanpa Apache POI.** File `.xlsx` dibuat langsung sebagai arsip ZIP
berisi Office Open XML (`[Content_Types].xml`, `_rels/.rels`,
`xl/workbook.xml`, `xl/worksheets/sheet1.xml`, `xl/styles.xml`,
`xl/sharedStrings.xml`) — lihat `export/ExcelExporter.kt`. Hasilnya file
`.xlsx` asli yang bisa dibuka Microsoft Excel dan Google Sheets.
Kolom export: **No | SN ONT | Waktu Scan | Sesi**.

## Struktur project

```
scan-sn-ont-android/
├── settings.gradle.kts
├── build.gradle.kts                 # AGP 8.5.2, Kotlin 1.9.24
├── gradle.properties
├── gradle/wrapper/
│   ├── gradle-wrapper.properties    # gradle-8.7-bin.zip
│   └── gradle-wrapper.jar           # sudah terunduh
├── .gitignore
├── README.md
└── app/
    ├── build.gradle.kts             # dependensi CameraX, ML Kit, Room, Compose
    ├── proguard-rules.pro
    └── src/main/
        ├── AndroidManifest.xml      # izin CAMERA + VIBRATE + INTERNET, FileProvider
        ├── java/com/marva/scansnont/
        │   ├── MainActivity.kt      # SATU activity: Beranda, Scanner, Detail Sesi
        │   ├── MainViewModel.kt     # ViewModel + HasilScan (DITAMBAH/DUPLIKAT/KOSONG)
        │   ├── data/AppDatabase.kt  # Room: ScanSession, ScanItem, ScanDao
        │   ├── scanner/BarcodeAnalyzer.kt   # CameraX ImageAnalysis + ML Kit
        │   ├── sync/SheetsSyncHelper.kt     # kirim batch ke Google Sheets (webhook)
        │   └── export/ExcelExporter.kt      # export .xlsx (ZIP/OOXML) + .csv
        └── res/
            ├── values/strings.xml   # semua teks UI Bahasa Indonesia
            ├── values/themes.xml    # tema Material 3
            ├── values/colors.xml
            ├── drawable/            # ic_pln_icon_plus, ic_flash_on/off, ic_google_sheets
            └── xml/file_paths.xml   # path FileProvider (Documents + cache)
```

### File-file utama

- **`MainActivity.kt`** — satu activity berisi seluruh UI Compose:
  Beranda (tombol "Mulai Sesi Scan" + riwayat sesi), Scanner (preview
  kamera fullscreen via `PreviewView` + `AndroidView`, frame panduan,
  penghitung "Terscan: N", SN terakhir, input manual, tombol "Sudahi Scan"),
  Detail Sesi (daftar SN + hapus per item, Salin Teks/Bernomor,
  Export Excel/CSV, Lanjut Scan, Hapus Sesi). Izin kamera diminta saat
  runtime dengan `ActivityResultContracts.RequestPermission` (tanpa
  Accompanist); bila ditolak tampil pesan jelas + tombol minta izin lagi.
  Notifikasi "Terscan": banner hijau besar + beep (`ToneGenerator`) +
  getar (`Vibrator`); duplikat: banner kuning.
- **`MainViewModel.kt`** — `AndroidViewModel`; `StateFlow` untuk daftar
  sesi, sesi aktif, daftar scan sesi aktif, dan jumlah scan per sesi.
  Fungsi: `mulaiSesi(nama, catatan)`, `tambahScan(sn)` (cek duplikat
  case-insensitive per sesi), `akhiriSesi()`, `lanjutkanSesi(id)`,
  `hapusScan(item)`, `hapusSesi(sesi)`, `getScansUntukExport(id)`.
- **`data/AppDatabase.kt`** — Room database `scan_sn_ont.db` (versi 1):
  `ScanSession` (id, nama, catatan, mulaiPada, selesaiPada, selesai) dan
  `ScanItem` (id, sessionId FK CASCADE, sn, waktuScan). DAO berisi insert/
  update sesi, semua sesi terurut terbaru, sesi by id, insert scan,
  scan per sesi, hapus scan/sesi, dan `countDuplicate` (UPPER, per sesi).
- **`scanner/BarcodeAnalyzer.kt`** — `ImageAnalysis.Analyzer` memakai
  ML Kit `BarcodeScanner` format `FORMAT_ALL_FORMATS`; callback
  `onBarcode(String)` hanya untuk hasil pertama tiap frame; frame selalu
  ditutup supaya aliran CameraX tidak macet.
- **`export/ExcelExporter.kt`** — `exportXlsx(context, namaSesi, items)`
  dan `exportCsv(context, namaSesi, items)`, keduanya mengembalikan `File`
  di `getExternalFilesDir(Documents)` (atau `cacheDir` bila tidak tersedia).

## Fitur baru (v1.1 — UI/UX + Google Sheets)

### 1. Tampilan & branding PLN Icon Plus
- **Beranda**: header branding PLN Icon Plus, kartu ringkasan
  (total sesi tersimpan), status chip berwarna (hijau "Selesai" /
  oranye "Berjalan"), badge jumlah "N SN ONT", dan FAB "Mulai Sesi".
- **Scanner**: kartu status floating (jumlah SN + SN terakhir) di atas
  preview, viewfinder kotak bidik dengan border cyan PLN, dan
  **tombol senter (flashlight)** di pojok kanan atas — hanya muncul jika
  kamera perangkat memiliki flash (`cameraInfo.hasFlashUnit()`).
  Sent otomatis dimatikan saat keluar dari layar Scanner.
- **Detail Sesi**: kartu informasi sesi, tombol aksi berkelompok,
  dan **search bar** untuk memfilter SN secara instan
  (case-insensitive; filter hanya tampilan — data salin/export tetap
  seluruh sesi).
- Tema warna: biru PLN `#005BAA` (primary), cyan `#00A2B9` (secondary),
  kuning `#FFD100` (aksen). Icon launcher ikut menyesuaikan.

### 2. Integrasi Google Sheets (batch, per sesi)
Tombol **"Kirim ke Google Sheets"** di Detail Sesi mengirim semua SN
dalam satu sesi ke Google Sheets via Google Apps Script Web App.
- URL webhook terakhir tersimpan otomatis (`SharedPreferences`), jadi
  tidak perlu mengetik ulang setiap kali kirim.
- Pengiriman jalan di background (`Dispatchers.IO`), tampil progress
  loading, dan hasil sukses/gagal dilaporkan ke pengguna.
- Aplikasi tetap **100% offline-first**: tanpa internet, scan, simpan,
  dan export file lokal tetap berjalan normal.

#### Langkah setup Google Sheets (sekali saja)
1. Buat Google Sheets baru, lalu buka **Extensions → Apps Script**.
2. Hapus kode contoh, tempel skrip berikut:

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

3. Klik **Deploy → New deployment**, pilih tipe **Web app**:
   - *Execute as*: **Me**
   - *Who has access*: **Anyone** (supaya aplikasi HP bisa mengirim)
4. Klik **Deploy**, salin URL Web app (bentuknya
   `https://script.google.com/macros/s/.../exec`).
5. Di aplikasi: Detail Sesi → **Kirim ke Google Sheets** → tempel URL
   → **Kirim Sekarang**.

File baru terkait:
- `sync/SheetsSyncHelper.kt` — pengirim HTTP POST + penyimpanan URL.
- `res/drawable/ic_google_sheets.xml` — ikon tombol.
- `res/drawable/ic_flash_on.xml`, `ic_flash_off.xml` — ikon senter.

## Cara buka di Android Studio

1. Buka **Android Studio** (disarankan versi Ladybug / 2024.2 atau lebih baru,
   sudah mendukung AGP 8.5.2 dan Kotlin 1.9.24).
2. **File > Open**, pilih folder project ini (`scan-sn-ont-android/`).
3. Tunggu **Gradle sync** selesai (butuh internet untuk mengunduh dependensi
   pertama kali: CameraX, ML Kit, Room, Compose BOM).
   - Bila Gradle wrapper bermasalah, Android Studio akan menawarkan untuk
     mengunduh/memperbaiki wrapper sendiri — `gradle-wrapper.jar` sudah
     disertakan di `gradle/wrapper/`, dan `distributionUrl` mengarah ke
     Gradle 8.7.
4. Colok HP Android via USB (aktifkan **USB Debugging** di Opsi Pengembang)
   atau buat emulator (lihat catatan kamera di bawah).
5. Klik **Run ▶** (atau Shift+F10). Pilih perangkat, lalu aplikasi
   ter-install dan terbuka.

## Cara pakai aplikasi

1. Tekan **Mulai Sesi Scan**, isi nama sesi (opsional) lalu **Mulai**.
2. Izinkan kamera saat diminta. Arahkan kamera ke barcode SN ONT sampai
   muncul banner hijau **"Terscan & tersimpan!"** — lanjut scan SN
   berikutnya, atau tekan **Sudahi Scan** bila sudah selesai.
3. Di **Beranda**, ketuk sebuah sesi untuk melihat detailnya. Dari sana
   salin hasilnya (**Salin Teks** / **Salin Bernomor**) atau export
   (**Export Excel (.xlsx)** / **Export CSV**), lalu bagikan filenya.
4. Sesi yang sudah selesai bisa dilanjutkan lagi dari Detail Sesi dengan
   tombol **Lanjut Scan**.

## Catatan penting

- **Scan barcode butuh perangkat fisik dengan kamera.** Emulator tanpa
  kamera (atau kamera virtual yang tidak mengarah ke barcode asli) **tidak
  bisa scan** — gunakan **Input Manual** di layar Scanner untuk memasukkan
  SN dengan mengetik. Emulator dengan kamera virtual (VirtualScene /
  webcam) mungkin bisa, tetapi tidak dijamin.
- **Izin kamera** diminta saat pertama kali masuk layar Scanner. Bila
  ditolak, aplikasi tetap bisa dipakai lewat Input Manual; izin bisa
  diaktifkan lagi lewat Pengaturan aplikasi.
- **Belum diuji build di Android Studio.** Project ini ditulis lengkap dan
  diperiksa konsistensinya (nama package/class/import antar file), tetapi
  di lingkungan pembuatannya tidak tersedia Android SDK / `kotlinc`,
  sehingga **build pertama di Android Studio tetap harus dicoba** dan
  error Gradle/sync (misalnya versi dependensi) mungkin perlu penyesuaian
  kecil. Semua kode ditulis tanpa placeholder — tidak ada `TODO` atau
  fungsi kosong.
- Data tersimpan lokal di HP (Room database, tanpa server). Menghapus
  aplikasi akan menghapus seluruh riwayat sesi — export dulu hasil scan
  yang penting.
