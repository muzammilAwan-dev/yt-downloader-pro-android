package io.github.muzammilawan.clipharbor.download

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import io.github.muzammilawan.clipharbor.core.ErrorCode
import io.github.muzammilawan.clipharbor.core.HealthStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** Slice P2-4: storage and a real 1 -> 2 migration through Room's own schema check (Robolectric, SDK 35, no device). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExtractionHealthStoreTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private var database: TaskDatabase? = null

    @After
    fun close() {
        database?.close()
        context.deleteDatabase("migrate.db")
    }

    private fun inMemory(): TaskDatabase = Room.inMemoryDatabaseBuilder(context, TaskDatabase::class.java)
        .allowMainThreadQueries().setQueryExecutor(Runnable::run).setTransactionExecutor(Runnable::run).build()
        .also { database = it }

    @Test
    fun repeatedEngineFailuresDegradeAndASuccessRecovers() = runBlocking {
        var now = 1_000_000L
        val store = ExtractionHealthStore(inMemory().extractionOutcomes()) { now }
        assertEquals(HealthStatus.OK, store.status().first())
        repeat(5) {
            now += 1_000
            store.record(false, ErrorCode.FORMATS_WITHHELD)
        }
        assertEquals(HealthStatus.DEGRADED, store.status().first())
        now += 1_000
        store.record(true)
        assertEquals(HealthStatus.OK, store.status().first())
    }

    @Test
    fun onlyTheNewestFiftyRowsAreKeptAndNoSuccessCarriesACode() = runBlocking {
        var now = 1_000_000L
        val dao = inMemory().extractionOutcomes()
        val store = ExtractionHealthStore(dao) { now }
        repeat(60) {
            now += 1_000
            store.record(it % 2 == 0, ErrorCode.ENGINE_OUTDATED)
        }
        val rows = dao.recent(500)
        assertEquals(50, rows.size)
        assertEquals(now, rows.first().atMs)
        assertTrue(rows.filter { it.ok }.all { it.code == null })
    }

    private fun schema(version: Int): JSONObject {
        val dir = File("schemas/io.github.muzammilawan.clipharbor.download.TaskDatabase")
        return JSONObject(File(dir, "$version.json").readText()).getJSONObject("database")
    }

    /** Builds a version-1 database file exactly as Room 1 did, from the exported schema. */
    private fun createVersion1(): File {
        val db = schema(1)
        val statements = buildList {
            val entities = db.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                add(entity.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName")))
            }
            val setup = db.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) add(setup.getString(i))
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context).name("migrate.db")
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) = statements.forEach { db.execSQL(it) }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                }).build(),
        )
        helper.writableDatabase.use { db ->
            db.execSQL(
                "INSERT INTO tasks (id, sourceUrl, title, phase, createdAt, updatedAt, revision) " +
                    "VALUES ('t1', 'https://example.com/v', 'Kept', 'STAGED', 1, 1, 1)",
            )
        }
        helper.close()
        return context.getDatabasePath("migrate.db")
    }

    @Test
    fun migrationKeepsTasksAndAddsTheOutcomeTable() = runBlocking {
        createVersion1()
        val db = Room.databaseBuilder(context, TaskDatabase::class.java, "migrate.db")
            .addMigrations(MIGRATION_1_2).allowMainThreadQueries().build().also { database = it }
        val tasks = db.tasks().all()
        assertEquals(listOf("t1"), tasks.map { it.id })
        assertEquals("Kept", tasks.single().title)
        db.extractionOutcomes().insert(ExtractionOutcomeEntity(atMs = 5, ok = false, code = "ENGINE_OUTDATED"))
        assertEquals(ErrorCode.ENGINE_OUTDATED, db.extractionOutcomes().recent(1).single().outcome().code)
    }

    @Test
    fun migrationSqlMatchesTheExportedVersion2Schema() {
        val entities = schema(2).getJSONArray("entities")
        val outcome = (0 until entities.length()).map { entities.getJSONObject(it) }
            .single { it.getString("tableName") == "extraction_outcomes" }
        val expected = outcome.getString("createSql").replace("\${TABLE_NAME}", "extraction_outcomes")
        val captured = mutableListOf<String>()
        val recorder = object : SupportSQLiteDatabase by throwingDatabase() {
            override fun execSQL(sql: String) {
                captured += sql
            }
        }
        MIGRATION_1_2.migrate(recorder)
        assertEquals(listOf(expected), captured)
    }

    @Test
    fun withoutTheMigrationAVersion1FileIsRefusedNeverWiped() {
        createVersion1()
        val db = Room.databaseBuilder(context, TaskDatabase::class.java, "migrate.db").allowMainThreadQueries().build()
            .also { database = it }
        try {
            db.openHelper.writableDatabase
            fail("expected a missing-migration error")
        } catch (expected: IllegalStateException) {
            assertNotNull(expected.message)
            assertTrue(expected.message.orEmpty().contains("migration"))
        }
    }

    private fun throwingDatabase(): SupportSQLiteDatabase = java.lang.reflect.Proxy.newProxyInstance(
        javaClass.classLoader,
        arrayOf(SupportSQLiteDatabase::class.java),
    ) { _, method, _ -> error("unexpected call ${method.name}") } as SupportSQLiteDatabase
}
