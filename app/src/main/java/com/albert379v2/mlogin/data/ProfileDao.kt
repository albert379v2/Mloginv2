package com.albert379v2.mlogin.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * DAO de perfiles (Paso 1 del rediseño). Sustituye a `TabProfileDao`:
 * las consultas de navegación viven en [TabDao]; aquí solo quedan las de
 * configuración, estado y organización del perfil.
 *
 * Las lecturas que el repositorio necesita con pestañas usan
 * [ProfileWithTabs] (perfil + sus pestañas en una sola transacción).
 */
@Dao
interface ProfileDao {
    // --- Lecturas perfil + pestañas ------------------------------------

    @Transaction
    @Query("SELECT * FROM profiles WHERE state = 'ACTIVE' ORDER BY sortOrder ASC")
    fun observeActiveProfilesWithTabs(): Flow<List<ProfileWithTabs>>

    @Transaction
    @Query("SELECT * FROM profiles WHERE state = 'CLOSED' ORDER BY lastAccessedAt DESC")
    fun observeClosedProfilesWithTabs(): Flow<List<ProfileWithTabs>>

    @Transaction
    @Query("SELECT * FROM profiles WHERE state = 'ACTIVE' ORDER BY sortOrder ASC")
    suspend fun getActiveProfilesWithTabsSync(): List<ProfileWithTabs>

    @Transaction
    @Query("SELECT * FROM profiles ORDER BY sortOrder ASC")
    suspend fun getAllProfilesWithTabsSync(): List<ProfileWithTabs>

    @Transaction
    @Query("SELECT * FROM profiles WHERE id = :id LIMIT 1")
    suspend fun getProfileWithTabsById(id: String): ProfileWithTabs?

    // --- Lecturas solo perfil ------------------------------------------

    @Query("SELECT * FROM profiles WHERE state = 'ACTIVE' ORDER BY sortOrder ASC")
    suspend fun getOpenProfilesSync(): List<ProfileEntity>

    @Query("SELECT * FROM profiles")
    suspend fun getAllProfilesSync(): List<ProfileEntity>

    @Query("SELECT * FROM profiles WHERE id = :id LIMIT 1")
    suspend fun getProfileById(id: String): ProfileEntity?

    @Query("SELECT COUNT(*) FROM profiles WHERE state = 'ACTIVE'")
    suspend fun countActiveProfiles(): Int

    @Query("SELECT COUNT(*) FROM profiles")
    suspend fun countAllProfiles(): Int

    // @Upsert, no REPLACE: REPLACE borra la fila y la reinserta, y el
    // borrado dispara el CASCADE de `tabs` (se perderían las demás
    // pestañas del perfil al re-persistir uno existente). @Upsert
    // actualiza en su sitio si la PK ya existe, o inserta si es nueva.
    @Upsert
    suspend fun upsert(profile: ProfileEntity)

    // --- Partial updates -------------------------------------------------
    // Cada query toca SOLO sus propias columnas, atómicamente en SQLite.
    // Una escritura de navegación nunca puede revertir una edición de
    // proxy/configuración (o de health) que aterrizó mientras tanto, y
    // viceversa. Todas devuelven el nº de filas actualizadas (0 = perfil
    // eliminado). Heredado de TabProfileDao; solo cambió la tabla y que
    // la navegación ya no vive aquí (ver TabDao.updateNavigationState).

    @Query(
        "UPDATE profiles SET cachedHealthJson = :healthJson, " +
            "cachedHealthAt = :checkedAtMillis WHERE id = :id"
    )
    suspend fun updateCachedHealth(id: String, healthJson: String, checkedAtMillis: Long): Int

    @Query(
        "UPDATE profiles SET label = :label, proxyType = :proxyType, " +
            "proxyHost = :proxyHost, proxyPort = :proxyPort, " +
            "proxyUsername = :proxyUsername, proxyPassword = :proxyPassword, " +
            "lastAccessedAt = :lastAccessedAt WHERE id = :id"
    )
    suspend fun updateProfileConfiguration(
        id: String,
        label: String,
        proxyType: String,
        proxyHost: String,
        proxyPort: Int,
        proxyUsername: String,
        proxyPassword: String,
        lastAccessedAt: Long
    ): Int

