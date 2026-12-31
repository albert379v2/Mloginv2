package com.albert379v2.mlogin

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.albert379v2.mlogin.data.BrowserDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Migraciones seguras: sin fallback destructivo, los saltos conocidos
 * (2 -> 3 -> 4 -> 5 -> 6 -> 7 -> 8 -> 9 -> 10 -> 11 -> 12) conservan los perfiles y un salto sin
 * migración falla sin borrar datos. La versión 2 fue la primera en el
 * repo; la 3 agregó timezoneOverride, la 4 el health cacheado, la 5
 * history_entries, la 6 site_permissions, la 7 el banco de proxies y la
 * 8 la organización de la lista (carpeta/etiquetas/estado/fijado), la
 * 9 el editor por secciones (nota/URL de inicio/buscador/historial), la
 * 10 los marcadores y sesiones anteriores por contenedor, la 11 las
 * plantillas de perfil, la 12 la geolocalización por perfil, la 13 el
 * idioma basado en IP, la 14 los ajustes de Hardware estilo GoLogin, la
 * 15 la zona horaria basada en IP, y la 16 el modelo de perfiles estilo
 * GoLogin: `tab_profiles` se divide en `profiles` + `tabs`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrowserDatabaseMigrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    // Esquema v2 tal como lo creaba Room (entidad sin timezoneOverride ni
    // columnas de health).
    private val createV2Table = """
        CREATE TABLE IF NOT EXISTS `tab_profiles` (
            `id` TEXT NOT NULL, `slotNumber` INTEGER NOT NULL,
            `label` TEXT NOT NULL, `currentUrl` TEXT NOT NULL,
            `pageTitle` TEXT NOT NULL, `contextId` TEXT NOT NULL,
            `profileDirName` TEXT NOT NULL, `proxyType` TEXT NOT NULL,
            `proxyHost` TEXT NOT NULL, `proxyPort` INTEGER NOT NULL,
            `proxyUsername` TEXT NOT NULL, `proxyPassword` TEXT NOT NULL,
            `isIncognito` INTEGER NOT NULL, `devicePreset` TEXT NOT NULL,
            `customUserAgent` TEXT NOT NULL, `localeCode` TEXT NOT NULL,
            `antiFingerprint` INTEGER NOT NULL, `blockWebRtc` INTEGER NOT NULL,
            `fingerprintSeed` INTEGER NOT NULL, `isOpen` INTEGER NOT NULL,
            `sortOrder` INTEGER NOT NULL, `lastAccessedAt` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
        )
    """.trimIndent()

    // Esquema v15 tal como lo creaba Room (15.json): la tabla completa
    // pestaña = perfil antes del rediseño.
    private val createV15Table = """
        CREATE TABLE IF NOT EXISTS `tab_profiles` (
            `id` TEXT NOT NULL, `slotNumber` INTEGER NOT NULL,
            `label` TEXT NOT NULL, `currentUrl` TEXT NOT NULL,
            `pageTitle` TEXT NOT NULL, `contextId` TEXT NOT NULL,
            `profileDirName` TEXT NOT NULL, `proxyType` TEXT NOT NULL,
            `proxyHost` TEXT NOT NULL, `proxyPort` INTEGER NOT NULL,
            `proxyUsername` TEXT NOT NULL, `proxyPassword` TEXT NOT NULL,
            `isIncognito` INTEGER NOT NULL, `devicePreset` TEXT NOT NULL,
            `customUserAgent` TEXT NOT NULL, `localeCode` TEXT NOT NULL,
            `timezoneOverride` TEXT NOT NULL, `antiFingerprint` INTEGER NOT NULL,
            `blockWebRtc` INTEGER NOT NULL, `fingerprintSeed` INTEGER NOT NULL,
            `isOpen` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL,
            `lastAccessedAt` INTEGER NOT NULL, `cachedHealthJson` TEXT NOT NULL,
            `cachedHealthAt` INTEGER NOT NULL, `folderName` TEXT NOT NULL,
            `tagsCsv` TEXT NOT NULL, `statusLabel` TEXT NOT NULL,
            `isPinned` INTEGER NOT NULL, `note` TEXT NOT NULL,
            `startUrl` TEXT NOT NULL, `searchEngine` TEXT NOT NULL,
            `saveHistory` INTEGER NOT NULL, `geoMode` TEXT NOT NULL,
            `geoLatitude` REAL, `geoLongitude` REAL,
            `localeFromIp` INTEGER NOT NULL, `geoSource` TEXT NOT NULL,
            `geoCityName` TEXT NOT NULL, `canvasMode` TEXT NOT NULL,
            `webglImageMode` TEXT NOT NULL, `webglMetaMode` TEXT NOT NULL,
            `audioMode` TEXT NOT NULL, `cpuCoresOverride` INTEGER NOT NULL,
            `customWebglVendor` TEXT NOT NULL, `customWebglRenderer` TEXT NOT NULL,
            `screenWidthOverride` INTEGER NOT NULL,
            `screenHeightOverride` INTEGER NOT NULL,
            `pixelRatioOverride` REAL NOT NULL,
            `timezoneFromIp` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
        )
    """.trimIndent()

    private val v15Columns = "id, slotNumber, label, currentUrl, pageTitle, " +
        "contextId, profileDirName, proxyType, proxyHost, proxyPort, " +
        "proxyUsername, proxyPassword, isIncognito, devicePreset, " +
        "customUserAgent, localeCode, timezoneOverride, antiFingerprint, " +
        "blockWebRtc, fingerprintSeed, isOpen, sortOrder, lastAccessedAt, " +
        "cachedHealthJson, cachedHealthAt, folderName, tagsCsv, statusLabel, " +
        "isPinned, note, startUrl, searchEngine, saveHistory, geoMode, " +
        "geoLatitude, geoLongitude, localeFromIp, geoSource, geoCityName, " +
        "canvasMode, webglImageMode, webglMetaMode, audioMode, " +
        "cpuCoresOverride, customWebglVendor, customWebglRenderer, " +
        "screenWidthOverride, screenHeightOverride, pixelRatioOverride, " +
        "timezoneFromIp"

    private fun createRawDatabase(name: String, userVersion: Int): File {
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        if (file.exists()) file.delete()
        val raw = SQLiteDatabase.openOrCreateDatabase(file, null)
        raw.execSQL(createV2Table)
        raw.execSQL(
            "INSERT INTO tab_profiles VALUES (" +
                "'tab-1', 1, 'Perfil US', 'https://example.com', 'Example', " +
                "'ctx-1', 'profile_1', 'SOCKS5', '10.0.0.9', 1080, 'userA', 'secret', " +
                "0, 'NATIVE', '', 'es-ES', 1, 1, 424242, 1, 0, 123456)"
        )
        raw.version = userVersion
        raw.close()
        return file
    }

    @Test
    fun migrationsCoverKnownVersionsContiguously() {
        val jumps = BrowserDatabase.ALL_MIGRATIONS.map { it.startVersion to it.endVersion }
        assertEquals(
            listOf(2 to 3, 3 to 4, 4 to 5, 5 to 6, 6 to 7, 7 to 8, 8 to 9, 9 to 10, 10 to 11, 11 to 12, 12 to 13, 13 to 14, 14 to 15, 15 to 16),
            jumps
        )
    }

    @Test
    fun upgradeFromV2PreservesProfilesAndProxy() = runTest {
        createRawDatabase("migration-v2.db", userVersion = 2)
        val db = Room.databaseBuilder(context, BrowserDatabase::class.java, "migration-v2.db")
            .addMigrations(*BrowserDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val profile = db.profileDao().getProfileById("tab-1")
            assertTrue(profile != null)
            assertEquals("Perfil US", profile!!.label)
            assertEquals("SOCKS5", profile.proxyType)
            assertEquals("10.0.0.9", profile.proxyHost)
            assertEquals(1080, profile.proxyPort)
            // La URL/título ya no viven en el perfil: están en su pestaña.
            val tab = db.tabDao().getActiveTabForProfile("tab-1")
            assertTrue(tab != null)
            assertEquals("https://example.com", tab!!.url)
            assertEquals("Example", tab.title)
            // Columnas agregadas por las migraciones llegan con su default.
            assertEquals("", profile.timezoneOverride)
            assertEquals("", profile.cachedHealthJson)
            assertEquals(0L, profile.cachedHealthAt)
            // Organización (7 -> 8): llega vacía y sin fijar.
            assertEquals("", profile.folderName)
            assertEquals("", profile.tagsCsv)
            assertEquals("", profile.statusLabel)
            assertEquals(false, profile.isPinned)
            // Editor por secciones (8 -> 9): defaults de antes.
            assertEquals("", profile.note)
            assertEquals("", profile.startUrl)
            assertEquals("DUCKDUCKGO", profile.searchEngine)
            assertEquals(true, profile.saveHistory)
            // Marcadores/sesiones (9 -> 10): tablas nuevas, vacías y
            // utilizables tras actualizar conservando el perfil.
            assertTrue(db.bookmarkDao().observeBookmarks("ctx-1").first().isEmpty())
            assertTrue(
                db.profileSessionDao().observeSessions("ctx-1", 5).first().isEmpty()
            )
            db.bookmarkDao().insert(
                com.albert379v2.mlogin.data.BookmarkEntity(
                    contextId = "ctx-1",
                    url = "https://example.com",
                    title = "Example",
                    createdAt = 1L
                )
            )
            assertEquals(1, db.bookmarkDao().observeBookmarks("ctx-1").first().size)
            // Plantillas (10 -> 11): tabla nueva, vacía y utilizable.
            assertTrue(db.profileTemplateDao().observeAll().first().isEmpty())
            db.profileTemplateDao().insert(
                com.albert379v2.mlogin.data.ProfileTemplateEntity(name = "Base")
            )
            assertEquals(1, db.profileTemplateDao().observeAll().first().size)
            // Geolocalización (11 -> 12): defaults PROMPT / null / null y
            // persistencia de ALLOW con coordenadas.
            assertEquals("PROMPT", profile.geoMode)
            assertEquals(null, profile.geoLatitude)
            assertEquals(null, profile.geoLongitude)
            // v12 -> v13: defaults de idioma por IP y fuente/ciudad geo.
            assertEquals(false, profile.localeFromIp)
            assertEquals("IP_BASED", profile.geoSource)
            assertEquals("", profile.geoCityName)
            // v13 -> v14: defaults de Hardware (Canvas/WebGL img en REAL).
            assertEquals("REAL", profile.canvasMode)
            assertEquals("REAL", profile.webglImageMode)
            assertEquals("MASK", profile.webglMetaMode)
            assertEquals("NOISE", profile.audioMode)
            assertEquals(0, profile.cpuCoresOverride)
            assertEquals("", profile.customWebglVendor)
            assertEquals("", profile.customWebglRenderer)
            assertEquals(0, profile.screenWidthOverride)
            assertEquals(0, profile.screenHeightOverride)
            assertEquals(0f, profile.pixelRatioOverride, 0.0001f)
            // v14 -> v15: default de zona horaria basada en IP.
            assertEquals(false, profile.timezoneFromIp)
            // v15 -> v16: el perfil migrado queda CLOSED (ninguno se
            // auto-lanza), con snapshot v1 y su pestaña como activa.
            assertEquals("CLOSED", profile.state)
            assertEquals(1, profile.snapshotVersion)
            assertEquals("tab-1_tab", profile.lastActiveTabId)
            assertEquals("", profile.detectedIp)
            assertEquals("", profile.detectedCountryCode)
            assertEquals(0L, profile.lastIpSyncAt)
            db.profileDao().updateFullProfileConfiguration(
                id = profile.id,
                label = profile.label,
                isIncognito = profile.isIncognito,
                devicePreset = profile.devicePreset,
                customUserAgent = profile.customUserAgent,
                localeCode = profile.localeCode,
                timezoneOverride = profile.timezoneOverride,
                antiFingerprint = profile.antiFingerprint,
                blockWebRtc = profile.blockWebRtc,
                proxyType = profile.proxyType,
                proxyHost = profile.proxyHost,
                proxyPort = profile.proxyPort,
                proxyUsername = profile.proxyUsername,
                proxyPassword = profile.proxyPassword,
                fingerprintSeed = profile.fingerprintSeed,
                note = profile.note,
                folderName = profile.folderName,
                tagsCsv = profile.tagsCsv,
                statusLabel = profile.statusLabel,
                isPinned = profile.isPinned,
                startUrl = profile.startUrl,
                searchEngine = profile.searchEngine,
                saveHistory = profile.saveHistory,
                geoMode = "ALLOW",
                geoLatitude = 40.7128,
                geoLongitude = -74.0060,
                localeFromIp = true,
                geoSource = "LOCATION",
                geoCityName = "New York, US",
                canvasMode = "BLOCK",
                webglImageMode = "NOISE",
                webglMetaMode = "REAL",
                audioMode = "REAL",
                cpuCoresOverride = 6,
                customWebglVendor = "ARM",
                customWebglRenderer = "Mali-G78",
                screenWidthOverride = 360,
                screenHeightOverride = 800,
                pixelRatioOverride = 3.0f,
                timezoneFromIp = true,
                lastAccessedAt = profile.lastAccessedAt
            )
            val updated = db.profileDao().getProfileById("tab-1")!!
            assertEquals("ALLOW", updated.geoMode)
            assertEquals(40.7128, updated.geoLatitude!!, 0.0001)
            assertEquals(-74.0060, updated.geoLongitude!!, 0.0001)
            assertEquals(true, updated.localeFromIp)
            assertEquals("LOCATION", updated.geoSource)
            assertEquals("New York, US", updated.geoCityName)
            assertEquals("BLOCK", updated.canvasMode)
            assertEquals("NOISE", updated.webglImageMode)
            assertEquals("REAL", updated.webglMetaMode)
            assertEquals("REAL", updated.audioMode)
            assertEquals(6, updated.cpuCoresOverride)
            assertEquals("ARM", updated.customWebglVendor)
            assertEquals("Mali-G78", updated.customWebglRenderer)
            assertEquals(360, updated.screenWidthOverride)
            assertEquals(800, updated.screenHeightOverride)
            assertEquals(3.0f, updated.pixelRatioOverride, 0.0001f)
            assertEquals(true, updated.timezoneFromIp)
            assertTrue(updated.hasSpoofedGeo)
            // Partial update used by pre-launch sync leaves unrelated columns intact
            db.profileDao().updateIpSyncedFields(
                id = updated.id,
                timezoneOverride = "Asia/Tokyo",
                localeCode = "ja-JP",
                geoLatitude = null,
                geoLongitude = null,
                geoCityName = null,
                detectedIp = "203.0.113.7",
                detectedCountryCode = "JP",
                lastIpSyncAt = 999L,
                lastAccessedAt = updated.lastAccessedAt + 1
            )
            val synced = db.profileDao().getProfileById("tab-1")!!
            assertEquals("Asia/Tokyo", synced.timezoneOverride)
            assertEquals("ja-JP", synced.localeCode)
            assertEquals("New York, US", synced.geoCityName)
            assertEquals(40.7128, synced.geoLatitude!!, 0.0001)
            assertEquals("10.0.0.9", synced.proxyHost)
            // Los campos nuevos del sync quedan guardados con la marca.
            assertEquals("203.0.113.7", synced.detectedIp)
            assertEquals("JP", synced.detectedCountryCode)
            assertEquals(999L, synced.lastIpSyncAt)
        } finally {
            db.close()
        }
    }

    @Test
    fun upgradeFromV4PreservesProfilesAndAddsHistory() = runTest {
        // Base v4: tabla v2 + columnas de 3 y 4, con un perfil guardado.
        val file = context.getDatabasePath("migration-v4.db")
        file.parentFile?.mkdirs()
        if (file.exists()) file.delete()
        val raw = SQLiteDatabase.openOrCreateDatabase(file, null)
        raw.execSQL(createV2Table)
        raw.execSQL(
            "ALTER TABLE tab_profiles ADD COLUMN timezoneOverride TEXT NOT NULL DEFAULT ''"
        )
        raw.execSQL(
            "ALTER TABLE tab_profiles ADD COLUMN cachedHealthJson TEXT NOT NULL DEFAULT ''"
        )
        raw.execSQL(
            "ALTER TABLE tab_profiles ADD COLUMN cachedHealthAt INTEGER NOT NULL DEFAULT 0"
        )
        raw.execSQL(
            "INSERT INTO tab_profiles VALUES (" +
                "'tab-1', 1, 'Perfil US', 'https://example.com', 'Example', " +
                "'ctx-1', 'profile_1', 'SOCKS5', '10.0.0.9', 1080, 'userA', 'secret', " +
                "0, 'NATIVE', '', 'es-ES', 1, 1, 424242, 1, 0, 123456, '', '', 0)"
        )
        raw.version = 4
        raw.close()

        val db = Room.databaseBuilder(context, BrowserDatabase::class.java, "migration-v4.db")
            .addMigrations(*BrowserDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val profile = db.profileDao().getProfileById("tab-1")
            assertTrue(profile != null)
            assertEquals("Perfil US", profile!!.label)
            assertEquals("10.0.0.9", profile.proxyHost)
            // La tabla nueva existe y acepta historial del contenedor.
            val rowId = db.historyDao().insert(
                com.albert379v2.mlogin.data.HistoryEntryEntity(
                    contextId = "ctx-1",
                    url = "https://example.com",
                    title = "Example",
                    visitedAt = 999L,
                    visitCount = 1
                )
            )
            assertTrue(rowId > 0)
            val found = db.historyDao().observeHistory("ctx-1", 10).first()
            assertEquals(1, found.size)
            // Aislamiento: otro contenedor no ve esa entrada.
            assertTrue(db.historyDao().observeHistory("ctx-otro", 10).first().isEmpty())
            // La migración 5 -> 6 agregó site_permissions: la decisión es
            // por contenedor+origen y no se filtra a otro perfil.
            db.sitePermissionDao().upsert(
                com.albert379v2.mlogin.data.SitePermissionEntity(
                    contextId = "ctx-1",
                    origin = "https://example.com",
                    permission = "geolocation",
                    allowed = true,
                    updatedAt = 1000L
                )
            )
            assertEquals(
                true,
                db.sitePermissionDao().getAllowed(
                    "ctx-1", "https://example.com", "geolocation"
                )
            )
            assertEquals(
                null,
                db.sitePermissionDao().getAllowed(
                    "ctx-otro", "https://example.com", "geolocation"
                )
            )
            assertEquals(
                null,
                db.sitePermissionDao().getAllowed(
                    "ctx-1", "https://otro.example", "geolocation"
                )
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun upgradePreservesProfilesAndAddsProxyBank() = runTest {
        // Desde v2 hasta la actual: el perfil sobrevive y la tabla del
        // banco (6 -> 7) existe, acepta proxies y rechaza duplicados.
        createRawDatabase("migration-bank.db", userVersion = 2)
        val db = Room.databaseBuilder(context, BrowserDatabase::class.java, "migration-bank.db")
            .addMigrations(*BrowserDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val profile = db.profileDao().getProfileById("tab-1")
            assertTrue(profile != null)
            assertEquals("10.0.0.9", profile!!.proxyHost)
            val entry = com.albert379v2.mlogin.data.SavedProxyEntity(
                label = "US",
                proxyType = "SOCKS5",
                host = "10.0.0.9",
                port = 1080,
                username = "userA",
                password = "secret"
            )
            assertTrue(db.proxyBankDao().insert(entry) > 0)
            // Duplicado exacto: índice único, insert ignorado.
            assertEquals(-1L, db.proxyBankDao().insert(entry))
            val all = db.proxyBankDao().getAllSync()
            assertEquals(1, all.size)
            assertEquals("US", all[0].label)
        } finally {
            db.close()
        }
    }

    @Test
    fun upgradeFromV15SplitsProfileAndTabs() = runTest {
        // Base v15 real: un perfil con proxy + geo por IP y su historial,
        // y otro con la URL vacía (debe caer a su startUrl al migrar).
        val file = context.getDatabasePath("migration-v15.db")
        file.parentFile?.mkdirs()
        if (file.exists()) file.delete()
        val raw = SQLiteDatabase.openOrCreateDatabase(file, null)
        raw.execSQL(createV15Table)
        raw.execSQL(
            "CREATE TABLE IF NOT EXISTS `history_entries` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`contextId` TEXT NOT NULL, `url` TEXT NOT NULL, " +
                "`title` TEXT NOT NULL, `visitedAt` INTEGER NOT NULL, " +
                "`visitCount` INTEGER NOT NULL)"
        )
        // Una base v15 REAL ya tiene todas estas tablas e índices: las
        // crearon las migraciones 4->5 (historial), 5->6 (permisos),
        // 6->7 (banco de proxies), 9->10 (marcadores y sesiones) y
        // 10->11 (plantillas). El fixture solo creaba tab_profiles +
        // history_entries (sin índices), así que al abrir la base Room
        // no encontraba 5 tablas ni los índices de historial y fallaba
        // la validación de esquema con IllegalStateException
        // ("Room cannot verify the data integrity") antes de correr la
        // migración 15->16. Se reproducen aquí con el SQL exacto de
        // esas migraciones.
        raw.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS " +
                "`index_history_entries_contextId_url` " +
                "ON `history_entries` (`contextId`, `url`)"
        )
        raw.execSQL(
            "CREATE INDEX IF NOT EXISTS " +
                "`index_history_entries_contextId_visitedAt` " +
                "ON `history_entries` (`contextId`, `visitedAt`)"
        )
        raw.execSQL(
            "CREATE TABLE IF NOT EXISTS `site_permissions` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`contextId` TEXT NOT NULL, `origin` TEXT NOT NULL, " +
                "`permission` TEXT NOT NULL, `allowed` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL)"
        )
        raw.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS " +
                "`index_site_permissions_contextId_origin_permission` " +
                "ON `site_permissions` (`contextId`, `origin`, `permission`)"
        )
        raw.execSQL(
            "CREATE TABLE IF NOT EXISTS `saved_proxies` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`label` TEXT NOT NULL, `proxyType` TEXT NOT NULL, " +
                "`host` TEXT NOT NULL, `port` INTEGER NOT NULL, " +
                "`username` TEXT NOT NULL, `password` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
        )
        raw.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS " +
                "`index_saved_proxies_proxyType_host_port_username` " +
                "ON `saved_proxies` (`proxyType`, `host`, `port`, `username`)"
        )
        raw.execSQL(
            "CREATE TABLE IF NOT EXISTS `bookmarks` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`contextId` TEXT NOT NULL, `url` TEXT NOT NULL, " +
                "`title` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)"
        )
        raw.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS " +
                "`index_bookmarks_contextId_url` " +
                "ON `bookmarks` (`contextId`, `url`)"
        )
        raw.execSQL(
            "CREATE INDEX IF NOT EXISTS " +
                "`index_bookmarks_contextId_createdAt` " +
                "ON `bookmarks` (`contextId`, `createdAt`)"
        )
        raw.execSQL(
            "CREATE TABLE IF NOT EXISTS `profile_sessions` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`contextId` TEXT NOT NULL, `url` TEXT NOT NULL, " +
                "`title` TEXT NOT NULL, `closedAt` INTEGER NOT NULL)"
        )
        raw.execSQL(
            "CREATE INDEX IF NOT EXISTS " +
                "`index_profile_sessions_contextId_closedAt` " +
                "ON `profile_sessions` (`contextId`, `closedAt`)"
        )
        raw.execSQL(
            "CREATE TABLE IF NOT EXISTS `profile_templates` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `namePattern` TEXT NOT NULL, " +
                "`devicePreset` TEXT NOT NULL, " +
                "`customUserAgent` TEXT NOT NULL, " +
                "`localeCode` TEXT NOT NULL, " +
                "`timezoneOverride` TEXT NOT NULL, " +
                "`isIncognito` INTEGER NOT NULL, " +
                "`antiFingerprint` INTEGER NOT NULL, " +
                "`blockWebRtc` INTEGER NOT NULL, " +
                "`note` TEXT NOT NULL, `folderName` TEXT NOT NULL, " +
                "`tagsCsv` TEXT NOT NULL, `statusLabel` TEXT NOT NULL, " +
                "`startUrl` TEXT NOT NULL, `searchEngine` TEXT NOT NULL, " +
                "`saveHistory` INTEGER NOT NULL, " +
                "`proxyAssignmentMode` TEXT NOT NULL, " +
                "`sameProxyId` INTEGER NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
        )
        raw.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS " +
                "`index_profile_templates_name` " +
                "ON `profile_templates` (`name`)"
        )
        raw.execSQL(
            "INSERT INTO tab_profiles ($v15Columns) VALUES (" +
                "'tab-1', 1, 'Perfil MX', 'https://example.com/a', 'Example A', " +
                "'ctx-1', 'tab_1', 'SOCKS5', '10.0.0.9', 1080, 'userA', 'secret', " +
                "0, 'POCO_F3', '', 'es-MX', 'America/Mexico_City', 1, 1, 111111, " +
                "1, 0, 123456, '', 0, 'Trabajo', 'vip', 'Activo', 1, 'nota', " +
                "'https://duckduckgo.com', 'DUCKDUCKGO', 1, 'ALLOW', 19.4326, " +
                "-99.1332, 1, 'IP_BASED', 'Ciudad de México, MX', 'REAL', " +
                "'REAL', 'MASK', 'NOISE', 8, 'Qualcomm', 'Adreno 650', 1080, " +
                "2400, 2.625, 1)"
        )
        raw.execSQL(
            "INSERT INTO tab_profiles ($v15Columns) VALUES (" +
                "'tab-2', 2, 'Perfil vacío', '', '', 'ctx-2', 'tab_2', " +
                "'DIRECT', '', 0, '', '', 0, 'NATIVE', '', 'es-ES', '', 1, 1, " +
                "424242, 0, 1, 654321, '', 0, '', '', '', 0, '', " +
                "'https://example.com/inicio', 'DUCKDUCKGO', 1, 'PROMPT', " +
                "NULL, NULL, 0, 'IP_BASED', '', 'REAL', 'REAL', 'MASK', " +
                "'NOISE', 0, '', '', 0, 0, 0.0, 0)"
        )
        raw.execSQL(
            "INSERT INTO history_entries " +
                "(contextId, url, title, visitedAt, visitCount) VALUES (" +
                "'ctx-1', 'https://example.com/a', 'Example A', 111, 3)"
        )
        raw.version = 15
        raw.close()

        val db = Room.databaseBuilder(context, BrowserDatabase::class.java, "migration-v15.db")
            .addMigrations(*BrowserDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            // Dos perfiles migrados, ninguno activo tras migrar.
            assertEquals(2, db.profileDao().countAllProfiles())
            assertEquals(0, db.profileDao().countActiveProfiles())

            val mx = db.profileDao().getProfileById("tab-1")!!
            assertEquals("Perfil MX", mx.label)
            assertEquals("SOCKS5", mx.proxyType)
            assertEquals("10.0.0.9", mx.proxyHost)
            assertEquals(1080, mx.proxyPort)
            assertEquals("ctx-1", mx.contextId)
            assertEquals("tab_1", mx.profileDirName)
            assertEquals(111111, mx.fingerprintSeed)
            assertEquals("ALLOW", mx.geoMode)
            assertEquals(19.4326, mx.geoLatitude!!, 0.0001)
            assertEquals(-99.1332, mx.geoLongitude!!, 0.0001)
            assertEquals(true, mx.localeFromIp)
            assertEquals(true, mx.timezoneFromIp)
            assertEquals("Ciudad de México, MX", mx.geoCityName)
            assertEquals("Trabajo", mx.folderName)
            assertEquals("vip", mx.tagsCsv)
            assertEquals(true, mx.isPinned)
            assertEquals("CLOSED", mx.state)
            assertEquals(1, mx.snapshotVersion)
            assertEquals("tab-1_tab", mx.lastActiveTabId)
            assertEquals("", mx.detectedIp)
            assertEquals(0L, mx.lastIpSyncAt)

            // Su pestaña: la URL y el título que tenía abiertos.
            val tabsMx = db.tabDao().getTabsForProfile("tab-1")
            assertEquals(1, tabsMx.size)
            assertEquals("tab-1_tab", tabsMx[0].id)
            assertEquals("https://example.com/a", tabsMx[0].url)
            assertEquals("Example A", tabsMx[0].title)
            assertTrue(tabsMx[0].isActive)

            // Perfil B: URL vacía -> cae a su startUrl.
            val vacio = db.profileDao().getProfileById("tab-2")!!
            assertEquals("CLOSED", vacio.state)
            assertEquals("tab-2_tab", vacio.lastActiveTabId)
            val tabsVacio = db.tabDao().getTabsForProfile("tab-2")
            assertEquals(1, tabsVacio.size)
            assertEquals("https://example.com/inicio", tabsVacio[0].url)
            assertTrue(tabsVacio[0].isActive)

            // La tabla vieja ya no existe.
            db.openHelper.readableDatabase.query(
                "SELECT name FROM sqlite_master " +
                    "WHERE type = 'table' AND name = 'tab_profiles'"
            ).use { cursor -> assertFalse(cursor.moveToFirst()) }

            // El historial por contextId sobrevive a la migración.
            assertEquals(1, db.historyDao().observeHistory("ctx-1", 10).first().size)
            assertTrue(db.historyDao().observeHistory("ctx-2", 10).first().isEmpty())

            // La pestaña migrada acepta navegación como antes.
            db.tabDao().updateNavigationState(
                "tab-1_tab", "https://example.com/b", "Example B", 999L
            )
            val moved = db.tabDao().getActiveTabForProfile("tab-1")!!
            assertEquals("https://example.com/b", moved.url)
            assertEquals("Example B", moved.title)
        } finally {
            db.close()
        }
    }

    @Test
    fun uncoveredJumpFailsWithoutDeletingData() {
        val file = createRawDatabase("migration-v1.db", userVersion = 1)
        val db = Room.databaseBuilder(context, BrowserDatabase::class.java, "migration-v1.db")
            .addMigrations(*BrowserDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            // Sin fallback destructivo: abrir debe fallar, no recrear vacío.
            assertThrows(IllegalStateException::class.java) {
                db.openHelper.writableDatabase
            }
        } finally {
            db.close()
        }
        // Los datos siguen en disco, en la versión original.
        val raw = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        try {
            assertEquals(1, raw.version)
            raw.rawQuery("SELECT label, proxyHost FROM tab_profiles WHERE id = 'tab-1'", null)
                .use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("Perfil US", cursor.getString(0))
                    assertEquals("10.0.0.9", cursor.getString(1))
                }
        } finally {
            raw.close()
        }
    }

    @Test
    fun cancellationIsNotADatabaseError() {
        // La falsa alarma en dispositivo: cancelar una corrutina lanzaba
        // "StandaloneCoroutine was cancelled" y, como CancellationException
        // hereda de IllegalStateException, se mostraba el diálogo bloqueante
        // de base de datos. La cancelación nunca cuenta como error de BD.
        assertTrue(
            !com.albert379v2.mlogin.data.DatabaseErrorRules.isDatabaseError(
                CancellationException("StandaloneCoroutine was cancelled")
            )
        )
        assertTrue(
            com.albert379v2.mlogin.data.DatabaseErrorRules.isDatabaseError(
                IllegalStateException("Room cannot verify the data integrity")
            )
        )
        assertTrue(
            !com.albert379v2.mlogin.data.DatabaseErrorRules.isDatabaseError(
                IllegalArgumentException("otro error")
            )
        )
    }
}
