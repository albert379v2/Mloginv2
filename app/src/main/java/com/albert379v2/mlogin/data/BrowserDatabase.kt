package com.albert379v2.mlogin.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CancellationException

/**
 * Qué cuenta como error real de base de datos para la UI.
 *
 * Ojo: CancellationException hereda de IllegalStateException, así que un
 * catch genérico de IllegalStateException atrapa también la cancelación
 * normal de una corrutina (p. ej. una búsqueda que se cancela al teclear
 * la siguiente letra) y la disfraza de "base de datos no disponible".
 * La cancelación nunca es un error de base de datos: se relanza siempre.
 */
object DatabaseErrorRules {
    fun isDatabaseError(e: Throwable): Boolean =
        e is IllegalStateException && e !is CancellationException
}

/**
 * Base de datos de perfiles. La versión actual es la 16 y las migraciones
 * conocidas cubren 2 -> 3 -> 4 -> 5 -> 6 -> 7 -> 8 -> 9 -> 10 -> 11 (la 2 fue la primera
 * versión en el repo; la 5 agregó history_entries, historial por
 * contenedor, la 6 site_permissions, decisiones de permisos por
 * contenedor+origen, la 7 saved_proxies, el banco de proxies
 * reutilizables, y la 8 la organización de la lista: carpeta, etiquetas,
 * estado y fijado por perfil, la 9 el editor por secciones: nota,
 * URL de inicio, buscador y guardar historial por perfil, la 10 los
 * marcadores y las sesiones anteriores por contenedor, y la 11 las
 * plantillas de perfil para crear en lote). La 12 agregó geolocalización
 * por perfil, la 13 el idioma basado en IP, la 14 los ajustes de Hardware
 * estilo GoLogin, la 15 la zona horaria basada en IP, y la 16 el modelo
 * de perfiles estilo GoLogin: la tabla `tab_profiles` (pestaña = perfil)
 * se divide en `profiles` (identidad) + `tabs` (pestañas normales dentro
 * del perfil), una pestaña migrada por cada perfil viejo.
 *
 * NO se usa fallback destructivo: si un salto de esquema no tiene migración,
 * Room lanza IllegalStateException al abrir y los datos quedan intactos en
 * disco. La UI muestra ese error en vez de borrar perfiles y proxies.
 *
 * Cómo agregar la próxima migración (p. ej. 16 -> 17):
 * 1. Cambia la entidad y sube `version` a 17.
 * 2. Escribe MIGRATION_16_17 con el SQL que transforma el esquema 16 en el 17
 *    sin perder filas (ALTER TABLE ... ADD COLUMN ... DEFAULT ..., o
 *    recrear la tabla copiando datos si el cambio es mayor).
 * 3. Agrega MIGRATION_16_17 a [ALL_MIGRATIONS].
 * 4. Compila: Room exporta el esquema nuevo a
 *    app/schemas/com.albert379v2.mlogin.data.BrowserDatabase/17.json. El CI lo commitea
 *    automáticamente tras mergear a main (PR #14); no hay que compilar
 *    localmente.
 * 5. Agrega un caso en BrowserDatabaseMigrationTest que abra una base de la
 *    versión anterior con datos y verifique que sobreviven.
 */
