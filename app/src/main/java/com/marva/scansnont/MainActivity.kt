package com.marva.scansnont

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.MediaStore
import android.util.Size
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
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
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.marva.scansnont.scanner.BarcodeAnalyzer
import com.marva.scansnont.scanner.FilterSn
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

private val formatTanggalJam = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("id", "ID"))
private val formatWaktu = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale("id", "ID"))

private fun formatTanggal(millis: Long): String = formatTanggalJam.format(Date(millis))
private fun formatWaktuScan(millis: Long): String = formatWaktu.format(Date(millis))

// Ukuran kotak bidik, bisa diatur pengguna (lebar 160-360 dp, tinggi 40-280 dp).
private const val LEBAR_KOTAK_MIN_DP = 160f
private const val LEBAR_KOTAK_MAKS_DP = 360f
private const val TINGGI_KOTAK_MIN_DP = 40f
private const val TINGGI_KOTAK_MAKS_DP = 280f
private const val LEBAR_KOTAK_DEFAULT_DP = 320f
private const val TINGGI_KOTAK_DEFAULT_DP = 70f

private fun beepDanGetar(context: Context) {
    try {
        val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 100)
        tone.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
    } catch (_: Exception) {}
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            manager.defaultVibrator.vibrate(
                VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE)
            )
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
    } catch (_: Exception) {}
}

/** Bunyi gagal (dipakai kalau foto galeri tidak ada barcode SN-nya) — nada rendah. */
private fun bunyiGagal(context: Context) {
    try {
        val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 100)
        tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 200)
    } catch (_: Exception) {}
}

/** Muat foto dari galeri sebagai bitmap software (bukan hardware) maks 2000 px. */
private fun muatBitmapGaleri(context: Context, uri: Uri): Bitmap {
    val asli = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri))
    } else {
        @Suppress("DEPRECATION")
        MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
    }
    // ImageDecoder bisa mengembalikan bitmap hardware — ubah ke software dulu.
    val lunak = asli.copy(Bitmap.Config.ARGB_8888, false) ?: asli
    val skala = minOf(1f, 2000f / maxOf(lunak.width, lunak.height).toFloat())
    return if (skala < 1f) {
        Bitmap.createScaledBitmap(lunak, (lunak.width * skala).toInt(), (lunak.height * skala).toInt(), true)
    } else {
        lunak
    }
}

/** Ukuran gambar yang tampil di layar galeri (dipakai untuk memetakan kotak crop ke piksel). */
private data class GaleriMetrik(
    val offX: Float,
    val offY: Float,
    val tampilW: Float,
    val tampilH: Float,
    val lebarBox: Float,
    val tinggiBox: Float
)

/**
 * Gagang seret di sudut kotak (ala v2.5).
 * [sx]/[sy]: -1 untuk sisi kiri/atas, +1 untuk sisi kanan/bawah.
 * [onSeret] menerima pergeseran jari mentah dalam dp (positif = ke kanan/bawah)
 * beserta [sx]/[sy], supaya pemanggil bisa menghitung sendiri perubahannya.
 * [onSelesai] dipanggil saat jari diangkat (untuk menyimpan ukuran kotak kamera).
 */
@Composable
private fun BoxScope.GagangSudutKotak(
    align: Alignment,
    sx: Float,
    sy: Float,
    onSeret: (dxDp: Float, dyDp: Float, sx: Float, sy: Float) -> Unit,
    onSelesai: () -> Unit
) {
    Box(
        modifier = Modifier
            .align(align)
            .offset(
                x = if (sx > 0) 14.dp else (-14).dp,
                y = if (sy > 0) 14.dp else (-14).dp
            )
            .size(28.dp)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { onSelesai() },
                    onDragCancel = { onSelesai() }
                ) { change, dragAmount ->
                    change.consume()
                    val dxDp = dragAmount.x / density
                    val dyDp = dragAmount.y / density
                    onSeret(dxDp, dyDp, sx, sy)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .background(Color.White, CircleShape)
                .border(2.dp, Color(0xFF00A2B9), CircleShape)
        )
    }
}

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

/** Bagikan teks lewat menu share bawaan Android (WhatsApp, email, catatan, dsb). */
private fun bagikanTeks(context: Context, teks: String, judul: String = "Bagikan Sesi") {
    if (teks.isBlank()) {
        Toast.makeText(context, "Tidak ada SN untuk dibagikan", Toast.LENGTH_SHORT).show()
        return
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, judul)
        putExtra(Intent.EXTRA_TEXT, teks)
    }
    context.startActivity(Intent.createChooser(intent, judul))
}