    @Query(
        "UPDATE profiles SET label = :label, proxyType = :proxyType, " +
            "proxyHost = :proxyHost, proxyPort = :proxyPort, " +
            "proxyUsername = :proxyUsername, proxyPassword = :proxyPassword, " +
            "isIncognito = :isIncognito, devicePreset = :devicePreset, " +
            "customUserAgent = :customUserAgent, localeCode = :localeCode, " +
            "timezoneOverride = :timezoneOverride, " +
            "antiFingerprint = :antiFingerprint, blockWebRtc = :blockWebRtc, " +
            "fingerprintSeed = :fingerprintSeed, note = :note, " +
            "folderName = :folderName, tagsCsv = :tagsCsv, " +
            "statusLabel = :statusLabel, isPinned = :isPinned, " +
            "startUrl = :startUrl, searchEngine = :searchEngine, " +
            "saveHistory = :saveHistory, " +
            "geoMode = :geoMode, geoLatitude = :geoLatitude, " +
            "geoLongitude = :geoLongitude, " +
            "localeFromIp = :localeFromIp, geoSource = :geoSource, " +
            "geoCityName = :geoCityName, " +
            "canvasMode = :canvasMode, webglImageMode = :webglImageMode, " +
            "webglMetaMode = :webglMetaMode, audioMode = :audioMode, " +
            "cpuCoresOverride = :cpuCoresOverride, " +
            "customWebglVendor = :customWebglVendor, " +
            "customWebglRenderer = :customWebglRenderer, " +
            "screenWidthOverride = :screenWidthOverride, " +
            "screenHeightOverride = :screenHeightOverride, " +
            "pixelRatioOverride = :pixelRatioOverride, " +
            "timezoneFromIp = :timezoneFromIp, " +
            "lastAccessedAt = :lastAccessedAt WHERE id = :id"
    )
    suspend fun updateFullProfileConfiguration(
        id: String,
        label: String,
        proxyType: String,
        proxyHost: String,
        proxyPort: Int,
        proxyUsername: String,
        proxyPassword: String,
        isIncognito: Boolean,
        devicePreset: String,
        customUserAgent: String,
        localeCode: String,
        timezoneOverride: String,
        antiFingerprint: Boolean,
        blockWebRtc: Boolean,
        fingerprintSeed: Int,
        note: String,
        folderName: String,
        tagsCsv: String,
        statusLabel: String,
        isPinned: Boolean,
        startUrl: String,
        searchEngine: String,
        saveHistory: Boolean,
        geoMode: String,
        geoLatitude: Double?,
        geoLongitude: Double?,
        localeFromIp: Boolean = false,
        geoSource: String = GeolocationSource.IP_BASED.name,
        geoCityName: String = "",
        canvasMode: String = CanvasMode.REAL.name,
        webglImageMode: String = SignalMode.REAL.name,
        webglMetaMode: String = WebglMetaMode.MASK.name,
        audioMode: String = SignalMode.NOISE.name,
        cpuCoresOverride: Int = 0,
        customWebglVendor: String = "",
        customWebglRenderer: String = "",
        screenWidthOverride: Int = 0,
        screenHeightOverride: Int = 0,
        pixelRatioOverride: Float = 0f,
        timezoneFromIp: Boolean = false,
        lastAccessedAt: Long
    ): Int

    /** Null [timezoneOverride]/[localeCode] keeps the stored value. */
    @Query(
        "UPDATE profiles SET " +
            "timezoneOverride = COALESCE(:timezoneOverride, timezoneOverride), " +
            "localeCode = COALESCE(:localeCode, localeCode), " +
            "lastAccessedAt = :lastAccessedAt WHERE id = :id"
    )
    suspend fun updateTimezoneAndLocale(
        id: String,
        timezoneOverride: String?,
        localeCode: String?,
        lastAccessedAt: Long
    ): Int