@Database(
    entities = [
        ProfileEntity::class,
        TabEntity::class,
        HistoryEntryEntity::class,
        SitePermissionEntity::class,
        SavedProxyEntity::class,
        BookmarkEntity::class,
        ProfileSessionEntity::class,
        ProfileTemplateEntity::class
    ],
    version = 16,
    exportSchema = true
)
abstract class BrowserDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun tabDao(): TabDao
    abstract fun historyDao(): HistoryDao
    abstract fun sitePermissionDao(): SitePermissionDao
    abstract fun proxyBankDao(): ProxyBankDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun profileSessionDao(): ProfileSessionDao
    abstract fun profileTemplateDao(): ProfileTemplateDao

    companion object {
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tab_profiles ADD COLUMN timezoneOverride TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tab_profiles ADD COLUMN cachedHealthJson TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tab_profiles ADD COLUMN cachedHealthAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Historial por contenedor (contextId). Tabla nueva: los
                // perfiles y proxies existentes no se tocan.
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `history_entries` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`contextId` TEXT NOT NULL, `url` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, `visitedAt` INTEGER NOT NULL, " +
                        "`visitCount` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                        "`index_history_entries_contextId_url` " +
                        "ON `history_entries` (`contextId`, `url`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_history_entries_contextId_visitedAt` " +
                        "ON `history_entries` (`contextId`, `visitedAt`)"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Decisiones de permisos de sitio por contenedor+origen.
                // Tabla nueva: perfiles, proxies e historial no se tocan.
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `site_permissions` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`contextId` TEXT NOT NULL, `origin` TEXT NOT NULL, " +
                        "`permission` TEXT NOT NULL, `allowed` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                        "`index_site_permissions_contextId_origin_permission` " +
                        "ON `site_permissions` (`contextId`, `origin`, `permission`)"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Banco de proxies reutilizables. Tabla nueva: perfiles,
                // historial y permisos no se tocan.
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `saved_proxies` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`label` TEXT NOT NULL, `proxyType` TEXT NOT NULL, " +
                        "`host` TEXT NOT NULL, `port` INTEGER NOT NULL, " +
                        "`username` TEXT NOT NULL, `password` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                        "`index_saved_proxies_proxyType_host_port_username` " +
                        "ON `saved_proxies` (`proxyType`, `host`, `port`, `username`)"
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Organización de la lista de perfiles: columnas nuevas con
                // default vacío/sin fijar. Perfiles, proxies, historial,
                // permisos y banco quedan intactos.
                db.execSQL(
                    "ALTER TABLE tab_profiles ADD COLUMN folderName TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE tab_profiles ADD COLUMN tagsCsv TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE tab_profiles ADD COLUMN statusLabel TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE tab_profiles ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Editor por secciones: nota, URL de inicio, buscador y
                // guardar historial. Defaults = comportamiento anterior
                // (sin nota, inicio en DuckDuckGo, historial guardado).
                db.execSQL(
                    "ALTER TABLE tab_profiles ADD COLUMN note TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE tab_profiles ADD COLUMN startUrl TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE tab_profiles ADD COLUMN searchEngine TEXT NOT NULL DEFAULT 'DUCKDUCKGO'"
                )
                db.execSQL(
                    "ALTER TABLE tab_profiles ADD COLUMN saveHistory INTEGER NOT NULL DEFAULT 1"
                )
            }
        }


        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Marcadores y sesiones anteriores por contenedor.
                // Tablas nuevas: perfiles, proxies, historial, permisos
                // y banco no se tocan.
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `bookmarks` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`contextId` TEXT NOT NULL, `url` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                        "`index_bookmarks_contextId_url` " +
                        "ON `bookmarks` (`contextId`, `url`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_bookmarks_contextId_createdAt` " +
                        "ON `bookmarks` (`contextId`, `createdAt`)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `profile_sessions` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`contextId` TEXT NOT NULL, `url` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, `closedAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_profile_sessions_contextId_closedAt` " +
                        "ON `profile_sessions` (`contextId`, `closedAt`)"
                )
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Plantillas de perfil para crear en lote. Tabla nueva:
                // perfiles, proxies, historial, permisos, banco,
                // marcadores y sesiones no se tocan. La plantilla no
                // guarda proxy ni credenciales, solo la regla de
                // asignación y el id del proxy del banco si es SAME.
                db.execSQL(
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
                        "`createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                        "`index_profile_templates_name` " +
                        "ON `profile_templates` (`name`)"
                )
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Geolocalización por perfil: modo PROMPT/ALLOW/BLOCK y
                // coordenadas opcionales (desde la IP del proxy o manuales).
                // Default PROMPT sin coordenadas = comportamiento previo.
                db.execSQL(
                    "ALTER TABLE tab_profiles ADD COLUMN geoMode TEXT NOT NULL DEFAULT 'PROMPT'"
                )
                db.execSQL(
                    "ALTER TABLE tab_profiles ADD COLUMN geoLatitude REAL"
                )
                db.execSQL(
                    "ALTER TABLE tab_profiles ADD COLUMN geoLongitude REAL"
                )
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Idioma "Basado en IP" + fuente y ciudad de geolocalización.
                // Defaults preservan comportamiento previo de los perfiles v12.
                db.execSQL(
                    "ALTER TABLE tab_profiles ADD COLUMN localeFromIp INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE tab_profiles ADD COLUMN geoSource TEXT NOT NULL DEFAULT 'IP_BASED'"
                )
                db.execSQL(
                    "ALTER TABLE tab_profiles ADD COLUMN geoCityName TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Ajustes de Hardware por perfil (estilo GoLogin, compatible con Firefox).
                // Canvas y WebGL imagen arrancan en REAL; WebGL metadata en MASK
                // conserva el comportamiento previo de los presets no-NATIVE.
                db.execSQL("ALTER TABLE tab_profiles ADD COLUMN canvasMode TEXT NOT NULL DEFAULT 'REAL'")
                db.execSQL("ALTER TABLE tab_profiles ADD COLUMN webglImageMode TEXT NOT NULL DEFAULT 'REAL'")
                db.execSQL("ALTER TABLE tab_profiles ADD COLUMN webglMetaMode TEXT NOT NULL DEFAULT 'MASK'")
                db.execSQL("ALTER TABLE tab_profiles ADD COLUMN audioMode TEXT NOT NULL DEFAULT 'NOISE'")
                db.execSQL("ALTER TABLE tab_profiles ADD COLUMN cpuCoresOverride INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tab_profiles ADD COLUMN customWebglVendor TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tab_profiles ADD COLUMN customWebglRenderer TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tab_profiles ADD COLUMN screenWidthOverride INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tab_profiles ADD COLUMN screenHeightOverride INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tab_profiles ADD COLUMN pixelRatioOverride REAL NOT NULL DEFAULT 0.0")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Modo "Basada en IP" para zona horaria: default 0 conserva
                // el comportamiento previo de perfiles v14.
                db.execSQL(
                    "ALTER TABLE tab_profiles ADD COLUMN timezoneFromIp INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Rediseño Paso 1 (REDISENO.md §2.3): pestaña = perfil se
                // divide en perfil (identidad) + pestañas normales dentro.
                // Cada fila vieja aporta un perfil y exactamente una
                // pestaña con su URL/título actuales. Ningún perfil queda
                // activo tras migrar: el usuario lo lanza a mano desde la
                // lista de perfiles. Los conteos se verifican ANTES del
                // DROP: si algo no cuadra, la migración falla y la
                // transacción de Room revierte sin tocar tab_profiles.
                val originalCount = countRows(db, "tab_profiles")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `profiles` (" +
                        "`id` TEXT NOT NULL, `label` TEXT NOT NULL, " +
                        "`contextId` TEXT NOT NULL, " +
                        "`profileDirName` TEXT NOT NULL, " +
                        "`proxyType` TEXT NOT NULL, `proxyHost` TEXT NOT NULL, " +
                        "`proxyPort` INTEGER NOT NULL, " +
                        "`proxyUsername` TEXT NOT NULL, " +
                        "`proxyPassword` TEXT NOT NULL, " +
                        "`isIncognito` INTEGER NOT NULL, " +
                        "`devicePreset` TEXT NOT NULL, " +
                        "`customUserAgent` TEXT NOT NULL, " +
                        "`localeCode` TEXT NOT NULL, " +
                        "`timezoneOverride` TEXT NOT NULL, " +
                        "`antiFingerprint` INTEGER NOT NULL, " +
                        "`blockWebRtc` INTEGER NOT NULL, " +
                        "`fingerprintSeed` INTEGER NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, " +
                        "`lastAccessedAt` INTEGER NOT NULL, " +
                        "`cachedHealthJson` TEXT NOT NULL, " +
                        "`cachedHealthAt` INTEGER NOT NULL, " +
                        "`folderName` TEXT NOT NULL, `tagsCsv` TEXT NOT NULL, " +
                        "`statusLabel` TEXT NOT NULL, " +
                        "`isPinned` INTEGER NOT NULL, `note` TEXT NOT NULL, " +
                        "`startUrl` TEXT NOT NULL, " +
                        "`searchEngine` TEXT NOT NULL, " +
                        "`saveHistory` INTEGER NOT NULL, " +
                        "`geoMode` TEXT NOT NULL, `geoLatitude` REAL, " +
                        "`geoLongitude` REAL, `localeFromIp` INTEGER NOT NULL, " +
                        "`geoSource` TEXT NOT NULL, " +
                        "`geoCityName` TEXT NOT NULL, " +
                        "`canvasMode` TEXT NOT NULL, " +
                        "`webglImageMode` TEXT NOT NULL, " +
                        "`webglMetaMode` TEXT NOT NULL, " +
                        "`audioMode` TEXT NOT NULL, " +
                        "`cpuCoresOverride` INTEGER NOT NULL, " +
                        "`customWebglVendor` TEXT NOT NULL, " +
                        "`customWebglRenderer` TEXT NOT NULL, " +
                        "`screenWidthOverride` INTEGER NOT NULL, " +
                        "`screenHeightOverride` INTEGER NOT NULL, " +
                        "`pixelRatioOverride` REAL NOT NULL, " +
                        "`timezoneFromIp` INTEGER NOT NULL, " +
                        "`detectedIp` TEXT NOT NULL, " +
                        "`detectedCountryCode` TEXT NOT NULL, " +
                        "`lastIpSyncAt` INTEGER NOT NULL, " +
                        "`lastActiveTabId` TEXT, `state` TEXT NOT NULL, " +
                        "`snapshotVersion` INTEGER NOT NULL, " +
                        "`snapshotUpdatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
                // Índice NO único (ver ProfileEntity): el modelo
                // transitorio del Paso 1 comparte contextId entre el
                // perfil origen y sus pestañas hijas.
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_profiles_contextId` ON `profiles` (`contextId`)"
                )
                // Copia 1:1 sin slotNumber, currentUrl, pageTitle ni
                // isOpen (eso ya no vive en el perfil). state CLOSED para
                // todas; detectedIp/país y lastIpSyncAt llegan vacíos
                // hasta el próximo pre-launch sync.
                db.execSQL(
                    "INSERT INTO profiles (" +
                        "`id`, `label`, `contextId`, `profileDirName`, " +
                        "`proxyType`, `proxyHost`, `proxyPort`, " +
                        "`proxyUsername`, `proxyPassword`, `isIncognito`, " +
                        "`devicePreset`, `customUserAgent`, `localeCode`, " +
                        "`timezoneOverride`, `antiFingerprint`, `blockWebRtc`, " +
                        "`fingerprintSeed`, `sortOrder`, `lastAccessedAt`, " +
                        "`cachedHealthJson`, `cachedHealthAt`, `folderName`, " +
                        "`tagsCsv`, `statusLabel`, `isPinned`, `note`, " +
                        "`startUrl`, `searchEngine`, `saveHistory`, `geoMode`, " +
                        "`geoLatitude`, `geoLongitude`, `localeFromIp`, " +
                        "`geoSource`, `geoCityName`, `canvasMode`, " +
                        "`webglImageMode`, `webglMetaMode`, `audioMode`, " +
                        "`cpuCoresOverride`, `customWebglVendor`, " +
                        "`customWebglRenderer`, `screenWidthOverride`, " +
                        "`screenHeightOverride`, `pixelRatioOverride`, " +
                        "`timezoneFromIp`, `detectedIp`, `detectedCountryCode`, " +
                        "`lastIpSyncAt`, `lastActiveTabId`, `state`, " +
                        "`snapshotVersion`, `snapshotUpdatedAt`) " +
                        "SELECT `id`, `label`, `contextId`, `profileDirName`, " +
                        "`proxyType`, `proxyHost`, `proxyPort`, " +
                        "`proxyUsername`, `proxyPassword`, `isIncognito`, " +
                        "`devicePreset`, `customUserAgent`, `localeCode`, " +
                        "`timezoneOverride`, `antiFingerprint`, `blockWebRtc`, " +
                        "`fingerprintSeed`, `sortOrder`, `lastAccessedAt`, " +
                        "`cachedHealthJson`, `cachedHealthAt`, `folderName`, " +
                        "`tagsCsv`, `statusLabel`, `isPinned`, `note`, " +
                        "`startUrl`, `searchEngine`, `saveHistory`, `geoMode`, " +
                        "`geoLatitude`, `geoLongitude`, `localeFromIp`, " +
                        "`geoSource`, `geoCityName`, `canvasMode`, " +
                        "`webglImageMode`, `webglMetaMode`, `audioMode`, " +
                        "`cpuCoresOverride`, `customWebglVendor`, " +
                        "`customWebglRenderer`, `screenWidthOverride`, " +
                        "`screenHeightOverride`, `pixelRatioOverride`, " +
                        "`timezoneFromIp`, '', '', 0, NULL, 'CLOSED', 1, 0 " +
                        "FROM `tab_profiles`"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tabs` (" +
                        "`id` TEXT NOT NULL, `profileId` TEXT NOT NULL, " +
                        "`url` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, " +
                        "`isActive` INTEGER NOT NULL, " +
                        "`desktopMode` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`lastAccessedAt` INTEGER NOT NULL, " +
                        "`sessionStatePath` TEXT NOT NULL, " +
                        "PRIMARY KEY(`id`), " +
                        "FOREIGN KEY(`profileId`) REFERENCES `profiles`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_tabs_profileId` " +
                        "ON `tabs` (`profileId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_tabs_profileId_isActive` " +
                        "ON `tabs` (`profileId`, `isActive`)"
                )
                // Una pestaña por perfil viejo (id = id del perfil +
                // "_tab", igual que ProfileEntity.tabIdFor). Si la URL
                // estaba vacía, la URL de inicio o la home de DuckDuckGo.
                db.execSQL(
                    "INSERT INTO tabs (" +
                        "`id`, `profileId`, `url`, `title`, `sortOrder`, " +
                        "`isActive`, `desktopMode`, `createdAt`, " +
                        "`lastAccessedAt`, `sessionStatePath`) " +
                        "SELECT `id` || '_tab', `id`, " +
                        "CASE WHEN `currentUrl` = '' THEN " +
                        "CASE WHEN `startUrl` <> '' THEN `startUrl` " +
                        "ELSE 'https://duckduckgo.com' END " +
                        "ELSE `currentUrl` END, " +
                        "`pageTitle`, 0, 1, 0, `lastAccessedAt`, " +
                        "`lastAccessedAt`, '' FROM `tab_profiles`"
                )
                db.execSQL(
                    "UPDATE `profiles` SET `lastActiveTabId` = `id` || '_tab'"
                )

                val profileCount = countRows(db, "profiles")
                val tabCount = countRows(db, "tabs")
                require(profileCount == originalCount) {
                    "MIGRATION_15_16: perfiles migrados=$profileCount, " +
                        "esperados=$originalCount"
                }
                require(tabCount == originalCount) {
                    "MIGRATION_15_16: pestañas migradas=$tabCount, " +
                        "esperadas=$originalCount"
                }
                db.execSQL("DROP TABLE `tab_profiles`")
            }
        }

        private fun countRows(db: SupportSQLiteDatabase, table: String): Int {
            db.query("SELECT COUNT(*) FROM `$table`").use { cursor ->
                return if (cursor.moveToFirst()) cursor.getInt(0) else 0
            }
        }

        /** Todas las migraciones conocidas, en orden. Sin fallback destructivo. */
        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5,
            MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8,
            MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11,
            MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14,
            MIGRATION_14_15, MIGRATION_15_16
        )

        @Volatile
        private var INSTANCE: BrowserDatabase? = null

        fun getInstance(context: Context): BrowserDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BrowserDatabase::class.java,
                    "mlogin_tab_profiles.db"
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    // Sin fallbackToDestructiveMigration a propósito: un
                    // salto sin migración debe fallar de forma visible y
                    // conservar los datos, nunca borrar perfiles/proxies.
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