@Composable
private fun ScanSnOntTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Color(0xFF005BAA),
            secondary = Color(0xFF00A2B9),
            tertiary = Color(0xFFFF9800),
            background = Color(0xFFF6F8FA),
            surface = Color.White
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

    // Tombol back (bawaan Android / gesture) kembali ke layar sebelumnya,
    // bukan keluar aplikasi.
    BackHandler(enabled = layar != Layar.BERANDA) {
        when (layar) {
            Layar.SCANNER -> layar = Layar.BERANDA
            Layar.DETAIL -> {
                viewModel.pilihSesi(null)
                layar = Layar.BERANDA
            }
            else -> {}
        }
    }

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
                // Setelah Sudahi Scan, langsung buka Detail Sesi tersebut.
                idDetail = viewModel.sesiAktif.value?.id
                layar = Layar.DETAIL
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
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(Color(0xFFE1F5FE), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = null,
                        tint = Color(0xFF005BAA)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text("Mulai Sesi Scan Baru", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column {
                OutlinedTextField(
                    value = nama,
                    onValueChange = { nama = it },
                    label = { Text("Nama Sesi") },
                    placeholder = { Text("Contoh: Pemasangan Blok A - Cluster 1") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = catatan,
                    onValueChange = { catatan = it },
                    label = { Text("Catatan Teknisi / ODP (opsional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (nama.trim().isEmpty()) {
                        "Nama sesi wajib diisi sebelum mulai scan."
                    } else {
                        "Catatan boleh dikosongkan."
                    },
                    fontSize = 12.sp,
                    color = if (nama.trim().isEmpty()) Color(0xFFC62828) else Color.Gray
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onMulai(nama, catatan) },
                enabled = nama.trim().isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF005BAA),
                    disabledContainerColor = Color(0xFFB0BEC5)
                )
            ) {
                Text("Mulai Scan", fontWeight = FontWeight.Bold)
            }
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
    // Multi-select untuk hapus massal + halaman pagination riwayat sesi.
    var sesiDipilih by remember { mutableStateOf(setOf<Long>()) }
    var halaman by remember { mutableStateOf(1) }
    // Untuk Share Sesi: susun teks di background lalu lempar ke share sheet.
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Scan SN ONT",
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF005BAA),
                    titleContentColor = Color.White
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onMulaiSesi,
                containerColor = Color(0xFF00A2B9),
                contentColor = Color.White,
                shape = CircleShape
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Mulai Sesi")
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Mulai Sesi", fontWeight = FontWeight.Bold)
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF005BAA)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Aplikasi Pendataan Lapangan",
                            color = Color(0xFFE1F5FE),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "${semuaSesi.size} Total Sesi Tersimpan",
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Button(
                        onClick = onMulaiSesi,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00A2B9))
                    ) {
                        Text("Scan Baru", fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Riwayat Sesi",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF212121)
            )
            Spacer(modifier = Modifier.height(8.dp))

            // Bar aksi mode pilih — muncul saat ada sesi yang dicentang.
            // Tiga tombol: Share Sesi, Hapus Sesi, Batal.
            if (sesiDipilih.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            val ids = sesiDipilih.toList()
                            scope.launch {
                                val teks = viewModel.teksShareSesi(ids)
                                bagikanTeks(context, teks, "Bagikan Sesi")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00A2B9)),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Filled.Share,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            "Share Sesi",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }

                    Button(
                        onClick = {
                            viewModel.hapusSesiBanyak(sesiDipilih.toList())
                            sesiDipilih = emptySet()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            "Hapus Sesi",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }

                    OutlinedButton(
                        onClick = { sesiDipilih = emptySet() },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Batal", fontSize = 12.sp, maxLines = 1)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (semuaSesi.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Belum ada riwayat sesi scan.\nTekan tombol \"Mulai Sesi\" untuk memulai.",
                        color = Color.Gray,
                        textAlign = TextAlign.Center,
                        fontSize = 14.sp
                    )
                }
            } else {
                // Pagination: maksimal 10 sesi per halaman.
                val perHalaman = 10
                val totalHalaman = maxOf(1, (semuaSesi.size + perHalaman - 1) / perHalaman)
                val halamanAman = halaman.coerceIn(1, totalHalaman)
                val sesiHalamanIni = semuaSesi
                    .drop((halamanAman - 1) * perHalaman)
                    .take(perHalaman)

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(sesiHalamanIni, key = { it.id }) { sesi ->
                        KartuSesi(
                            sesi = sesi,
                            jumlahScan = jumlahPerSesi[sesi.id] ?: 0,
                            dipilih = sesi.id in sesiDipilih,
                            onPilih = { cek ->
                                sesiDipilih = if (cek) sesiDipilih + sesi.id else sesiDipilih - sesi.id
                            },
                            onKlik = { onBukaSesi(sesi.id) }
                        )
                    }
                }

                if (totalHalaman > 1) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            enabled = halamanAman > 1,
                            onClick = { halaman = halamanAman - 1 }
                        ) { Text("‹ Sebelumnya") }

                        Text(
                            text = "Halaman $halamanAman / $totalHalaman",
                            fontSize = 13.sp,
                            color = Color(0xFF64748B)
                        )

                        TextButton(
                            enabled = halamanAman < totalHalaman,
                            onClick = { halaman = halamanAman + 1 }
                        ) { Text("Berikutnya ›") }
                    }
                }
            }
        }
    }
}

