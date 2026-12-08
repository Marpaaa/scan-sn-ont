# UI/UX Polish & Google Sheets Integration Implementation Plan
> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Memodernisasi UI/UX aplikasi Scan SN ONT dengan branding PLN Icon Plus, menambahkan tombol senter di scanner, search filter di detail sesi, serta fitur integrasi batch sync ke Google Sheets via Webhook tanpa merusak arsitektur existing.
**Architecture:** Menjaga 100% pola existing (Single Activity Jetpack Compose, Room Database, CameraX ML Kit). Mengintegrasikan Google Sheets menggunakan `HttpURLConnection` bawaan Android dan coroutines `Dispatchers.IO` yang membaca `SharedPreferences` untuk menyimpan URL webhook terakhir. Menambahkan logo vector PLN Icon Plus dan menyempurnakan estetika visual Material 3.
**Tech Stack:** Kotlin 1.9.24, Jetpack Compose Material 3, CameraX 1.3.4, Room 2.6.1, Google ML Kit Barcode 17.3.0, HttpURLConnection, Android FileProvider.
**Spec:** `docs/superpowers/specs/2026-11-13-ui-ux-and-google-sheets-design.md`

## Global Constraints
- Tetap 100% offline-first: aplikasi tidak boleh crash atau terblokir jika tidak ada koneksi internet.
- Tidak menambahkan dependency eksternal baru ke `app/build.gradle.kts` (hindari bloatware, tanpa Retrofit/OkHttp/POI).
- Pertahankan struktur database Room (`scan_sessions`, `scan_items`) dan eksportir file lokal (`ExcelExporter.kt`).
- Semua teks user-facing tetap berbahasa Indonesia yang jelas dan ramah bagi teknisi lapangan.

## Review Focus
- Penanganan URL Google Sheets kosong atau invalid (harus memberi pesan peringatan sebelum menembak jaringan).
- Penanganan respon redirect HTTP 302/307 dari Google Apps Script Web App.
- Penanganan perangkat tanpa flash/senter agar tombol senter tidak menyebabkan crash.
- Filter pencarian SN case-insensitive dan tidak merusak fungsi salin/export seluruh sesi.
- State loading dan error saat sinkronisasi Google Sheets tampil jelas di UI.

---

### Task 1: Izin Jaringan & Helper Sync Google Sheets
**Files:**
- Modify: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/java/com/marva/scansnont/sync/SheetsSyncHelper.kt`

**Interfaces:**
- Produces: `SheetsSyncHelper.kirimKeSheets(context: Context, webhookUrl: String, namaSesi: String, items: List<ScanItem>): Result<Int>`
- Produces: `SheetsSyncHelper.getUrlTersimpan(context: Context): String`
- Produces: `SheetsSyncHelper.simpanUrl(context: Context, url: String)`

- [ ] **Step 1: Tambahkan izin INTERNET pada `app/src/main/AndroidManifest.xml`**
  Tambahkan `<uses-permission android:name="android.permission.INTERNET" />` di bawah izin kamera dan vibrator.
- [ ] **Step 2: Buat implementasi `SheetsSyncHelper.kt`**
  Implementasikan fungsi pengiriman HTTP POST JSON dengan auto-follow redirect (Google Apps Script) dan penyimpanan URL di SharedPreferences (`scan_sn_prefs`).
- [ ] **Step 3: Verifikasi sintaks dan kompilasi helper**
  Pastikan tidak ada unresolved reference dan kode coroutine berjalan di `Dispatchers.IO`.

---

### Task 2: Vector Drawable Logo PLN Icon Plus & Branding Theme
**Files:**
- Create: `app/src/main/res/drawable/ic_pln_icon_plus.xml`
- Modify: `app/src/main/res/values/colors.xml`
- Modify: `app/src/main/res/values/themes.xml`

**Interfaces:**
- Produces: `@drawable/ic_pln_icon_plus` vector asset
- Produces: PLN Icon Plus palette colors (Cyan/Teal `#00A2B9`, Deep Blue `#004F9F`, Yellow Lightning `#FFD100`)

- [ ] **Step 1: Buat vector XML `ic_pln_icon_plus.xml`**
  Desain logo PLN Icon Plus berbasis vector yang tajam dan ringan: siluet petir PLN dengan warna kuning/biru/cyan dan teks Icon Plus.
