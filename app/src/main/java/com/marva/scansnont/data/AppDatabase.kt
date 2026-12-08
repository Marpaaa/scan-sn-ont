package com.marva.scansnont.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Satu sesi scan. Satu sesi berisi banyak SN ONT yang discan
 * berurutan sampai pengguna menekan "Sudahi Scan".
 */
@Entity(tableName = "scan_sessions")
data class ScanSession(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val nama: String,
    val catatan: String = "",
    /** Waktu mulai sesi, epoch millis. */
    val mulaiPada: Long,
    /** Waktu sesi diakhiri, epoch millis. Null selama sesi masih berjalan. */
    val selesaiPada: Long? = null,
    val selesai: Boolean = false
)

/**
 * Satu SN ONT hasil scan di dalam sebuah sesi.
 * Dihapus otomatis (CASCADE) bila sesi induknya dihapus.
 */
@Entity(
    tableName = "scan_items",
    foreignKeys = [
        ForeignKey(
            entity = ScanSession::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class ScanItem(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val sessionId: Long,
    val sn: String,
    /** Waktu scan, epoch millis. */
    val waktuScan: Long
)

@Dao
interface ScanDao {

    // ---- Sesi ----

    @Insert
    suspend fun insertSession(session: ScanSession): Long

    @Update
    suspend fun updateSession(session: ScanSession)

    @Query("SELECT * FROM scan_sessions ORDER BY mulaiPada DESC")
    fun getAllSessions(): Flow<List<ScanSession>>

    @Query("SELECT * FROM scan_sessions WHERE id = :id")
    fun getSessionById(id: Long): Flow<ScanSession?>

    @Query("SELECT * FROM scan_sessions WHERE id = :id")
    suspend fun getSessionByIdOnce(id: Long): ScanSession?

    @Delete
    suspend fun deleteSession(session: ScanSession)

    @Query("DELETE FROM scan_sessions WHERE id IN (:ids)")
    suspend fun deleteSessionsByIds(ids: List<Long>)

    // ---- Item scan ----

    @Insert
    suspend fun insertScan(item: ScanItem): Long

    /**
     * Daftar SN dalam satu sesi, yang terbaru di atas.
     */
    @Query("SELECT * FROM scan_items WHERE sessionId = :sessionId ORDER BY waktuScan DESC, id DESC")
    fun getScansBySession(sessionId: Long): Flow<List<ScanItem>>

    @Query("SELECT * FROM scan_items WHERE sessionId = :sessionId ORDER BY waktuScan ASC, id ASC")
    suspend fun getScansBySessionOnce(sessionId: Long): List<ScanItem>

    @Query("SELECT COUNT(*) FROM scan_items WHERE sessionId = :sessionId")
    suspend fun countScansBySession(sessionId: Long): Int

    @Delete
    suspend fun deleteScan(item: ScanItem)

    @Query("DELETE FROM scan_items WHERE sessionId = :sessionId")
    suspend fun deleteScansBySession(sessionId: Long)

    /**
     * Cek duplikat SN di dalam satu sesi.
     * Perbandingan case-insensitive; pemanggil wajib sudah melakukan
     * trim() pada [sn] sebelum memanggil fungsi ini, supaya spasi
     * di awal/akhir tidak dianggap SN yang berbeda.
     * Mengembalikan jumlah baris yang cocok (0 = belum ada).
     */
    @Query(
        "SELECT COUNT(*) FROM scan_items " +
            "WHERE sessionId = :sessionId AND UPPER(sn) = UPPER(:sn)"
    )
    suspend fun countDuplicate(sessionId: Long, sn: String): Int
}

@Database(
    entities = [ScanSession::class, ScanItem::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun scanDao(): ScanDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "scan_sn_ont.db"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
