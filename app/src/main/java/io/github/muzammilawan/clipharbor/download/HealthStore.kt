package io.github.muzammilawan.clipharbor.download

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.muzammilawan.clipharbor.core.ErrorCode
import io.github.muzammilawan.clipharbor.core.ExtractionHealth
import io.github.muzammilawan.clipharbor.core.ExtractionOutcome
import io.github.muzammilawan.clipharbor.core.HealthStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Room row for [ExtractionOutcome]: a time, a yes/no and an error code name. Never a link or title. */
@Entity(tableName = "extraction_outcomes")
data class ExtractionOutcomeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val atMs: Long,
    val ok: Boolean,
    val code: String?,
) {
    fun outcome() = ExtractionOutcome(atMs, ok, code?.let { name -> ErrorCode.entries.firstOrNull { it.name == name } })
}

@Dao
abstract class ExtractionOutcomeDao {
    @Insert
    abstract suspend fun insert(row: ExtractionOutcomeEntity)

    @Query("SELECT * FROM extraction_outcomes ORDER BY atMs DESC, id DESC LIMIT :limit")
    abstract fun observeRecent(limit: Int): Flow<List<ExtractionOutcomeEntity>>

    @Query("SELECT * FROM extraction_outcomes ORDER BY atMs DESC, id DESC LIMIT :limit")
    abstract suspend fun recent(limit: Int): List<ExtractionOutcomeEntity>

    @Query("DELETE FROM extraction_outcomes WHERE id NOT IN (SELECT id FROM extraction_outcomes ORDER BY atMs DESC, id DESC LIMIT :keep)")
    abstract suspend fun trim(keep: Int)
}

/** Database version 1 -> 2: adds the outcome table. Existing task rows are untouched. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `extraction_outcomes` " +
                "(`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `atMs` INTEGER NOT NULL, `ok` INTEGER NOT NULL, `code` TEXT)",
        )
    }
}

class ExtractionHealthStore(private val dao: ExtractionOutcomeDao, private val clockMs: () -> Long = System::currentTimeMillis) {
    suspend fun record(ok: Boolean, code: ErrorCode? = null) {
        dao.insert(ExtractionOutcomeEntity(atMs = clockMs(), ok = ok, code = if (ok) null else code?.name))
        dao.trim(KEEP)
    }

    /** Re-evaluated whenever an outcome is recorded; the 7-day expiry is applied on the next change or app start. */
    fun status(): Flow<HealthStatus> = dao.observeRecent(KEEP)
        .map { rows -> ExtractionHealth.evaluate(rows.map { it.outcome() }, clockMs()) }
        .distinctUntilChanged()

    private companion object {
        const val KEEP = 50
    }
}
