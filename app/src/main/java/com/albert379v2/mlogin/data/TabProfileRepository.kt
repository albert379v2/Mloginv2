package com.albert379v2.mlogin.data

import android.graphics.Bitmap
import kotlinx.coroutines.flow.Flow
import java.io.File

/**
 * Fachada delgada (Paso 3 del rediseño).
 *
 * La lógica vive ahora en dos repositorios separados:
 * - Nivel PERFIL ([ProfileRepository]): crear, lanzar, cerrar, cambiar,
 *   snapshot, IP sync, configuración, organización, plantillas y banco
 *   de proxies.
 * - Nivel PESTAÑA ([TabRepository]): crear hija dentro del perfil,
 *   navegar, cerrar una pestaña, pestaña activa, restauración por URL,
 *   y los datos del contenedor (historial, marcadores, sesiones
 *   anteriores, permisos de sitio).
 *
 * Esta clase conserva el constructor y la API pública que usan el
 * ViewModel, la UI y los tests, delegando cada llamada en el
 * repositorio que le toca. No tiene lógica propia: cualquier cambio
 * de comportamiento va en [ProfileRepository] o [TabRepository].
 * Se podrá eliminar en el Paso 4, cuando ViewModel/UI usen los dos
 * repositorios directamente (ver PASO3-NOTAS.md).
 */
