package com.marva.scansnont

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.marva.scansnont.data.ScanItem
import com.marva.scansnont.data.ScanSession
import com.marva.scansnont.export.ExcelExporter
import com.marva.scansnont.scanner.BarcodeAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class Layar {
    BERANDA, SCANNER, DETAIL
}

/** Jeda minimum antar scan kamera supaya barcode yang sama tidak terbaca berulang. */
private const val COOLDOWN_SCAN_MS = 1500L

private val formatTanggalJam = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("id", "ID"))
private val formatWaktu = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale("id", "ID"))

private fun formatTanggal(millis: Long): String = formatTanggalJam.format(Date(millis))
private fun formatWaktuScan(millis: Long): String = formatWaktu.format(Date(millis))

/** Bunyi beep singkat + getar, dipakai setiap kali satu SN berhasil terscan. */
private fun beepDanGetar(context: Context) {
    try {
        val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 100)
        tone.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
    } catch (_: Exception) {
        // Tanpa bunyi pun scan tetap tersimpan; jangan gagalkan alur.
    }
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            val vibrator = manager.defaultVibrator
            vibrator.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(120)
            }
        }
    } catch (_: Exception) {
        // Tanpa getar pun scan tetap tersimpan.
    }
}

/** Bagikan file hasil export lewat aplikasi lain (WhatsApp, Gmail, Drive, dan lain-lain). */
private fun bagikanFile(context: Context, file: File, mimeType: String) {
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Bagikan ${file.name}"))
}