    /**
     * Atomic partial update for pre-launch IP sync; null keeps stored value.
     * Además de lo que ya sincronizaba, guarda la IP y el país detectados
     * y marca [lastIpSyncAt] (0 = no actualizar la marca).
     */
    @Query(
        "UPDATE profiles SET " +
            "timezoneOverride = COALESCE(:timezoneOverride, timezoneOverride), " +
            "localeCode = COALESCE(:localeCode, localeCode), " +
            "geoLatitude = COALESCE(:geoLatitude, geoLatitude), " +
            "geoLongitude = COALESCE(:geoLongitude, geoLongitude), " +
            "geoCityName = COALESCE(:geoCityName, geoCityName), " +
            "detectedIp = COALESCE(:detectedIp, detectedIp), " +
            "detectedCountryCode = COALESCE(:detectedCountryCode, detectedCountryCode), " +
            "lastIpSyncAt = CASE WHEN :lastIpSyncAt = 0 THEN lastIpSyncAt ELSE :lastIpSyncAt END, " +
            "lastAccessedAt = :lastAccessedAt WHERE id = :id"
    )
    suspend fun updateIpSyncedFields(
        id: String,
        timezoneOverride: String?,
        localeCode: String?,
        geoLatitude: Double?,
        geoLongitude: Double?,
        geoCityName: String?,
        detectedIp: String? = null,
        detectedCountryCode: String? = null,
        lastIpSyncAt: Long = 0L,
        lastAccessedAt: Long
    ): Int

    @Query(
        "UPDATE profiles SET label = :label, " +
            "lastAccessedAt = :lastAccessedAt WHERE id = :id"
    )
    suspend fun updateLabel(id: String, label: String, lastAccessedAt: Long): Int

    @Query(
        "UPDATE profiles SET state = :state, " +
            "lastAccessedAt = :lastAccessedAt WHERE id = :id"
    )
    suspend fun updateProfileState(id: String, state: String, lastAccessedAt: Long): Int

    @Query(
        "UPDATE profiles SET lastAccessedAt = :lastAccessedAt WHERE id = :id"
    )
    suspend fun updateLastAccessedAt(id: String, lastAccessedAt: Long): Int

    /** Pestaña activa del perfil (la decide el snapshot al cerrar o el cambio de pestaña). */
    @Query(
        "UPDATE profiles SET lastActiveTabId = :lastActiveTabId, " +
            "lastAccessedAt = :lastAccessedAt WHERE id = :id"
    )
    suspend fun updateLastActiveTab(id: String, lastActiveTabId: String?, lastAccessedAt: Long): Int

    @Query(
        "UPDATE profiles SET state = 'ACTIVE', sortOrder = :sortOrder, " +
            "lastAccessedAt = :lastAccessedAt WHERE id = :id"
    )
    suspend fun restoreProfile(id: String, sortOrder: Int, lastAccessedAt: Long): Int

    /**
     * Organización de la lista (carpeta/etiquetas/estado/fijado). No toca
     * lastAccessedAt: organizar no debe reordenar los perfiles en disco.
     */
    @Query(
        "UPDATE profiles SET folderName = :folderName, " +
            "tagsCsv = :tagsCsv, statusLabel = :statusLabel, " +
            "isPinned = :isPinned WHERE id = :id"
    )
    suspend fun updateOrganization(
        id: String,
        folderName: String,
        tagsCsv: String,
        statusLabel: String,
        isPinned: Boolean
    ): Int

    /** Metadatos del snapshot al cerrar el perfil (ver REDISENO.md §3.3). */
    @Query(
        "UPDATE profiles SET lastActiveTabId = :lastActiveTabId, " +
            "snapshotVersion = :snapshotVersion, " +
            "snapshotUpdatedAt = :snapshotUpdatedAt WHERE id = :id"
    )
    suspend fun updateSnapshotMeta(
        id: String,
        lastActiveTabId: String?,
        snapshotVersion: Int,
        snapshotUpdatedAt: Long
    ): Int

    /** Borra el perfil; sus pestañas se borran en cascada (FK de `tabs`). */
    @Query("DELETE FROM profiles WHERE id = :id")
    suspend fun deleteById(id: String)
}