class TabProfileRepository(
    profileDao: ProfileDao,
    tabDao: TabDao,
    storageManager: ProfileStorageManager,
    historyDao: HistoryDao,
    sitePermissionDao: SitePermissionDao? = null,
    proxyBankDao: ProxyBankDao? = null,
    bookmarkDao: BookmarkDao? = null,
    profileSessionDao: ProfileSessionDao? = null,
    profileTemplateDao: ProfileTemplateDao? = null
) {
    /** Nivel pestaña: se construye primero; el de perfil lo usa para los snapshots. */
    val tabRepository: TabRepository = TabRepository(
        profileDao, tabDao, historyDao, sitePermissionDao, bookmarkDao, profileSessionDao
    )

    /** Nivel perfil. */
    val profileRepository: ProfileRepository = ProfileRepository(
        profileDao, tabDao, storageManager, historyDao, sitePermissionDao,
        proxyBankDao, bookmarkDao, profileSessionDao, profileTemplateDao, tabRepository
    )

    /** Alias cortos para el ViewModel (nivel perfil / nivel pestaña). */
    val profiles: ProfileRepository get() = profileRepository
    val tabs: TabRepository get() = tabRepository

    /** Acceso directo al almacenamiento, como antes (lo usa el ViewModel). */
    val storageManager: ProfileStorageManager = storageManager

    companion object {
        /** Pestañas abiertas a la vez (hoy = perfiles activos; en el modelo nuevo, por perfil). */
        const val MAX_OPEN_TABS = ProfileRepository.MAX_OPEN_TABS

        /** Máximo de perfiles en total (decisión de Alberto, 2026-12-31). */
        const val MAX_PROFILES = ProfileRepository.MAX_PROFILES

        /** Máximo de pestañas dentro de un perfil. */
        const val MAX_TABS_PER_PROFILE = ProfileRepository.MAX_TABS_PER_PROFILE

        const val DEFAULT_HOME_URL = ProfileRepository.DEFAULT_HOME_URL
    }

    /** Snapshot silencioso de un perfil al cerrarlo: [ProfileRepository.ProfileSnapshot]. */
    // --- Nivel perfil: delegación ---------------------------------------
    val openTabs: Flow<List<TabProfileEntity>> get() = profileRepository.openTabs
    val archivedProfiles: Flow<List<TabProfileEntity>> get() = profileRepository.archivedProfiles
    val savedProxies: Flow<List<SavedProxyEntity>> get() = profileRepository.savedProxies
    val profileTemplates: Flow<List<ProfileTemplateEntity>> get() = profileRepository.profileTemplates

    suspend fun loadExistingProfiles(): List<TabProfileEntity> = profileRepository.loadExistingProfiles()
    suspend fun ensureInitialTab(): List<TabProfileEntity> = profileRepository.ensureInitialTab()
    suspend fun suggestNextSlotNumber(): Int = profileRepository.suggestNextSlotNumber()
    suspend fun createNewTab(initialUrl: String = DEFAULT_HOME_URL): TabProfileEntity? =
        profileRepository.createNewTab(initialUrl)
    suspend fun createNewTabWithConfig(config: NewTabProfileConfig): TabProfileEntity? =
        profileRepository.createNewTabWithConfig(config)
    suspend fun launchProfile(profileId: String): ProfileWithTabs? = profileRepository.launchProfile(profileId)
    suspend fun closeProfile(profileId: String): ProfileRepository.ProfileSnapshot? =
        profileRepository.closeProfile(profileId)
    suspend fun switchProfile(fromProfileId: String?, toProfileId: String): ProfileWithTabs? =
        profileRepository.switchProfile(fromProfileId, toProfileId)
    suspend fun restoreProfileTabs(profileId: String): List<TabEntity> =
        profileRepository.restoreProfileTabs(profileId)
    suspend fun cloneProfile(source: TabProfileEntity): TabProfileEntity? = profileRepository.cloneProfile(source)
    suspend fun updateOrganization(
        tabId: String, folderName: String, tagsInput: String, statusLabel: String, isPinned: Boolean
    ): TabProfileEntity? = profileRepository.updateOrganization(tabId, folderName, tagsInput, statusLabel, isPinned)
    suspend fun hasOtherProfileWithContext(contextId: String, excludeTabId: String): Boolean =
        profileRepository.hasOtherProfileWithContext(contextId, excludeTabId)
    suspend fun updateTabConfiguration(
        tabId: String, label: String, proxyConfig: ProxyConfig
    ): TabProfileEntity? = profileRepository.updateTabConfiguration(tabId, label, proxyConfig)
    suspend fun updateFullTabConfiguration(
        tabId: String, config: NewTabProfileConfig
    ): TabProfileEntity? = profileRepository.updateFullTabConfiguration(tabId, config)
    suspend fun updateTimezoneAndLocale(
        tabId: String, timezoneOverride: String?, locale: ProfileLocale?
    ): TabProfileEntity? = profileRepository.updateTimezoneAndLocale(tabId, timezoneOverride, locale)
    suspend fun updateIpSyncedFields(
        tabId: String, timezoneOverride: String?, localeCode: String?,
        geoLatitude: Double?, geoLongitude: Double?, geoCityName: String?,
        detectedIp: String? = null, detectedCountryCode: String? = null
    ): TabProfileEntity? = profileRepository.updateIpSyncedFields(
        tabId, timezoneOverride, localeCode, geoLatitude, geoLongitude, geoCityName, detectedIp, detectedCountryCode
    )
    suspend fun saveCachedHealth(
        tabId: String, healthJson: String, checkedAtMillis: Long
    ): TabProfileEntity? = profileRepository.saveCachedHealth(tabId, healthJson, checkedAtMillis)
    suspend fun getProfileById(tabId: String): TabProfileEntity? = profileRepository.getProfileById(tabId)
    suspend fun closeTab(tabId: String, wipeData: Boolean): TabProfileEntity? =
        profileRepository.closeTab(tabId, wipeData)
    suspend fun restoreArchivedProfile(tabId: String): TabProfileEntity? =
        profileRepository.restoreArchivedProfile(tabId)
    suspend fun deleteArchivedProfile(tabId: String): TabProfileEntity? =
        profileRepository.deleteArchivedProfile(tabId)
    suspend fun saveThumbnail(profileDirName: String, bitmap: Bitmap): Bitmap =
        profileRepository.saveThumbnail(profileDirName, bitmap)
    suspend fun loadThumbnail(profileDirName: String): Bitmap? = profileRepository.loadThumbnail(profileDirName)
    suspend fun renameTab(tabId: String, newLabel: String): TabProfileEntity? =
        profileRepository.renameTab(tabId, newLabel)
    suspend fun clearTabTransientFiles(profileDirName: String, contextId: String) =
        profileRepository.clearTabTransientFiles(profileDirName, contextId)
    suspend fun getAllContextIds(): Set<String> = profileRepository.getAllContextIds()
    suspend fun purgeContextDiskArtifacts(targetContextId: String?, wipeCaches: Boolean): Long =
        profileRepository.purgeContextDiskArtifacts(targetContextId, wipeCaches)
    suspend fun addSavedProxy(entry: SavedProxyEntity): Boolean = profileRepository.addSavedProxy(entry)
    suspend fun importSavedProxies(entries: List<SavedProxyEntity>): Int =
        profileRepository.importSavedProxies(entries)
    suspend fun updateSavedProxy(entry: SavedProxyEntity): Boolean = profileRepository.updateSavedProxy(entry)
    suspend fun deleteSavedProxy(id: Long) = profileRepository.deleteSavedProxy(id)
    suspend fun saveTemplate(template: ProfileTemplateEntity): ProfileTemplateEntity? =
        profileRepository.saveTemplate(template)
    suspend fun saveTemplateFromProfile(
        profile: TabProfileEntity, templateName: String
    ): ProfileTemplateEntity? = profileRepository.saveTemplateFromProfile(profile, templateName)
    suspend fun deleteTemplate(templateId: Long) = profileRepository.deleteTemplate(templateId)
    suspend fun createProfilesFromTemplate(
        template: ProfileTemplateEntity,
        namePattern: String,
        assignments: List<ProxyConfig?>,
        autodetect: (suspend (ProxyConfig) -> Result<BatchAutodetectOutcome>)? = null,
        onProgress: (done: Int, total: Int, label: String) -> Unit = { _, _, _ -> }
    ): BatchCreateResult = profileRepository.createProfilesFromTemplate(
        template, namePattern, assignments, autodetect, onProgress
    )
    fun getProfileDirectory(profileDirName: String): File = profileRepository.getProfileDirectory(profileDirName)

    // --- Nivel pestaña: delegación ---------------------------------------
    suspend fun getTabsForProfile(profileId: String): List<TabEntity> = tabRepository.getTabsForProfile(profileId)
    suspend fun getActiveTabForProfile(profileId: String): TabEntity? =
        tabRepository.getActiveTabForProfile(profileId)
    suspend fun getProfileWithTabs(profileId: String): ProfileWithTabs? =
        tabRepository.getProfileWithTabs(profileId)
    suspend fun createChildTab(source: TabProfileEntity, initialUrl: String): TabEntity? =
        tabRepository.createChildTab(source, initialUrl)
    suspend fun closeTabInProfile(tabId: String): TabEntity? = tabRepository.closeTabInProfile(tabId)
    suspend fun updateNavigationState(tabId: String, url: String? = null, title: String? = null) =
        tabRepository.updateNavigationState(tabId, url, title)
    fun observeHistory(contextId: String): Flow<List<HistoryEntryEntity>> = tabRepository.observeHistory(contextId)
    suspend fun recordHistoryVisit(tabId: String, url: String) = tabRepository.recordHistoryVisit(tabId, url)
    suspend fun updateHistoryTitle(tabId: String, url: String, title: String) =
        tabRepository.updateHistoryTitle(tabId, url, title)
    suspend fun deleteHistoryEntry(entryId: Long) = tabRepository.deleteHistoryEntry(entryId)
    suspend fun clearHistory(contextId: String) = tabRepository.clearHistory(contextId)
    suspend fun clearHistoryForTab(tab: TabProfileEntity) = tabRepository.clearHistoryForTab(tab)
    fun observeBookmarks(contextId: String): Flow<List<BookmarkEntity>> = tabRepository.observeBookmarks(contextId)
    suspend fun addBookmark(tabId: String, url: String, title: String): Boolean =
        tabRepository.addBookmark(tabId, url, title)
    suspend fun deleteBookmark(bookmarkId: Long) = tabRepository.deleteBookmark(bookmarkId)
    fun observeSessions(contextId: String): Flow<List<ProfileSessionEntity>> =
        tabRepository.observeSessions(contextId)
    suspend fun recordSessionSnapshot(profile: TabProfileEntity): Boolean =
        tabRepository.recordSessionSnapshot(profile)
    suspend fun recordSessionSnapshotForTab(profile: TabProfileEntity, tab: TabEntity): Boolean =
        tabRepository.recordSessionSnapshotForTab(profile, tab)
    suspend fun deleteSession(sessionId: Long) = tabRepository.deleteSession(sessionId)
    suspend fun clearSessions(contextId: String) = tabRepository.clearSessions(contextId)
    suspend fun storedSitePermission(contextId: String, origin: String, permissionKey: String): Boolean? =
        tabRepository.storedSitePermission(contextId, origin, permissionKey)
    suspend fun rememberSitePermission(
        contextId: String, origin: String, permissionKey: String, allowed: Boolean
    ) = tabRepository.rememberSitePermission(contextId, origin, permissionKey, allowed)
    suspend fun clearSitePermissions(contextId: String): Int = tabRepository.clearSitePermissions(contextId)
}