@Composable
private fun ScanSnOntTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Color(0xFF1565C0),
            secondary = Color(0xFF00897B),
            tertiary = Color(0xFF7B1FA2)
        ),
        content = content
    )
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ScanSnOntTheme {
                AppRoot(viewModel = viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppRoot(viewModel: MainViewModel) {
    var layar by remember { mutableStateOf(Layar.BERANDA) }
    var idDetail by remember { mutableStateOf<Long?>(null) }
    var tampilDialogMulai by remember { mutableStateOf(false) }

    when (layar) {
        Layar.BERANDA -> BerandaScreen(
            viewModel = viewModel,
            onMulaiSesi = { tampilDialogMulai = true },
            onBukaSesi = { id ->
                viewModel.pilihSesi(id)
                idDetail = id
                layar = Layar.DETAIL
            }
        )

        Layar.SCANNER -> ScannerScreen(
            viewModel = viewModel,
            onSudahi = {
                viewModel.akhiriSesi()
                viewModel.pilihSesi(null)
                layar = Layar.BERANDA
            },
            onKembali = { layar = Layar.BERANDA }
        )

        Layar.DETAIL -> DetailSesiScreen(
            viewModel = viewModel,
            idSesi = idDetail,
            onKembali = {
                viewModel.pilihSesi(null)
                layar = Layar.BERANDA
            },
            onLanjutScan = {
                val id = idDetail ?: return@DetailSesiScreen
                viewModel.lanjutkanSesi(id)
                layar = Layar.SCANNER
            },
            onSesiDihapus = {
                viewModel.pilihSesi(null)
                layar = Layar.BERANDA
            }
        )
    }

    if (tampilDialogMulai) {
        DialogMulaiSesi(
            onBatal = { tampilDialogMulai = false },
            onMulai = { nama, catatan ->
                tampilDialogMulai = false
                viewModel.mulaiSesi(nama, catatan) {
                    layar = Layar.SCANNER
                }
            }
        )
    }
}

@Composable
private fun DialogMulaiSesi(onBatal: () -> Unit, onMulai: (String, String) -> Unit) {
    var nama by remember { mutableStateOf("") }
    var catatan by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onBatal,
        title = { Text("Mulai Sesi Scan") },
        text = {
            Column {
                OutlinedTextField(
                    value = nama,
                    onValueChange = { nama = it },
                    label = { Text("Nama sesi") },
                    placeholder = { Text("Contoh: Pemasangan Blok A") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = catatan,
                    onValueChange = { catatan = it },
                    label = { Text("Catatan (opsional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Nama boleh dikosongkan, nanti terisi otomatis dengan tanggal dan jam.",
                    fontSize = 13.sp,
                    color = Color.Gray
                )
            }
        },
        confirmButton = {
            Button(onClick = { onMulai(nama, catatan) }) { Text("Mulai") }
        },
        dismissButton = {
            TextButton(onClick = onBatal) { Text("Batal") }
        }
    )
}

// ---------------------------------------------------------------------------
// LAYAR 1 — BERANDA
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BerandaScreen(
    viewModel: MainViewModel,
    onMulaiSesi: () -> Unit,
    onBukaSesi: (Long) -> Unit
) {
    val semuaSesi by viewModel.semuaSesi.collectAsState()
    val jumlahPerSesi by viewModel.jumlahScanPerSesi.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Scan SN ONT", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = Color.White
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            Button(
                onClick = onMulaiSesi,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                Text("Mulai Sesi Scan", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text("Riwayat Sesi", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))

            if (semuaSesi.isEmpty()) {
                Text(
                    text = "Belum ada sesi scan.\nTekan tombol \"Mulai Sesi Scan\" untuk memulai.",
                    color = Color.Gray,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 32.dp)
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(semuaSesi, key = { it.id }) { sesi ->
                        KartuSesi(
                            sesi = sesi,
                            jumlahScan = jumlahPerSesi[sesi.id] ?: 0,
                            onKlik = { onBukaSesi(sesi.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KartuSesi(sesi: ScanSession, jumlahScan: Int, onKlik: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onKlik),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = sesi.nama,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (sesi.selesai) "Selesai" else "Berjalan",
                    color = if (sesi.selesai) Color(0xFF2E7D32) else Color(0xFFEF6C00),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${formatTanggal(sesi.mulaiPada)}  •  $jumlahScan SN",
                color = Color.Gray,
                fontSize = 14.sp
            )
            if (sesi.catatan.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = sesi.catatan, fontSize = 14.sp, color = Color.DarkGray)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// LAYAR 2 — SCANNER
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScannerScreen(
    viewModel: MainViewModel,
    onSudahi: () -> Unit,
    onKembali: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val sesiAktif by viewModel.sesiAktif.collectAsState()
    val scanAktif by viewModel.scanAktif.collectAsState()
    val scope = rememberCoroutineScope()

    var izinDiberikan by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val launcherIzin = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { diberikan ->
        izinDiberikan = diberikan
    }

    // Minta izin kamera begitu layar scanner dibuka, bila belum diberikan.
    LaunchedEffect(Unit) {
        if (!izinDiberikan) {
            launcherIzin.launch(Manifest.permission.CAMERA)
        }
    }

    var pesanBanner by remember { mutableStateOf<String?>(null) }
    var bannerSukses by remember { mutableStateOf(true) }
    var waktuScanTerakhir by remember { mutableStateOf(0L) }
    var inputManual by remember { mutableStateOf("") }

    // Banner hilang sendiri setelah 2 detik.
    LaunchedEffect(pesanBanner) {
        if (pesanBanner != null) {
            delay(2000)
            pesanBanner = null
        }
    }

    /** Proses satu SN, dari kamera maupun input manual. */
    fun prosesScan(sn: String) {
        val sekarang = System.currentTimeMillis()
        if (sekarang - waktuScanTerakhir < COOLDOWN_SCAN_MS) return
        waktuScanTerakhir = sekarang
        scope.launch {
            when (viewModel.tambahScan(sn)) {
                HasilScan.DITAMBAH -> {
                    bannerSukses = true
                    pesanBanner = "Terscan & tersimpan!"
                    beepDanGetar(context)
                }
                HasilScan.DUPLIKAT -> {
                    bannerSukses = false
                    pesanBanner = "SN ini sudah terscan"
                }
                HasilScan.KOSONG -> {
                    // SN kosong: abaikan tanpa banner.
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(sesiAktif?.nama ?: "Scan SN ONT") },
                navigationIcon = {
                    IconButton(onClick = onKembali) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            Text(
                text = "Terscan: ${scanAktif.size}",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            val snTerakhir = scanAktif.firstOrNull()?.sn
            Text(
                text = if (snTerakhir != null) "Terakhir: $snTerakhir" else "Belum ada SN yang terscan",
                fontSize = 14.sp,
                color = Color.Gray
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (izinDiberikan) {
                // Preview kamera fullscreen di dalam kartu, dengan frame panduan.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(Color.Black, RoundedCornerShape(12.dp))
                ) {
                    AndroidView(
                        factory = { ctx ->
                            val previewView = PreviewView(ctx)
                            val providerFuture = ProcessCameraProvider.getInstance(ctx)
                            providerFuture.addListener(
                                {
                                    try {
                                        val provider = providerFuture.get()
                                        val preview = Preview.Builder().build().also {
                                            it.setSurfaceProvider(previewView.surfaceProvider)
                                        }
                                        val analysis = ImageAnalysis.Builder()
                                            .setBackpressureStrategy(
                                                ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
                                            )
                                            .build()
                                            .also { analisis ->
                                                analisis.setAnalyzer(
                                                    ContextCompat.getMainExecutor(ctx),
                                                    BarcodeAnalyzer { sn -> prosesScan(sn) }
                                                )
                                            }
                                        provider.unbindAll()
                                        provider.bindToLifecycle(
                                            lifecycleOwner,
                                            CameraSelector.DEFAULT_BACK_CAMERA,
                                            preview,
                                            analysis
                                        )
                                    } catch (_: Exception) {
                                        Toast.makeText(
                                            ctx,
                                            "Kamera gagal dibuka",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                ContextCompat.getMainExecutor(ctx)
                            )
                            previewView
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    // Frame panduan di tengah preview.
                    Box(
                        modifier = Modifier
                            .size(320.dp, 70.dp)
                            .align(Alignment.Center)
                            .border(3.dp, Color.White, RoundedCornerShape(12.dp))
                    )
                    Text(
                        text = "Arahkan kamera ke barcode SN ONT",
                        color = Color.White,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                            .background(Color(0x88000000), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                // Lepas semua binding kamera saat composable ini dibuang.
                DisposableEffect(Unit) {
                    onDispose {
                        try {
                            ProcessCameraProvider.getInstance(context).get().unbindAll()
                        } catch (_: Exception) {
                            // Abaikan: provider mungkin belum siap.
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(Color(0xFFF5F5F5), RoundedCornerShape(12.dp))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Izin kamera ditolak. Scan barcode membutuhkan kamera. " +
                                "Aktifkan izin kamera di Pengaturan aplikasi, " +
                                "atau gunakan Input Manual di bawah.",
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = { launcherIzin.launch(Manifest.permission.CAMERA) }) {
                            Text("Izinkan Kamera")
                        }
                    }
                }
            }

            // Banner notifikasi "Terscan".
            if (pesanBanner != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = if (bannerSukses) Color(0xFF2E7D32) else Color(0xFFF9A825),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = pesanBanner ?: "",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Input manual (cadangan bila barcode rusak / kamera tidak bisa dipakai).
            Text("Input Manual", fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = inputManual,
                    onValueChange = { inputManual = it },
                    label = { Text("Masukkan SN ONT") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        val sn = inputManual.trim()
                        if (sn.isNotEmpty()) {
                            // Input manual tidak kena cooldown kamera:
                            // reset penanda waktu supaya langsung diproses.
                            waktuScanTerakhir = 0L
                            prosesScan(sn)
                            inputManual = ""
                        }
                    }
                ) { Text("Simpan") }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onSudahi,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text("Sudahi Scan", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// LAYAR 3 — DETAIL SESI
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailSesiScreen(
    viewModel: MainViewModel,
    idSesi: Long?,
    onKembali: () -> Unit,
    onLanjutScan: () -> Unit,
    onSesiDihapus: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val sesiAktif by viewModel.sesiAktif.collectAsState()
    val scanAktif by viewModel.scanAktif.collectAsState()
    var tampilDialogHapus by remember { mutableStateOf(false) }

    // Daftar SN terlama ke terbaru, untuk salin dan export yang berurutan.
    val scanTerurut: List<ScanItem> = remember(scanAktif) { scanAktif.reversed() }

    fun salinTeks(bernomor: Boolean) {
        if (scanTerurut.isEmpty()) {
            Toast.makeText(context, "Belum ada SN untuk disalin", Toast.LENGTH_SHORT).show()
            return
        }
        val teks = if (bernomor) {
            scanTerurut.mapIndexed { i, item -> "${i + 1}. ${item.sn}" }.joinToString("\n")
        } else {
            scanTerurut.joinToString("\n") { it.sn }
        }
        clipboardManager.setText(AnnotatedString(teks))
        Toast.makeText(context, "Disalin: ${scanTerurut.size} SN", Toast.LENGTH_SHORT).show()
    }

    fun exportKeFile(xlsx: Boolean) {
        val sesi = sesiAktif ?: return
        if (scanTerurut.isEmpty()) {
            Toast.makeText(context, "Belum ada SN untuk di-export", Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch(Dispatchers.IO) {
            try {
                val items = viewModel.getScansUntukExport(sesi.id)
                val file: File
                val mime: String
                if (xlsx) {
                    file = ExcelExporter.exportXlsx(context, sesi.nama, items)
                    mime = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                } else {
                    file = ExcelExporter.exportCsv(context, sesi.nama, items)
                    mime = "text/csv"
                }
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Tersimpan: ${file.name}", Toast.LENGTH_LONG).show()
                    bagikanFile(context, file, mime)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Export gagal: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(sesiAktif?.nama ?: "Detail Sesi") },
                navigationIcon = {
                    IconButton(onClick = onKembali) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { padding ->
        val sesi = sesiAktif
        if (sesi == null || (idSesi != null && sesi.id != idSesi)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("Memuat sesi…")
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            Text(
                text = "${formatTanggal(sesi.mulaiPada)}  •  ${scanAktif.size} SN  •  " +
                    if (sesi.selesai) "Selesai" else "Berjalan",
                color = Color.Gray,
                fontSize = 14.sp
            )
            if (sesi.catatan.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = sesi.catatan, fontSize = 14.sp)
            }
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { salinTeks(bernomor = false) },
                    modifier = Modifier.weight(1f)
                ) { Text("Salin Teks") }
                OutlinedButton(
                    onClick = { salinTeks(bernomor = true) },
                    modifier = Modifier.weight(1f)
                ) { Text("Salin Bernomor") }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { exportKeFile(xlsx = true) },
                    modifier = Modifier.weight(1f)
                ) { Text("Export Excel (.xlsx)") }
                OutlinedButton(
                    onClick = { exportKeFile(xlsx = false) },
                    modifier = Modifier.weight(1f)
                ) { Text("Export CSV") }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (sesi.selesai) {
                    Button(
                        onClick = onLanjutScan,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary
                        ),
                        modifier = Modifier.weight(1f)
                    ) { Text("Lanjut Scan") }
                }
                OutlinedButton(
                    onClick = { tampilDialogHapus = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC62828)),
                    modifier = Modifier.weight(1f)
                ) { Text("Hapus Sesi") }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text("Daftar SN (${scanAktif.size})", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(modifier = Modifier.height(8.dp))

            if (scanAktif.isEmpty()) {
                Text("Belum ada SN di sesi ini.", color = Color.Gray)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(scanTerurut, key = { it.id }) { item ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.sn, fontWeight = FontWeight.Bold)
                                    Text(
                                        formatWaktuScan(item.waktuScan),
                                        fontSize = 13.sp,
                                        color = Color.Gray
                                    )
                                }
                                IconButton(onClick = { viewModel.hapusScan(item) }) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = "Hapus SN",
                                        tint = Color(0xFFC62828)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (tampilDialogHapus) {
        val sesi = sesiAktif
        AlertDialog(
            onDismissRequest = { tampilDialogHapus = false },
            title = { Text("Hapus Sesi?") },
            text = {
                Text(
                    "Sesi \"${sesi?.nama}\" beserta ${scanAktif.size} SN di dalamnya " +
                        "akan dihapus permanen."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        tampilDialogHapus = false
                        val s = sesiAktif
                        if (s != null) {
                            viewModel.hapusSesi(s)
                            onSesiDihapus()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828))
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { tampilDialogHapus = false }) { Text("Batal") }
            }
        )
    }
}
