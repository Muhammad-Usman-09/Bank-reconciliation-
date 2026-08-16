package com.example.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.example.data.model.DocumentSource
import com.example.data.model.ReconciliationCategory
import com.example.data.model.ReconciliationItem
import com.example.data.model.ReconciliationSession
import com.example.data.model.TransactionEntry
import com.example.data.model.TransactionType
import kotlinx.coroutines.flow.Flow

class Converters {
    @TypeConverter
    fun fromDocumentSource(value: DocumentSource): String = value.name

    @TypeConverter
    fun toDocumentSource(value: String): DocumentSource = DocumentSource.valueOf(value)

    @TypeConverter
    fun fromTransactionType(value: TransactionType): String = value.name

    @TypeConverter
    fun toTransactionType(value: String): TransactionType = TransactionType.valueOf(value)

    @TypeConverter
    fun fromReconciliationCategory(value: ReconciliationCategory): String = value.name

    @TypeConverter
    fun toReconciliationCategory(value: String): ReconciliationCategory = ReconciliationCategory.valueOf(value)
}

@Dao
interface ReconciliationDao {
    @Query("SELECT * FROM reconciliation_sessions ORDER BY timestamp DESC")
    fun getAllSessions(): Flow<List<ReconciliationSession>>

    @Query("SELECT * FROM reconciliation_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: String): ReconciliationSession?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ReconciliationSession)

    @Query("DELETE FROM reconciliation_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: String)

    @Query("SELECT * FROM transaction_entries WHERE sessionId = :sessionId")
    suspend fun getEntriesForSession(sessionId: String): List<TransactionEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntries(entries: List<TransactionEntry>)

    @Query("SELECT * FROM reconciliation_results WHERE sessionId = :sessionId")
    suspend fun getResultsForSession(sessionId: String): List<ReconciliationItem>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertResults(results: List<ReconciliationItem>)
}

@Database(
    entities = [
        ReconciliationSession::class,
        TransactionEntry::class,
        ReconciliationItem::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun reconciliationDao(): ReconciliationDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "ptv_reconciliation.db"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
