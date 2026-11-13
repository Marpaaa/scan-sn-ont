package com.marva.scansnont.export

import android.content.Context
import android.os.Environment
import com.marva.scansnont.data.ScanItem
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Export hasil scan ke file .xlsx ASLI dan .csv.
 *
 * File .xlsx dibuat TANPA Apache POI (terlalu berat untuk aplikasi
 * sekecil ini). Sebagai gantinya file .xlsx ditulis langsung sebagai
 * arsip ZIP berisi bagian-bagian Office Open XML yang wajib ada:
 *   [Content_Types].xml
 *   _rels/.rels
 *   xl/workbook.xml
 *   xl/_rels/workbook.xml.rels
 *   xl/worksheets/sheet1.xml
 *   xl/styles.xml
 *   xl/sharedStrings.xml
 * Hasilnya adalah file .xlsx yang valid dan bisa dibuka di
 * Microsoft Excel maupun Google Sheets.
 *
 * Kolom export: No | SN ONT | Waktu Scan | Sesi
 * Baris data diurutkan sesuai urutan [items] yang diberikan
 * (pemanggil sebaiknya mengurutkan dari yang terlama ke terbaru,
 * supaya kolom No urut dengan waktu scan).
 */
object ExcelExporter {

    private val formatWaktu = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale("id", "ID"))
    private val formatNamaFile = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    /** Nama file yang aman: hanya huruf, angka, titik, garis bawah, dan strip. */
    private fun namaFileAman(namaSesi: String): String {
        val bersih = namaSesi.trim()
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .trim('_')
            .take(40)
            .ifBlank { "Sesi" }
        return "Scan_SN_ONT_${bersih}_${formatNamaFile.format(Date())}"
    }

    private fun folderExport(context: Context): File {
        val folder = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
            ?: File(context.cacheDir, "export")
        if (!folder.exists()) folder.mkdirs()
        return folder
    }

    private fun escapeXml(teks: String): String {
        return teks
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }

    /**
     * Export ke .xlsx asli. Mengembalikan [File] hasil export yang
     * tersimpan di Documents (getExternalFilesDir) atau cacheDir
     * bila penyimpanan eksternal tidak tersedia.
     */
    fun exportXlsx(context: Context, namaSesi: String, items: List<ScanItem>): File {
        val file = File(folderExport(context), namaFileAman(namaSesi) + ".xlsx")

        // ---- Kumpulkan shared strings (semua teks hanya ditulis sekali) ----
        val strings = mutableListOf<String>()
        val indeks = LinkedHashMap<String, Int>()
        fun indeksString(teks: String): Int {
            return indeks.getOrPut(teks) {
                strings.add(teks)
                strings.size - 1
            }
        }

        val headerNo = "No"
        val headerSn = "SN ONT"
        val headerWaktu = "Waktu Scan"
        val headerSesi = "Sesi"
        val idxHeaderNo = indeksString(headerNo)
        val idxHeaderSn = indeksString(headerSn)
        val idxHeaderWaktu = indeksString(headerWaktu)
        val idxHeaderSesi = indeksString(headerSesi)

        // Hitung dulu indeks string tiap baris data.
        data class Baris(val no: Int, val idxSn: Int, val idxWaktu: Int, val idxSesi: Int)
        val barisData = items.mapIndexed { posisi, item ->
            Baris(
                no = posisi + 1,
                idxSn = indeksString(item.sn),
                idxWaktu = indeksString(formatWaktu.format(Date(item.waktuScan))),
                idxSesi = indeksString(namaSesi)
            )
        }

        // ---- [Content_Types].xml ----
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/><Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/></Types>"""

        // ---- _rels/.rels ----
        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>"""

        // ---- xl/workbook.xml ----
        val workbook = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Hasil Scan" sheetId="1" r:id="rId1"/></sheets></workbook>"""

        // ---- xl/_rels/workbook.xml.rels ----
        val workbookRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/><Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings" Target="sharedStrings.xml"/></Relationships>"""

        // ---- xl/styles.xml (font tebal + latar biru untuk baris header) ----
        val styles = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/><color rgb="FFFFFFFF"/></font></fonts><fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FF4472C4"/><bgColor rgb="FF4472C4"/></patternFill></fill></fills><borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="2"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""

        // ---- xl/sharedStrings.xml ----
        // count = jumlah total referensi string (4 header + 3 per baris data),
        // uniqueCount = jumlah string yang berbeda.
        val totalReferensiString = 4 + barisData.size * 3
        val sharedStrings = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="$totalReferensiString" uniqueCount="${strings.size}">""")
            for (teks in strings) {
                append("<si><t xml:space=\"preserve\">")
                append(escapeXml(teks))
                append("</t></si>")
            }
            append("</sst>")
        }

        // ---- xl/worksheets/sheet1.xml ----
        val sheet = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            append("""<cols><col min="1" max="1" width="6" bestFit="1"/><col min="2" max="2" width="28" bestFit="1"/><col min="3" max="3" width="22" bestFit="1"/><col min="4" max="4" width="30" bestFit="1"/></cols>""")
            append("<sheetData>")
            // Baris header (baris 1), gaya s="1" = header tebal berlatar biru.
            append("""<row r="1">""")
            append("""<c r="A1" t="s" s="1"><v>$idxHeaderNo</v></c>""")
            append("""<c r="B1" t="s" s="1"><v>$idxHeaderSn</v></c>""")
            append("""<c r="C1" t="s" s="1"><v>$idxHeaderWaktu</v></c>""")
            append("""<c r="D1" t="s" s="1"><v>$idxHeaderSesi</v></c>""")
            append("</row>")
            // Baris data, mulai baris 2. Kolom No ditulis sebagai angka.
            for (baris in barisData) {
                val r = baris.no + 1
                append("""<row r="$r">""")
                append("""<c r="A$r"><v>${baris.no}</v></c>""")
                append("""<c r="B$r" t="s"><v>${baris.idxSn}</v></c>""")
                append("""<c r="C$r" t="s"><v>${baris.idxWaktu}</v></c>""")
                append("""<c r="D$r" t="s"><v>${baris.idxSesi}</v></c>""")
                append("</row>")
            }
            append("</sheetData>")
            append("</worksheet>")
        }

        // ---- Tulis semua bagian ke dalam arsip ZIP (.xlsx) ----
        ZipOutputStream(FileOutputStream(file)).use { zip ->
            fun tambah(namaEntri: String, isi: String) {
                zip.putNextEntry(ZipEntry(namaEntri))
                zip.write(isi.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            tambah("[Content_Types].xml", contentTypes)
            tambah("_rels/.rels", rels)
            tambah("xl/workbook.xml", workbook)
            tambah("xl/_rels/workbook.xml.rels", workbookRels)
            tambah("xl/worksheets/sheet1.xml", sheet)
            tambah("xl/styles.xml", styles)
            tambah("xl/sharedStrings.xml", sharedStrings)
        }
        return file
    }

    /**
     * Export cadangan ke .csv (UTF-8, pemisah koma).
     * Sel yang mengandung koma, tanda petik, atau baris baru
     * dibungkus tanda petik ganda dan petiknya digandakan.
     */
    fun exportCsv(context: Context, namaSesi: String, items: List<ScanItem>): File {
        val file = File(folderExport(context), namaFileAman(namaSesi) + ".csv")
        val isi = buildString {
            append("No,SN ONT,Waktu Scan,Sesi\n")
            items.forEachIndexed { posisi, item ->
                append(posisi + 1).append(",")
                append(selCsv(item.sn)).append(",")
                append(selCsv(formatWaktu.format(Date(item.waktuScan)))).append(",")
                append(selCsv(namaSesi)).append("\n")
            }
        }
        file.writeText(isi, Charsets.UTF_8)
        return file
    }

    private fun selCsv(teks: String): String {
        return if (teks.contains(',') || teks.contains('"') || teks.contains('\n')) {
            "\"" + teks.replace("\"", "\"\"") + "\""
        } else {
            teks
        }
    }
}