@Composable
private fun KartuSesi(
    sesi: ScanSession,
    jumlahScan: Int,
    dipilih: Boolean,
    onPilih: (Boolean) -> Unit,
    onKlik: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onKlik),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (dipilih) Color(0xFFE1F5FE) else Color.White
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(
            1.dp,
            if (dipilih) Color(0xFF00A2B9) else Color(0xFFE0E0E0)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sesi.nama,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color(0xFF1E293B)
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = formatTanggal(sesi.mulaiPada),
                        color = Color(0xFF64748B),
                        fontSize = 13.sp
                    )

                    Surface(color = Color(0xFFE1F5FE), shape = RoundedCornerShape(12.dp)) {
                        Text(
                            text = "$jumlahScan SN",
                            color = Color(0xFF0277BD),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                if (sesi.catatan.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Catatan: ${sesi.catatan}",
                        fontSize = 12.sp,
                        color = Color(0xFF475569),
                        maxLines = 1
                    )
                }
            }

            // Checkbox di sisi KANAN kartu.
            Checkbox(
                checked = dipilih,
                onCheckedChange = onPilih,
                modifier = Modifier.padding(end = 4.dp)
            )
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

    var cameraControl by remember { mutableStateOf<CameraControl?>(null) }
    var hasFlash by remember { mutableStateOf(false) }
    var torchAktif by remember { mutableStateOf(false) }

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

    LaunchedEffect(Unit) {
        if (!izinDiberikan) {
            launcherIzin.launch(Manifest.permission.CAMERA)
        }
    }

    var pesanBanner by remember { mutableStateOf<String?>(null) }
    var bannerSukses by remember { mutableStateOf(true) }
    var inputManual by remember { mutableStateOf("") }
    // SN hasil deteksi kamera yang menunggu konfirmasi pengguna (scan semi-manual).
    var snMenungguKonfirmasi by remember { mutableStateOf<String?>(null) }

    // Ukuran kotak bidik, bisa diatur pengguna dan tersimpan otomatis.
    val prefsKotak = remember(context) {
        context.getSharedPreferences("scan_sn_ont", Context.MODE_PRIVATE)
    }
    var lebarKotak by remember {
        mutableStateOf(
            prefsKotak.getFloat("lebar_kotak_dp", LEBAR_KOTAK_DEFAULT_DP)
                .coerceIn(LEBAR_KOTAK_MIN_DP, LEBAR_KOTAK_MAKS_DP)
        )
    }
    var tinggiKotak by remember {
        mutableStateOf(
            prefsKotak.getFloat("tinggi_kotak_dp", TINGGI_KOTAK_DEFAULT_DP)
                .coerceIn(TINGGI_KOTAK_MIN_DP, TINGGI_KOTAK_MAKS_DP)
        )
    }
    // Galeri: foto label + kotak crop yang bisa digeser (ala v2.5).
    var fotoGaleri by remember { mutableStateOf<Bitmap?>(null) }
    var galeriZoom by remember { mutableStateOf(false) }
    var galeriMemindai by remember { mutableStateOf(false) }
    // Kotak crop galeri sebagai fraksi dari gambar yang tampil (0..1).
    var cropX by remember { mutableStateOf(0.11f) }
    var cropY by remember { mutableStateOf(0.4f) }
    var cropW by remember { mutableStateOf(0.78f) }
    var cropH by remember { mutableStateOf(0.2f) }
    var galeriMetrik by remember { mutableStateOf<GaleriMetrik?>(null) }
    var tampilBantuan by remember { mutableStateOf(false) }
    var tampilBantuanGaleri by remember { mutableStateOf(false) }

    val launcherGaleri = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            try {
                val bmp = muatBitmapGaleri(context, uri)
                withContext(Dispatchers.Main) {
                    fotoGaleri = bmp
                    galeriZoom = false
                    cropX = 0.11f
                    cropY = 0.4f
                    cropW = 0.78f
                    cropH = 0.2f
                }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Foto gagal dibaca", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun simpanUkuranKotak() {
        prefsKotak.edit()
            .putFloat("lebar_kotak_dp", lebarKotak)
            .putFloat("tinggi_kotak_dp", tinggiKotak)
            .apply()
    }

    LaunchedEffect(pesanBanner) {
        if (pesanBanner != null) {
            delay(2000)
            pesanBanner = null
        }
    }

    /** Deteksi dari kamera: cek duplikat dulu. Bila sudah ada → banner saja.
     *  Bila baru → tampilkan dialog konfirmasi (scan semi-manual).
     *  Tanpa jeda buatan — dialog terbuka memblokir deteksi berikutnya,
     *  jadi tidak perlu cooldown. */
    fun prosesScan(sn: String) {
        // Abaikan deteksi kamera selama tampilan galeri terbuka.
        if (fotoGaleri != null) return
        // Abaikan deteksi baru selama dialog konfirmasi masih terbuka.
        if (snMenungguKonfirmasi != null) return
        scope.launch {
            if (viewModel.cekDuplikat(sn)) {
                // Duplikat: tidak usah dialog, langsung banner kuning.
                bannerSukses = false
                pesanBanner = "SN ini sudah terscan"
            } else {
                snMenungguKonfirmasi = sn
            }
        }
    }

    /** Simpan SN setelah pengguna menekan OK di dialog konfirmasi. */
    fun konfirmasiSimpan(sn: String) {
        snMenungguKonfirmasi = null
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
                HasilScan.KOSONG -> {}
            }
        }
    }

    // Analyzer kamera dipakai ulang supaya zona deteksinya bisa mengikuti kotak di layar.
    val analyzer = remember { BarcodeAnalyzer { sn -> prosesScan(sn) } }

    // Saat galeri dibuka, lepas kamera supaya tidak terus memindai di latar belakang.
    // Saat galeri ditutup, AndroidView kamera masuk komposisi lagi dan kamera terikat ulang.
    LaunchedEffect(fotoGaleri) {
        if (fotoGaleri != null) {
            try {
                ProcessCameraProvider.getInstance(context).get().unbindAll()
            } catch (_: Exception) {}
        }
    }

    /** Pindai foto galeri: potong bitmap ke area kotak crop, lalu baca dengan ML Kit. */
    fun pindaiFotoGaleri() {
        val foto = fotoGaleri ?: return
        val m = galeriMetrik ?: return
        galeriMemindai = true
        scope.launch(Dispatchers.IO) {
            try {
                val skala = m.tampilW / foto.width
                val pusatX = m.offX + (cropX + cropW / 2f) * m.tampilW
                val pusatY = m.offY + (cropY + cropH / 2f) * m.tampilH
                fun keBitmap(px: Float, py: Float): Pair<Float, Float> {
                    // 1) Batalkan zoom (kalau aktif): titik layar -> titik sebelum zoom.
                    val qx = if (galeriZoom) pusatX + (px - pusatX) / 2f else px
                    val qy = if (galeriZoom) pusatY + (py - pusatY) / 2f else py
                    // 2) Batalkan Fit: (titik - offset) / skala -> piksel bitmap.
                    return ((qx - m.offX) / skala) to ((qy - m.offY) / skala)
                }
                val kiri = m.offX + cropX * m.tampilW
                val atas = m.offY + cropY * m.tampilH
                val kanan = kiri + cropW * m.tampilW
                val bawah = atas + cropH * m.tampilH
                val (bx1, by1) = keBitmap(kiri, atas)
                val (bx2, by2) = keBitmap(kanan, bawah)
                val cx = bx1.toInt().coerceIn(0, foto.width - 1)
                val cy = by1.toInt().coerceIn(0, foto.height - 1)
                val cw = (bx2 - bx1).toInt().coerceIn(20, foto.width - cx)
                val ch = (by2 - by1).toInt().coerceIn(20, foto.height - cy)
                val potong = Bitmap.createBitmap(foto, cx, cy, cw, ch)
                // Foto sudah bitmap software ARGB_8888 (dari muatBitmapGaleri),
                // jadi hasil potongnya juga software dan bisa langsung dibaca ML Kit.
                val pemindai = BarcodeScanning.getClient(
                    BarcodeScannerOptions.Builder()
                        .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
                        .build()
                )
                val hasil = Tasks.await(pemindai.process(InputImage.fromBitmap(potong, 0)))
                val sn = hasil.mapNotNull { (it.rawValue ?: it.displayValue)?.trim() }
                    .firstOrNull { FilterSn.valid(it) }
                withContext(Dispatchers.Main) {
                    galeriMemindai = false
                    if (sn != null) {
                        // SN masuk ke dialog konfirmasi yang sama seperti scan kamera.
                        snMenungguKonfirmasi = sn
                        fotoGaleri = null
                        galeriZoom = false
                    } else {
                        bunyiGagal(context)
                        Toast.makeText(
                            context,
                            "Tidak ada barcode SN di area kotak — geser/zoom kotaknya, atau ketik manual",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    galeriMemindai = false
                    bunyiGagal(context)
                    Toast.makeText(context, "Foto gagal dipindai: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // Dialog konfirmasi SN hasil scan kamera (scan semi-manual).
    if (snMenungguKonfirmasi != null) {
        val snDeteksi = snMenungguKonfirmasi!!
        AlertDialog(
            onDismissRequest = { snMenungguKonfirmasi = null },
            title = {
                Text(
                    text = "SN Terdeteksi",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column {
                    Text(
                        text = "Kode SN yang terbaca:",
                        fontSize = 13.sp,
                        color = Color.Gray
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = Color(0xFFE1F5FE),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = snDeteksi,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF01579B),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 14.dp, horizontal = 12.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Pastikan kode sudah benar, lalu tekan OK untuk menyimpan.",
                        fontSize = 13.sp,
                        color = Color(0xFF475569)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { konfirmasiSimpan(snDeteksi) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00A2B9))
                ) {
                    Text("OK — Simpan", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { snMenungguKonfirmasi = null }) {
                    Text("Scan Ulang")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = sesiAktif?.nama ?: "Scan SN ONT",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        maxLines = 1
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onKembali) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    if (hasFlash) {
                        IconButton(onClick = {
                            val target = !torchAktif
                            torchAktif = target
                            try {
                                cameraControl?.enableTorch(target)
                            } catch (_: Exception) {}
                        }) {
                            Icon(
                                painter = painterResource(
                                    if (torchAktif) R.drawable.ic_flash_on else R.drawable.ic_flash_off
                                ),
                                contentDescription = "Senter",
                                tint = if (torchAktif) Color(0xFFFFD100) else Color.White
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF005BAA),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(14.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF003E75))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Terscan di sesi ini:",
                            fontSize = 12.sp,
                            color = Color(0xFFB3E5FC)
                        )
                        Text(
                            text = "${scanAktif.size} SN",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                    val snTerakhir = scanAktif.firstOrNull()?.sn
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "SN Terakhir:",
                            fontSize = 12.sp,
                            color = Color(0xFFB3E5FC)
                        )
                        Text(
                            text = snTerakhir ?: "-",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFFD100)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (fotoGaleri != null) {
                // Galeri: foto label + kotak crop yang bisa digeser (ala v2.5).
                Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black)
                    ) {
                        val foto = fotoGaleri!!
                        val skalaFit = minOf(maxWidth.value / foto.width, maxHeight.value / foto.height)
                        val tampilW = foto.width * skalaFit
                        val tampilH = foto.height * skalaFit
                        val offX = (maxWidth.value - tampilW) / 2f
                        val offY = (maxHeight.value - tampilH) / 2f
                        val pusatCropX = offX + (cropX + cropW / 2f) * tampilW
                        val pusatCropY = offY + (cropY + cropH / 2f) * tampilH
                        SideEffect {
                            galeriMetrik = GaleriMetrik(offX, offY, tampilW, tampilH, maxWidth.value, maxHeight.value)
                        }
                        Image(
                            bitmap = foto.asImageBitmap(),
                            contentDescription = "Foto label",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    if (galeriZoom) {
                                        scaleX = 2f
                                        scaleY = 2f
                                        transformOrigin = TransformOrigin(
                                            (pusatCropX / maxWidth.value).coerceIn(0f, 1f),
                                            (pusatCropY / maxHeight.value).coerceIn(0f, 1f)
                                        )
                                    }
                                }
                        )
                        // Kotak crop: geser di dalam untuk pindah, seret sudut untuk ubah ukuran.
                        val kiriKotak = offX + cropX * tampilW
                        val atasKotak = offY + cropY * tampilH
                        val lebarKotakGaleri = cropW * tampilW
                        val tinggiKotakGaleri = cropH * tampilH
                        Box(
                            modifier = Modifier
                                .offset(kiriKotak.dp, atasKotak.dp)
                                .size(lebarKotakGaleri.dp, tinggiKotakGaleri.dp)
                                .border(3.dp, Color(0xFF00A2B9), RoundedCornerShape(12.dp))
                                .pointerInput(Unit) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        val dx = dragAmount.x / density / tampilW
                                        val dy = dragAmount.y / density / tampilH
                                        cropX = (cropX + dx).coerceIn(0f, 1f - cropW)
                                        cropY = (cropY + dy).coerceIn(0f, 1f - cropH)
                                    }
                                }
                        ) {
                            GagangSudutKotak(
                                align = Alignment.TopStart, sx = -1f, sy = -1f,
                                onSeret = { dx, dy, sx, sy ->
                                    if (sx < 0) {
                                        val geser = (dx / tampilW).coerceIn(-cropX, cropW - 0.1f)
                                        cropX += geser
                                        cropW -= geser
                                    } else {
                                        cropW = (cropW + dx / tampilW).coerceIn(0.1f, 1f - cropX)
                                    }
                                    if (sy < 0) {
                                        val geser = (dy / tampilH).coerceIn(-cropY, cropH - 0.1f)
                                        cropY += geser
                                        cropH -= geser
                                    } else {
                                        cropH = (cropH + dy / tampilH).coerceIn(0.1f, 1f - cropY)
                                    }
                                },
                                onSelesai = {}
                            )
                            GagangSudutKotak(
                                align = Alignment.TopEnd, sx = 1f, sy = -1f,
                                onSeret = { dx, dy, sx, sy ->
                                    if (sx < 0) {
                                        val geser = (dx / tampilW).coerceIn(-cropX, cropW - 0.1f)
                                        cropX += geser
                                        cropW -= geser
                                    } else {
                                        cropW = (cropW + dx / tampilW).coerceIn(0.1f, 1f - cropX)
                                    }
                                    if (sy < 0) {
                                        val geser = (dy / tampilH).coerceIn(-cropY, cropH - 0.1f)
                                        cropY += geser
                                        cropH -= geser
                                    } else {
                                        cropH = (cropH + dy / tampilH).coerceIn(0.1f, 1f - cropY)
                                    }
                                },
                                onSelesai = {}
                            )
                            GagangSudutKotak(
                                align = Alignment.BottomStart, sx = -1f, sy = 1f,
                                onSeret = { dx, dy, sx, sy ->
                                    if (sx < 0) {
                                        val geser = (dx / tampilW).coerceIn(-cropX, cropW - 0.1f)
                                        cropX += geser
                                        cropW -= geser
                                    } else {
                                        cropW = (cropW + dx / tampilW).coerceIn(0.1f, 1f - cropX)
                                    }
                                    if (sy < 0) {
                                        val geser = (dy / tampilH).coerceIn(-cropY, cropH - 0.1f)
                                        cropY += geser
                                        cropH -= geser
                                    } else {
                                        cropH = (cropH + dy / tampilH).coerceIn(0.1f, 1f - cropY)
                                    }
                                },
                                onSelesai = {}
                            )
                            GagangSudutKotak(
                                align = Alignment.BottomEnd, sx = 1f, sy = 1f,
                                onSeret = { dx, dy, sx, sy ->
                                    if (sx < 0) {
                                        val geser = (dx / tampilW).coerceIn(-cropX, cropW - 0.1f)
                                        cropX += geser
                                        cropW -= geser
                                    } else {
                                        cropW = (cropW + dx / tampilW).coerceIn(0.1f, 1f - cropX)
                                    }
                                    if (sy < 0) {
                                        val geser = (dy / tampilH).coerceIn(-cropY, cropH - 0.1f)
                                        cropY += geser
                                        cropH -= geser
                                    } else {
                                        cropH = (cropH + dy / tampilH).coerceIn(0.1f, 1f - cropY)
                                    }
                                },
                                onSelesai = {}
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { galeriZoom = !galeriZoom },
                            modifier = Modifier.weight(1f)
                        ) { Text(if (galeriZoom) "Zoom: Aktif" else "Zoom ke Kotak") }
                        Button(
                            onClick = { pindaiFotoGaleri() },
                            enabled = !galeriMemindai,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF005BAA)),
                            modifier = Modifier.weight(1f)
                        ) { Text(if (galeriMemindai) "Memindai..." else "Pindai Sekarang") }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = { tampilBantuanGaleri = true },
                            modifier = Modifier.weight(1f)
                        ) { Text("Cara pakai") }
                        TextButton(
                            onClick = { fotoGaleri = null; galeriZoom = false },
                            modifier = Modifier.weight(1f)
                        ) { Text("Batal", color = Color(0xFFC62828)) }
                    }
                }
            } else if (izinDiberikan) {
                // Kamera fullscreen, tapi hanya kotak bidik di tengah yang "terbuka"
                // (sisanya tertutup overlay hitam transparan).
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black)
                ) {
                    // Kotak tidak boleh lebih besar dari preview-nya.
                    val lebarEfektif = lebarKotak.coerceAtMost(maxWidth.value)
                    val tinggiEfektif = tinggiKotak.coerceAtMost(maxHeight.value * 0.8f)
                    // Tangkap ukuran preview ke val lokal supaya bisa dipakai
                    // di dalam lambda gagang seret (maxWidth/maxHeight tidak bisa
                    // diakses dari lambda yang disimpan sebagai parameter).
                    val previewLebar = maxWidth.value
                    val previewTinggi = maxHeight.value
                    // Zona deteksi analyzer mengikuti kotak yang tampil di layar.
                    SideEffect {
                        analyzer.kotakWFrac = (lebarEfektif / maxWidth.value).coerceIn(0.1f, 1f)
                        analyzer.kotakHFrac = (tinggiEfektif / maxHeight.value).coerceIn(0.05f, 1f)
                    }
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
                                            .setTargetResolution(Size(1280, 720))
                                            .setBackpressureStrategy(
                                                ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
                                            )
                                            .build()
                                            .also { analisis ->
                                                analisis.setAnalyzer(
                                                    ContextCompat.getMainExecutor(ctx),
                                                    analyzer
                                                )
                                            }
                                        provider.unbindAll()
                                        val camera = provider.bindToLifecycle(
                                            lifecycleOwner,
                                            CameraSelector.DEFAULT_BACK_CAMERA,
                                            preview,
                                            analysis
                                        )
                                        cameraControl = camera.cameraControl
                                        hasFlash = camera.cameraInfo.hasFlashUnit()
                                    } catch (_: Exception) {
                                        Toast.makeText(ctx, "Kamera gagal dibuka", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                ContextCompat.getMainExecutor(ctx)
                            )
                            previewView
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    // Overlay gelap transparan dengan lubang kotak bidik di tengah.
                    // Cara kerja: 4 persegi panjang gelap mengelilingi area kotak bidik.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                drawContent()
                                val kotakLebar = lebarEfektif.dp.toPx()
                                val kotakTinggi = tinggiEfektif.dp.toPx()
                                val kiri = (size.width - kotakLebar) / 2f
                                val kanan = kiri + kotakLebar
                                val atas = (size.height - kotakTinggi) / 2f
                                val bawah = atas + kotakTinggi
                                val warnaGelap = Color(0xCC000000)

                                // Atas
                                drawRect(
                                    color = warnaGelap,
                                    topLeft = androidx.compose.ui.geometry.Offset(0f, 0f),
                                    size = androidx.compose.ui.geometry.Size(size.width, atas)
                                )
                                // Bawah
                                drawRect(
                                    color = warnaGelap,
                                    topLeft = androidx.compose.ui.geometry.Offset(0f, bawah),
                                    size = androidx.compose.ui.geometry.Size(size.width, size.height - bawah)
                                )
                                // Kiri
                                drawRect(
                                    color = warnaGelap,
                                    topLeft = androidx.compose.ui.geometry.Offset(0f, atas),
                                    size = androidx.compose.ui.geometry.Size(kiri, kotakTinggi)
                                )
                                // Kanan
                                drawRect(
                                    color = warnaGelap,
                                    topLeft = androidx.compose.ui.geometry.Offset(kanan, atas),
                                    size = androidx.compose.ui.geometry.Size(size.width - kanan, kotakTinggi)
                                )
                            }
                    )

                    // Kotak bidik dengan border cyan PLN.
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(lebarEfektif.dp, tinggiEfektif.dp)
                            .border(3.dp, Color(0xFF00A2B9), RoundedCornerShape(12.dp))
                    )

                    // Sudut aksen (corner brackets), digambar pakai Canvas.
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(lebarEfektif.dp, tinggiEfektif.dp)
                            .drawWithContent {
                                drawContent()
                                val cornerLen = 28.dp.toPx()
                                val stroke = 4.dp.toPx()
                                val w = size.width
                                val h = size.height
                                val cyan = Color(0xFF00E5FF)

                                fun sudut(ox: Float, oy: Float, sx: Float, sy: Float) {
                                    // Garis horizontal sudut
                                    drawRect(
                                        color = cyan,
                                        topLeft = androidx.compose.ui.geometry.Offset(
                                            if (sx > 0) ox else ox - cornerLen,
                                            if (sy > 0) oy else oy - stroke
                                        ),
                                        size = androidx.compose.ui.geometry.Size(cornerLen, stroke)
                                    )
                                    // Garis vertikal sudut
                                    drawRect(
                                        color = cyan,
                                        topLeft = androidx.compose.ui.geometry.Offset(
                                            if (sx > 0) ox else ox - stroke,
                                            if (sy > 0) oy else oy - cornerLen
                                        ),
                                        size = androidx.compose.ui.geometry.Size(stroke, cornerLen)
                                    )
                                }

                                sudut(0f, 0f, 1f, 1f)                    // kiri-atas
                                sudut(w, 0f, -1f, 1f)                   // kanan-atas
                                sudut(0f, h, 1f, -1f)                   // kiri-bawah
                                sudut(w, h, -1f, -1f)                  // kanan-bawah

                            }
                    )

                    // Gagang seret di 4 sudut kotak (ala v2.5): seret untuk mengubah ukuran kotak.
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(lebarEfektif.dp, tinggiEfektif.dp)
                    ) {
                        GagangSudutKotak(
                            align = Alignment.TopStart, sx = -1f, sy = -1f,
                            onSeret = { dx, dy, sx, sy ->
                                lebarKotak = (lebarKotak + sx * dx * 2f).coerceIn(
                                    LEBAR_KOTAK_MIN_DP,
                                    minOf(LEBAR_KOTAK_MAKS_DP, previewLebar)
                                )
                                tinggiKotak = (tinggiKotak + sy * dy * 2f).coerceIn(
                                    TINGGI_KOTAK_MIN_DP,
                                    minOf(TINGGI_KOTAK_MAKS_DP, previewTinggi * 0.8f)
                                )
                            },
                            onSelesai = { simpanUkuranKotak() }
                        )
                        GagangSudutKotak(
                            align = Alignment.TopEnd, sx = 1f, sy = -1f,
                            onSeret = { dx, dy, sx, sy ->
                                lebarKotak = (lebarKotak + sx * dx * 2f).coerceIn(
                                    LEBAR_KOTAK_MIN_DP,
                                    minOf(LEBAR_KOTAK_MAKS_DP, previewLebar)
                                )
                                tinggiKotak = (tinggiKotak + sy * dy * 2f).coerceIn(
                                    TINGGI_KOTAK_MIN_DP,
                                    minOf(TINGGI_KOTAK_MAKS_DP, previewTinggi * 0.8f)
                                )
                            },
                            onSelesai = { simpanUkuranKotak() }
                        )
                        GagangSudutKotak(
                            align = Alignment.BottomStart, sx = -1f, sy = 1f,
                            onSeret = { dx, dy, sx, sy ->
                                lebarKotak = (lebarKotak + sx * dx * 2f).coerceIn(
                                    LEBAR_KOTAK_MIN_DP,
                                    minOf(LEBAR_KOTAK_MAKS_DP, previewLebar)
                                )
                                tinggiKotak = (tinggiKotak + sy * dy * 2f).coerceIn(
                                    TINGGI_KOTAK_MIN_DP,
                                    minOf(TINGGI_KOTAK_MAKS_DP, previewTinggi * 0.8f)
                                )
                            },
                            onSelesai = { simpanUkuranKotak() }
                        )
                        GagangSudutKotak(
                            align = Alignment.BottomEnd, sx = 1f, sy = 1f,
                            onSeret = { dx, dy, sx, sy ->
                                lebarKotak = (lebarKotak + sx * dx * 2f).coerceIn(
                                    LEBAR_KOTAK_MIN_DP,
                                    minOf(LEBAR_KOTAK_MAKS_DP, previewLebar)
                                )
                                tinggiKotak = (tinggiKotak + sy * dy * 2f).coerceIn(
                                    TINGGI_KOTAK_MIN_DP,
                                    minOf(TINGGI_KOTAK_MAKS_DP, previewTinggi * 0.8f)
                                )
                            },
                            onSelesai = { simpanUkuranKotak() }
                        )
                    }

                    // Petunjuk di bawah kotak.
                    Surface(
                        color = Color(0x99000000),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp)
                    ) {
                        Text(
                            text = "Arahkan barcode SN ke tengah kotak",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }

                DisposableEffect(Unit) {
                    onDispose {
                        try {
                            if (torchAktif) {
                                cameraControl?.enableTorch(false)
                            }
                            ProcessCameraProvider.getInstance(context).get().unbindAll()
                        } catch (_: Exception) {}
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(Color(0xFFF1F5F9), RoundedCornerShape(14.dp))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Izin kamera ditolak. Scan barcode membutuhkan kamera.",
                            textAlign = TextAlign.Center,
                            color = Color(0xFF334155)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { launcherIzin.launch(Manifest.permission.CAMERA) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF005BAA))
                        ) {
                            Text("Izinkan Kamera")
                        }
                    }
                }
            }

            // Unggah foto dari galeri + bantuan (ala v2.5). Kotak kamera kini
            // diatur dengan menyeret sudutnya, bukan lewat dialog.
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { launcherGaleri.launch("image/*") },
                    modifier = Modifier.weight(1f)
                ) { Text("Unggah Foto") }
                OutlinedButton(
                    onClick = { tampilBantuan = true },
                    modifier = Modifier.weight(1f)
                ) { Text("Bantuan") }
            }
            Text(
                text = "Seret sudut kotak untuk mengubah ukurannya.",
                fontSize = 12.sp,
                color = Color.Gray,
                modifier = Modifier.padding(top = 6.dp)
            )

            AnimatedVisibility(
                visible = pesanBanner != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = if (bannerSukses) Color(0xFF2E7D32) else Color(0xFFF57F17),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = pesanBanner ?: "",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Input Manual (Cadangan)",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = Color(0xFF475569)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = inputManual,
                    onValueChange = { inputManual = it },
                    placeholder = { Text("Ketik SN ONT manual...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        val sn = inputManual.trim()
                        if (sn.isNotEmpty()) {
                            // Input manual: langsung simpan (memang sudah diketik tangan).
                            konfirmasiSimpan(sn)
                            inputManual = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00A2B9))
                ) {
                    Text("Simpan", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onSudahi,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text("Sudahi Scan", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    // Dialog bantuan scan (teks dari v2.5).
    if (tampilBantuan) {
        AlertDialog(
            onDismissRequest = { tampilBantuan = false },
            title = { Text("Bantuan Scan", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "1. Scan kamera\n2. Atur kotak\n3. Lampu Flash\n4. Pindai Gambar\n5. Hanya barcode di dalam kotak yang terbaca\n6. SN yang sudah terscan di sesi ini tidak akan tersimpan dua kali\n7. Input Manual"
                )
            },
            confirmButton = {
                TextButton(onClick = { tampilBantuan = false }) { Text("Tutup") }
            }
        )
    }

    // Dialog cara pakai galeri (teks dari v2.5).
    if (tampilBantuanGaleri) {
        AlertDialog(
            onDismissRequest = { tampilBantuanGaleri = false },
            title = { Text("Pindai Gambar", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Pilih foto label dari galeri, geser kotak crop ke barcode SN-nya. Kalau barcode masih kecil, tekan Zoom ke Kotak untuk memperbesar area itu lalu rapikan kotaknya lagi, lalu tekan Pindai Sekarang; SN di foto masuk ke sesi yang sedang berjalan. Kalau foto gagal terbaca (ada bunyi gagal), ketik SN-nya lewat Input Manual."
                )
            },
            confirmButton = {
                TextButton(onClick = { tampilBantuanGaleri = false }) { Text("Tutup") }
            }
        )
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
    var kataKunci by remember { mutableStateOf("") }

    val scanTerurut: List<ScanItem> = remember(scanAktif) { scanAktif.reversed() }

    val scanHasilFilter = remember(scanTerurut, kataKunci) {
        val q = kataKunci.trim()
        if (q.isEmpty()) scanTerurut else scanTerurut.filter { it.sn.contains(q, ignoreCase = true) }
    }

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
                title = {
                    Text(
                        text = sesiAktif?.nama ?: "Detail Sesi",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        maxLines = 1
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onKembali) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF005BAA),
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
                CircularProgressIndicator(color = Color(0xFF005BAA))
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(14.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                shape = RoundedCornerShape(10.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "${formatTanggal(sesi.mulaiPada)} - ${scanAktif.size} SN",
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF334155),
                        fontSize = 14.sp
                    )
                    if (sesi.catatan.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Catatan: ${sesi.catatan}",
                            fontSize = 13.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = { salinTeks(bernomor = true) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF005BAA)),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Salin Bernomor", fontSize = 13.sp) }

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = { exportKeFile(xlsx = true) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E88E5)),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Export Excel (.xlsx)", fontSize = 13.sp) }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onLanjutScan,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00A2B9)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("Lanjut Scan") }

                OutlinedButton(
                    onClick = { tampilDialogHapus = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC62828)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("Hapus Sesi") }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = kataKunci,
                onValueChange = { kataKunci = it },
                placeholder = { Text("Cari SN di sesi ini...") },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = "Cari", tint = Color.Gray)
                },
                trailingIcon = {
                    if (kataKunci.isNotEmpty()) {
                        IconButton(onClick = { kataKunci = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Hapus")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Daftar SN (${scanHasilFilter.size} dari ${scanTerurut.size})",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = Color(0xFF334155)
            )
            Spacer(modifier = Modifier.height(6.dp))

            if (scanHasilFilter.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (kataKunci.isEmpty()) "Belum ada SN di sesi ini." else "SN \"$kataKunci\" tidak ditemukan.",
                        color = Color.Gray
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(scanHasilFilter, key = { it.id }) { item ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.sn,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = Color(0xFF0F172A)
                                    )
                                    Text(
                                        text = formatWaktuScan(item.waktuScan),
                                        fontSize = 12.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                                IconButton(onClick = { viewModel.hapusScan(item) }) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = "Hapus SN",
                                        tint = Color(0xFFEF4444)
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
                    "Sesi \"${sesi?.nama}\" beserta ${scanAktif.size} SN di dalamnya akan dihapus permanen."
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