- [ ] **Step 2: Sesuaikan color palette Material 3 di Compose**
  Sesuaikan warna primer tema agar mencerminkan identitas PLN Icon Plus (Biru elektrik dan Cyan modern).

---

### Task 3: Peningkatan UI/UX Layar Beranda
**Files:**
- Modify: `app/src/main/java/com/marva/scansnont/MainActivity.kt` (fungsi `BerandaScreen`, `KartuSesi`)

**Interfaces:**
- Consumes: `@drawable/ic_pln_icon_plus`, `MainViewModel.semuaSesi`, `MainViewModel.jumlahScanPerSesi`

- [ ] **Step 1: Tampilkan Header Branding PLN Icon Plus pada TopAppBar / Beranda**
  Tambahkan logo PLN Icon Plus di TopAppBar dan subtitle *"Aplikasi Pendataan SN ONT"*.
- [ ] **Step 2: Tambahkan Floating Action Button (FAB) `+`**
  Gantikan tombol biasa dengan FAB yang mencolok dan nyaman dijangkau satu tangan untuk "Mulai Sesi".
- [ ] **Step 3: Desain Ulang Kartu Sesi (`KartuSesi`)**
  Gunakan Card modern dengan border halus, status badge chip berwarna (Hijau untuk "Selesai", Oranye untuk "Berjalan"), dan icon kalender/waktu yang rapi.

---

### Task 4: Peningkatan UI/UX Layar Scanner & Tombol Senter (Torch)
**Files:**
- Modify: `app/src/main/java/com/marva/scansnont/MainActivity.kt` (fungsi `ScannerScreen`)

**Interfaces:**
- Consumes: `CameraControl.enableTorch(Boolean)` dari CameraX

- [ ] **Step 1: Integrasikan kontrol senter (Torch)**
  Simpan referensi `androidx.camera.core.Camera` saat `bindToLifecycle` dan sediakan tombol toggle senter (Flashlight) di pojok atas layar.
- [ ] **Step 2: Desain Viewfinder (Kotak Bidik) Modern**
  Ganti kotak biasa dengan viewfinder bersudut (*corner brackets*) bergaya high-tech dan floating status badge ("Terscan: N") yang semi-transparan.
- [ ] **Step 3: Percantik Notifikasi Banner Scan**
  Animasi transisi lembut untuk banner sukses hijau dan peringatan duplikat kuning.

---

### Task 5: Peningkatan UI/UX Layar Detail Sesi & Dialog Google Sheets
**Files:**
- Modify: `app/src/main/java/com/marva/scansnont/MainActivity.kt` (fungsi `DetailSesiScreen`)
- Consumes: `SheetsSyncHelper`

**Interfaces:**
- Consumes: `SheetsSyncHelper.kirimKeSheets`, `SheetsSyncHelper.getUrlTersimpan`, `SheetsSyncHelper.simpanUrl`

- [ ] **Step 1: Tambahkan Search Bar Filter SN**
  Tambahkan input pencarian untuk menyaring daftar SN secara instan tanpa mempengaruhi data database.
- [ ] **Step 2: Buat Dialog Konfirmasi Kirim Google Sheets**
  Modal dialog dengan input Webhook URL (auto-fill dari SharedPreferences), tombol "Kirim", indikator progress loading `CircularProgressIndicator`, dan penanganan feedback Toast/Dialog.
- [ ] **Step 3: Tambahkan Tombol Aksi Cloud "Kirim ke Google Sheets"**
  Tombol terpisah dengan ikon cloud/sync warna aksen hijau/teal khas PLN Icon Plus.

---

### Task 6: Dokumentasi Template Apps Script & Final Review
**Files:**
- Modify: `README.md`

- [ ] **Step 1: Perbarui README.md**
  Tambahkan panduan setup Google Apps Script (kode 10 baris) dan screenshot/keterangan fitur baru (Torch, Search, Sheets Sync, Branding PLN Icon Plus).
- [ ] **Step 2: Verifikasi konsistensi seluruh kode Kotlin**
  Periksa semua package import, signature method, null-safety, dan pastikan tidak ada syntax error.
