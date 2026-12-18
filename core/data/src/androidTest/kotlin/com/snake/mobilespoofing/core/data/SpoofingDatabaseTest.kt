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
        assertEquals(1.0, loaded.speedMultiplier, 0.0)
        assertNull(loaded.stopsJson)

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
     * [SpoofingDatabase.create], which must run [SpoofingDatabase.MIGRATION_1_2] and then
     * [SpoofingDatabase.MIGRATION_2_3]. Room validates the resulting schema itself, so this also
     * proves the migration SQL matches the entities.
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

    @Test
    fun chatDaoInsertsOrdersRenamesTouchesAndCascades() = runBlocking {
        val dao = database.chatDao()
        val firstId = dao.insertConversation(
            ChatConversationEntity(title = "First chat", createdAt = 100L, updatedAt = 100L),
        )
        val secondId = dao.insertConversation(
            ChatConversationEntity(title = "Second chat", createdAt = 200L, updatedAt = 200L),
        )
        assertTrue(firstId > 0)
        assertTrue(secondId > 0)

        // updated_at DESC decides the conversation order, id DESC breaks ties.
        assertEquals(
            listOf("Second chat", "First chat"),
            dao.observeConversations().first().map { it.title },
        )
        assertEquals("First chat", dao.getConversation(firstId)?.title)
        assertNull(dao.getConversation(999L))

        // created_at ASC, then id ASC, decides the message order.
        val userId = dao.insertMessage(
            ChatMessageEntity(
                conversationId = firstId,
                role = "USER",
                content = "hello",
                createdAt = 10L,
            ),
        )
        val assistantId = dao.insertMessage(
            ChatMessageEntity(
                conversationId = firstId,
                role = "ASSISTANT",
                content = "hi",
                createdAt = 10L,
            ),
        )
        val draftId = dao.insertMessage(
            ChatMessageEntity(
                conversationId = firstId,
                role = "ASSISTANT",
                content = "draft",
                kind = "SCENARIO_DRAFT",
                createdAt = 20L,
            ),
        )
        assertTrue(listOf(userId, assistantId, draftId).all { it > 0 })

        val messages = dao.observeMessages(firstId).first()
        assertEquals(listOf("hello", "hi", "draft"), messages.map { it.content })
        assertEquals(listOf("USER", "ASSISTANT", "ASSISTANT"), messages.map { it.role })
        assertEquals(listOf("TEXT", "TEXT", "SCENARIO_DRAFT"), messages.map { it.kind })
        assertTrue(dao.observeMessages(secondId).first().isEmpty())

        dao.renameConversation(firstId, "Renamed", 300L)
        assertEquals("Renamed", dao.getConversation(firstId)?.title)
        assertEquals(300L, dao.getConversation(firstId)?.updatedAt)
        assertEquals(
            listOf("Renamed", "Second chat"),
            dao.observeConversations().first().map { it.title },
        )

        dao.touchConversation(secondId, 400L)
        assertEquals(400L, dao.getConversation(secondId)?.updatedAt)
        assertEquals(
            listOf("Second chat", "Renamed"),
            dao.observeConversations().first().map { it.title },
        )

        // Deleting messages alone leaves the conversation in place.
        dao.deleteMessages(firstId)
        assertTrue(dao.observeMessages(firstId).first().isEmpty())
        assertEquals("Renamed", dao.getConversation(firstId)?.title)

        // The FK is ON DELETE CASCADE: deleting a conversation removes its messages.
        dao.insertMessage(
            ChatMessageEntity(
                conversationId = firstId,
                role = "USER",
                content = "again",
                createdAt = 30L,
            ),
        )
        dao.deleteConversation(firstId)
        assertNull(dao.getConversation(firstId))
        assertTrue(dao.observeMessages(firstId).first().isEmpty())
        assertEquals(listOf("Second chat"), dao.observeConversations().first().map { it.title })

        dao.deleteConversation(secondId)
        assertTrue(dao.observeConversations().first().isEmpty())
    }

    /**
     * Builds a real version-2 SQLite file by hand (the exact 2.json schema: the three v2 tables
     * and its identity hash) and opens it through [SpoofingDatabase.create], which must run
     * [SpoofingDatabase.MIGRATION_2_3]. Room validates the resulting schema itself, so this also
     * proves the migration SQL matches the entities.
     */
    @Test
    fun migration2To3KeepsExistingRowsAndCreatesChatTables() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase(DATABASE_NAME)

        val v2 = context.openOrCreateDatabase(DATABASE_NAME, Context.MODE_PRIVATE, null)
        try {
            v2.execSQL(
                "CREATE TABLE IF NOT EXISTS `favorite_locations` (`id` INTEGER PRIMARY KEY " +
                    "AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `latitude` REAL NOT NULL, " +
                    "`longitude` REAL NOT NULL, `coordType` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
            )
            v2.execSQL(
                "CREATE TABLE IF NOT EXISTS `scenarios` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, `mode` TEXT NOT NULL, `waypoints_json` TEXT NOT NULL, " +
                    "`speed_name` TEXT, `end_behavior` TEXT, `source` TEXT NOT NULL, `note` TEXT NOT NULL, " +
                    "`created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL)",
            )
            v2.execSQL(
                "CREATE TABLE IF NOT EXISTS `run_records` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`scenario_name` TEXT NOT NULL, `mode` TEXT NOT NULL, `started_at` INTEGER NOT NULL, " +
                    "`ended_at` INTEGER NOT NULL, `duration_ms` INTEGER NOT NULL, `outcome` TEXT NOT NULL, " +
                    "`note` TEXT NOT NULL)",
            )
            v2.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            v2.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                    "VALUES(42, 'f80f09ba505455b07d8b87be4ae7ff00')",
            )
            v2.execSQL(
                "INSERT INTO favorite_locations (name, latitude, longitude, coordType, createdAt) " +
                    "VALUES ('survivor', 39.9042, 116.4074, 'WGS84', 1)",
            )
            v2.execSQL(
                "INSERT INTO scenarios (name, mode, waypoints_json, source, note, created_at, updated_at) " +
                    "VALUES ('survivor scenario', 'STATIC', '[[32.4698,119.9402]]', 'MANUAL', '', 1, 1)",
            )
            v2.execSQL(
                "INSERT INTO run_records (scenario_name, mode, started_at, ended_at, duration_ms, outcome, note) " +
                    "VALUES ('survivor scenario', 'STATIC', 1, 2, 3, 'STOPPED', '')",
            )
            v2.version = 2
        } finally {
            v2.close()
        }

        val migrated = SpoofingDatabase.create(context)
        try {
            assertEquals(listOf("survivor"), migrated.favoriteDao().observeAll().first().map { it.name })
            assertEquals(
                listOf("survivor scenario"),
                migrated.scenarioDao().observeAll().first().map { it.name },
            )
            assertEquals(1, migrated.runRecordDao().observeAll().first().size)

            val chatDao = migrated.chatDao()
            val conversationId = chatDao.insertConversation(
                ChatConversationEntity(title = "after migration", createdAt = 1L, updatedAt = 1L),
            )
            assertTrue(conversationId > 0)
            val messageId = chatDao.insertMessage(
                ChatMessageEntity(
                    conversationId = conversationId,
                    role = "USER",
                    content = "hi",
                    createdAt = 1L,
                ),
            )
            assertTrue(messageId > 0)
            assertEquals(
                "hi",
                chatDao.observeMessages(conversationId).first().single().content,
            )

            // The FK and index created by the migration are live: deleting cascades.
            chatDao.deleteConversation(conversationId)
            assertTrue(chatDao.observeMessages(conversationId).first().isEmpty())
            assertTrue(chatDao.observeConversations().first().isEmpty())
        } finally {
            migrated.close()
            context.deleteDatabase(DATABASE_NAME)
        }
    }

    /**
     * Builds a real version-3 SQLite file by hand (the exact 3.json schema: all five v3 tables,
     * the chat index/FK and its identity hash) and opens it through [SpoofingDatabase.create],
     * which must run [SpoofingDatabase.MIGRATION_3_4]. Room validates the resulting schema
     * itself, so this also proves the migration SQL matches the entities.
     */
    @Test
    fun migration3To4KeepsRowsAndAppliesDefaults() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase(DATABASE_NAME)

        val v3 = context.openOrCreateDatabase(DATABASE_NAME, Context.MODE_PRIVATE, null)
        try {
            v3.execSQL(
                "CREATE TABLE IF NOT EXISTS `favorite_locations` (`id` INTEGER PRIMARY KEY " +
                    "AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `latitude` REAL NOT NULL, " +
                    "`longitude` REAL NOT NULL, `coordType` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
            )
            v3.execSQL(
                "CREATE TABLE IF NOT EXISTS `scenarios` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, `mode` TEXT NOT NULL, `waypoints_json` TEXT NOT NULL, " +
                    "`speed_name` TEXT, `end_behavior` TEXT, `source` TEXT NOT NULL, `note` TEXT NOT NULL, " +
                    "`created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL)",
            )
            v3.execSQL(
                "CREATE TABLE IF NOT EXISTS `run_records` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`scenario_name` TEXT NOT NULL, `mode` TEXT NOT NULL, `started_at` INTEGER NOT NULL, " +
                    "`ended_at` INTEGER NOT NULL, `duration_ms` INTEGER NOT NULL, `outcome` TEXT NOT NULL, " +
                    "`note` TEXT NOT NULL)",
            )
            v3.execSQL(
                "CREATE TABLE IF NOT EXISTS `chat_conversations` (`id` INTEGER PRIMARY KEY " +
                    "AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `created_at` INTEGER NOT NULL, " +
                    "`updated_at` INTEGER NOT NULL)",
            )
            v3.execSQL(
                "CREATE TABLE IF NOT EXISTS `chat_messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT " +
                    "NOT NULL, `conversation_id` INTEGER NOT NULL, `role` TEXT NOT NULL, " +
                    "`content` TEXT NOT NULL, `kind` TEXT NOT NULL, `created_at` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`conversation_id`) REFERENCES `chat_conversations`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            v3.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_chat_messages_conversation_id` " +
                    "ON `chat_messages` (`conversation_id`)",
            )
            v3.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            v3.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                    "VALUES(42, '647caabe63c677615ed50ba1ce0cd269')",
            )
            v3.execSQL(
                "INSERT INTO favorite_locations (name, latitude, longitude, coordType, createdAt) " +
                    "VALUES ('survivor favorite', 39.9042, 116.4074, 'WGS84', 1)",
            )
            v3.execSQL(
                "INSERT INTO scenarios (name, mode, waypoints_json, source, note, created_at, updated_at) " +
                    "VALUES ('survivor scenario', 'STATIC', '[[32.4698,119.9402]]', 'MANUAL', '', 1, 1)",
            )
            v3.execSQL(
                "INSERT INTO run_records (scenario_name, mode, started_at, ended_at, duration_ms, outcome, note) " +
                    "VALUES ('survivor scenario', 'STATIC', 1, 2, 3, 'STOPPED', '')",
            )
            v3.execSQL(
                "INSERT INTO chat_conversations (id, title, created_at, updated_at) " +
                    "VALUES (1, 'survivor chat', 1, 1)",
            )
            v3.execSQL(
                "INSERT INTO chat_messages (conversation_id, role, content, kind, created_at) " +
                    "VALUES (1, 'USER', 'hello', 'TEXT', 1)",
            )
            v3.version = 3
        } finally {
            v3.close()
        }

        val migrated = SpoofingDatabase.create(context)
        try {
            // Old favorites survive and pick up the empty default group.
            val favorites = migrated.favoriteDao().observeAll().first()
            assertEquals(listOf("survivor favorite"), favorites.map { it.name })
            assertEquals(39.9042, favorites.single().latitude, 0.0)
            assertEquals("", favorites.single().groupName)

            // Old scenarios survive and pick up multiplier 1.0 and no stops.
            val scenarios = migrated.scenarioDao().observeAll().first()
            assertEquals(listOf("survivor scenario"), scenarios.map { it.name })
            val survivor = scenarios.single()
            assertEquals(1.0, survivor.speedMultiplier, 0.0)
            assertNull(survivor.stopsJson)
            assertEquals("STATIC", survivor.mode)
            assertEquals("[[32.4698,119.9402]]", survivor.waypointsJson)

            // The untouched run-record and chat tables keep their rows too.
            assertEquals(1, migrated.runRecordDao().observeAll().first().size)
            val chatDao = migrated.chatDao()
            assertEquals("survivor chat", chatDao.observeConversations().first().single().title)
            assertEquals("hello", chatDao.observeMessages(1L).first().single().content)

            // The new columns are readable and writable after the migration.
            val scenarioDao = migrated.scenarioDao()
            scenarioDao.update(survivor.copy(speedMultiplier = 1.5, stopsJson = "[0.0,5.0,0.0]"))
            val updatedScenario = scenarioDao.getById(survivor.id)!!
            assertEquals(1.5, updatedScenario.speedMultiplier, 0.0)
            assertEquals("[0.0,5.0,0.0]", updatedScenario.stopsJson)

            val repository = FavoriteRepository(migrated.favoriteDao())
            repository.setGroup(favorites.single().id, "work")
            assertEquals("work", repository.observeAll().first().single().groupName)

            repository.save("grouped favorite", GeoPoint(31.2304, 121.4737, CoordType.WGS84), groupName = "home")
            val grouped = migrated.favoriteDao().observeAll().first().single { it.name == "grouped favorite" }
            assertEquals("home", grouped.groupName)

            val scenarioId = scenarioDao.insert(
                ScenarioEntity(
                    name = "new scenario",
                    mode = "ROUTE",
                    waypointsJson = "[[31.2304,121.4737]]",
                    speedMultiplier = 2.0,
                    stopsJson = "[0,5,0]",
                ),
            )
            assertTrue(scenarioId > 0)
            val inserted = scenarioDao.getById(scenarioId)!!
            assertEquals(2.0, inserted.speedMultiplier, 0.0)
            assertEquals("[0,5,0]", inserted.stopsJson)
        } finally {
            migrated.close()
            context.deleteDatabase(DATABASE_NAME)
        }
    }

    /**
     * Builds a real version-4 SQLite file by hand (the exact 4.json schema: all five v4 tables,
     * the chat index/FK and its identity hash) and opens it through [SpoofingDatabase.create],
     * which must run [SpoofingDatabase.MIGRATION_4_5]. Room validates the resulting schema
     * itself, so this also proves the migration SQL matches the entities.
     */
    @Test
    fun migration4To5KeepsMessagesAndAddsAttachmentsColumn() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase(DATABASE_NAME)

        val v4 = context.openOrCreateDatabase(DATABASE_NAME, Context.MODE_PRIVATE, null)
        try {
            v4.execSQL(
                "CREATE TABLE IF NOT EXISTS `favorite_locations` (`id` INTEGER PRIMARY KEY " +
                    "AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `latitude` REAL NOT NULL, " +
                    "`longitude` REAL NOT NULL, `coordType` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                    "`group_name` TEXT NOT NULL)",
            )
            v4.execSQL(
                "CREATE TABLE IF NOT EXISTS `scenarios` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, `mode` TEXT NOT NULL, `waypoints_json` TEXT NOT NULL, " +
                    "`speed_name` TEXT, `end_behavior` TEXT, `source` TEXT NOT NULL, `note` TEXT NOT NULL, " +
                    "`created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, " +
                    "`speed_multiplier` REAL NOT NULL, `stops_json` TEXT)",
            )
            v4.execSQL(
                "CREATE TABLE IF NOT EXISTS `run_records` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`scenario_name` TEXT NOT NULL, `mode` TEXT NOT NULL, `started_at` INTEGER NOT NULL, " +
                    "`ended_at` INTEGER NOT NULL, `duration_ms` INTEGER NOT NULL, `outcome` TEXT NOT NULL, " +
                    "`note` TEXT NOT NULL)",
            )
            v4.execSQL(
                "CREATE TABLE IF NOT EXISTS `chat_conversations` (`id` INTEGER PRIMARY KEY " +
                    "AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `created_at` INTEGER NOT NULL, " +
                    "`updated_at` INTEGER NOT NULL)",
            )
            v4.execSQL(
                "CREATE TABLE IF NOT EXISTS `chat_messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT " +
                    "NOT NULL, `conversation_id` INTEGER NOT NULL, `role` TEXT NOT NULL, " +
                    "`content` TEXT NOT NULL, `kind` TEXT NOT NULL, `created_at` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`conversation_id`) REFERENCES `chat_conversations`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            v4.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_chat_messages_conversation_id` " +
                    "ON `chat_messages` (`conversation_id`)",
            )
            v4.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            v4.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                    "VALUES(42, '7b7a309b33a0daaf86c0825764ec6306')",
            )
            v4.execSQL(
                "INSERT INTO chat_conversations (id, title, created_at, updated_at) " +
                    "VALUES (1, 'legacy chat', 1, 1)",
            )
            v4.execSQL(
                "INSERT INTO chat_messages (id, conversation_id, role, content, kind, created_at) " +
                    "VALUES (7, 1, 'USER', 'legacy message', 'TEXT', 1)",
            )
            v4.version = 4
        } finally {
            v4.close()
        }

        val migrated = SpoofingDatabase.create(context)
        try {
            val chatDao = migrated.chatDao()
            val legacy = chatDao.observeMessages(1L).first().single()
            assertEquals(7L, legacy.id)
            assertEquals("legacy message", legacy.content)
            assertEquals("USER", legacy.role)
            assertEquals("TEXT", legacy.kind)
            assertEquals(1L, legacy.createdAt)
            assertNull(legacy.attachmentsJson)

            // The new column accepts a value on an existing row.
            migrated.openHelper.writableDatabase.execSQL(
                "UPDATE chat_messages SET attachments_json = ? WHERE id = ?",
                arrayOf<Any>("""[{"id":"a"}]""", 7L),
            )
            assertEquals(
                """[{"id":"a"}]""",
                chatDao.observeMessages(1L).first().single().attachmentsJson,
            )

            // New messages carry their attachment JSON through the entity.
            val newId = chatDao.insertMessage(
                ChatMessageEntity(
                    conversationId = 1L,
                    role = "ASSISTANT",
                    content = "with attachment",
                    createdAt = 2L,
                    attachmentsJson = """[{"id":"b"}]""",
                ),
            )
            assertTrue(newId > 0)
            val messages = chatDao.observeMessages(1L).first()
            assertEquals(listOf("legacy message", "with attachment"), messages.map { it.content })
            assertEquals("""[{"id":"a"}]""", messages.first().attachmentsJson)
            assertEquals("""[{"id":"b"}]""", messages.last().attachmentsJson)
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
