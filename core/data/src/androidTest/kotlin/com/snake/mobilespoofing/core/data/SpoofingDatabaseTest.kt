package com.snake.mobilespoofing.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.GeoPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs against the real Android SQLite implementation, unlike the JVM tests in this module.
 *
 * It is the only test that proves the Room-generated schema, the auto-generated primary key and
 * the invalidation-tracked Flow actually work at runtime.
 */
@RunWith(AndroidJUnit4::class)
class SpoofingDatabaseTest {

    private lateinit var database: SpoofingDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, SpoofingDatabase::class.java).build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun daoInsertsOrdersAndDeletes() = runBlocking {
        val dao = database.favoriteDao()
        dao.insert(
            FavoriteLocationEntity(
                name = "older",
                latitude = 1.0,
                longitude = 2.0,
                coordType = "WGS84",
                createdAt = 1L,
            ),
        )
        dao.insert(
            FavoriteLocationEntity(
                name = "newer",
                latitude = 3.0,
                longitude = 4.0,
                coordType = "WGS84",
                createdAt = 2L,
            ),
        )

        val rows = dao.observeAll().first()
        assertEquals(listOf("newer", "older"), rows.map { it.name })
        // autoGenerate: id=0 in the entity becomes NULL in SQL and SQLite assigns the rowid.
        assertTrue(rows.all { it.id > 0 })

        dao.deleteById(rows.first { it.name == "older" }.id)
        assertEquals(listOf("newer"), dao.observeAll().first().map { it.name })
    }

    @Test
    fun daoOrdersByCreatedAtThenIdDescending() = runBlocking {
        val dao = database.favoriteDao()
        // Same createdAt millisecond: the id tie-breaker must decide, newest row first.
        listOf("first", "second", "third").forEach { name ->
            dao.insert(
                FavoriteLocationEntity(
                    name = name,
                    latitude = 1.0,
                    longitude = 2.0,
                    coordType = "WGS84",
                    createdAt = 5L,
                ),
            )
        }

        assertEquals(
            listOf("third", "second", "first"),
            dao.observeAll().first().map { it.name },
        )
    }

    @Test
    fun repositoryRoundTripsAFavorite() = runBlocking {
        val repository = FavoriteRepository(database.favoriteDao())
        val point = GeoPoint(39.9042, 116.4074, CoordType.WGS84)

        repository.save("office", point)
        val items = repository.observeAll().first()

        assertEquals(1, items.size)
        assertEquals("office", items.single().name)
        assertEquals(point, items.single().point)
    }

    @Test
    fun fileBackedDatabaseOpensAndPersists() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase(DATABASE_NAME)
        val fileDatabase = SpoofingDatabase.create(context)
        try {
            fileDatabase.favoriteDao().insert(
                FavoriteLocationEntity(
                    name = "persisted",
                    latitude = 39.9042,
                    longitude = 116.4074,
                    coordType = "WGS84",
                ),
            )
            val rows = fileDatabase.favoriteDao().observeAll().first()
            assertEquals(listOf("persisted"), rows.map { it.name })
        } finally {
            fileDatabase.close()
            context.deleteDatabase(DATABASE_NAME)
        }
    }

    @Test
    fun scenarioDaoInsertsObservesUpdatesAndDeletes() = runBlocking {
        val dao = database.scenarioDao()
        val firstId = dao.insert(
            ScenarioEntity(
                name = "older",
                mode = "STATIC",
                waypointsJson = "[[32.4698,119.9402]]",
                updatedAt = 100L,
            ),
        )
        val secondId = dao.insert(
            ScenarioEntity(
                name = "newer",
                mode = "ROUTE",
                waypointsJson = "[[31.2304,121.4737]]",
                updatedAt = 200L,
            ),
        )
        assertTrue(firstId > 0)
        assertTrue(secondId > 0)

        // updated_at DESC decides the order even though "older" has the smaller id.
        assertEquals(listOf("newer", "older"), dao.observeAll().first().map { it.name })
        assertEquals("older", dao.getById(firstId)?.name)

        val loaded = dao.getById(firstId)!!
        assertEquals("STATIC", loaded.mode)
        assertEquals("[[32.4698,119.9402]]", loaded.waypointsJson)
        assertEquals("MANUAL", loaded.source)
        assertEquals("", loaded.note)
        assertNull(loaded.speedName)
        assertNull(loaded.endBehavior)

        dao.update(loaded.copy(name = "renamed", updatedAt = 300L))
        assertEquals("renamed", dao.getById(firstId)?.name)
        assertEquals(listOf("renamed", "newer"), dao.observeAll().first().map { it.name })

        dao.deleteById(secondId)
        assertEquals(listOf("renamed"), dao.observeAll().first().map { it.name })

        dao.deleteAll()
        assertTrue(dao.observeAll().first().isEmpty())
    }

    @Test
    fun scenarioDaoUsesIdAsTieBreakerForEqualUpdatedAt() = runBlocking {
        val dao = database.scenarioDao()
        listOf("first", "second", "third").forEach { name ->
            dao.insert(
                ScenarioEntity(
                    name = name,
                    mode = "STATIC",
                    waypointsJson = "[]",
                    updatedAt = 5L,
                ),
            )
        }

        assertEquals(
            listOf("third", "second", "first"),
            dao.observeAll().first().map { it.name },
        )
    }

    @Test
    fun runRecordDaoInsertsOrdersDeletesAndClears() = runBlocking {
        val dao = database.runRecordDao()
        val firstId = dao.insert(
            RunRecordEntity(scenarioName = "morning", mode = "STATIC", startedAt = 10L),
        )
        val secondId = dao.insert(
            RunRecordEntity(scenarioName = "evening", mode = "ROUTE", startedAt = 20L),
        )
        assertTrue(firstId > 0)
        assertTrue(secondId > 0)

        val rows = dao.observeAll().first()
        assertEquals(listOf("evening", "morning"), rows.map { it.scenarioName })
        assertEquals("STOPPED", rows.last().outcome)
        assertEquals(0L, rows.last().endedAt)
        assertEquals(0L, rows.last().durationMs)
        assertEquals("", dao.getById(firstId)?.note)
        assertEquals("morning", dao.getById(firstId)?.scenarioName)

        dao.deleteById(firstId)
        assertEquals(listOf("evening"), dao.observeAll().first().map { it.scenarioName })

        dao.clearAll()
        assertTrue(dao.observeAll().first().isEmpty())
    }

    /**
     * Builds a real version-1 SQLite file by hand (the exact 1.json schema) and opens it through
     * [SpoofingDatabase.create], which must run [SpoofingDatabase.MIGRATION_1_2]. Room validates
     * the resulting schema itself, so this also proves the migration SQL matches the entities.
     */
    @Test
    fun migration1To2KeepsFavoritesAndCreatesNewTables() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase(DATABASE_NAME)

        val v1 = context.openOrCreateDatabase(DATABASE_NAME, Context.MODE_PRIVATE, null)
        try {
            v1.execSQL(
                "CREATE TABLE IF NOT EXISTS `favorite_locations` (`id` INTEGER PRIMARY KEY " +
                    "AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `latitude` REAL NOT NULL, " +
                    "`longitude` REAL NOT NULL, `coordType` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
            )
            v1.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            v1.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                    "VALUES(42, '1277d4d778eb1bdfd33f62d018f48f3e')",
            )
            v1.execSQL(
                "INSERT INTO favorite_locations (name, latitude, longitude, coordType, createdAt) " +
                    "VALUES ('survivor', 39.9042, 116.4074, 'WGS84', 1)",
            )
            v1.version = 1
        } finally {
            v1.close()
        }

        val migrated = SpoofingDatabase.create(context)
        try {
            val favorites = migrated.favoriteDao().observeAll().first()
            assertEquals(listOf("survivor"), favorites.map { it.name })
            assertEquals(39.9042, favorites.single().latitude, 0.0)

            val scenarioId = migrated.scenarioDao().insert(
                ScenarioEntity(
                    name = "after migration",
                    mode = "ROUTE",
                    waypointsJson = "[[32.4698,119.9402]]",
                ),
            )
            assertTrue(scenarioId > 0)
            assertEquals("after migration", migrated.scenarioDao().observeAll().first().single().name)

            val recordId = migrated.runRecordDao().insert(
                RunRecordEntity(scenarioName = "after migration", mode = "ROUTE", startedAt = 1L),
            )
            assertTrue(recordId > 0)
            assertEquals(1, migrated.runRecordDao().observeAll().first().size)
        } finally {
            migrated.close()
            context.deleteDatabase(DATABASE_NAME)
        }
    }

    private companion object {
        // Must match SpoofingDatabase.create(...), which is the builder the app actually uses.
        const val DATABASE_NAME = "spoofing.db"
    }
}
