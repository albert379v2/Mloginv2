package com.albert379v2.mlogin.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Repositorio de PESTAÑAS (Paso 3 del rediseño).
 *
 * Nivel PESTAÑA: crear hija dentro del perfil origen, navegar, cerrar
 * una pestaña, pestaña activa y restauración por URL (Fase 1). También
 * los datos del contenedor que se consultan desde una pestaña
 * (historial, marcadores, sesiones anteriores y permisos de sitio),
 * aislados por `contextId` del perfil: las hijas comparten contenedor
 * con su origen; otro perfil jamás los ve.
 *
 * No crea perfiles: la hija es una [TabEntity] dentro del perfil
 * origen, con su mismo `contextId`/proxy/huella/cookies.
 */
class TabRepository(
    private val profileDao: ProfileDao,
    private val tabDao: TabDao,
    private val historyDao: HistoryDao,
    private val sitePermissionDao: SitePermissionDao? = null,
    private val bookmarkDao: BookmarkDao? = null,
    private val profileSessionDao: ProfileSessionDao? = null
) {
    companion object {
        /** Máximo de pestañas dentro de un perfil (decisión de Alberto). */
        const val MAX_TABS_PER_PROFILE = ProfileEntity.MAX_TABS_PER_PROFILE

        const val DEFAULT_HOME_URL = "https://duckduckgo.com"
    }

    /** Lee un perfil con su pestaña activa como modelo de dominio, o null. */
    private suspend fun fetchDomain(id: String): TabProfileEntity? =
        profileDao.getProfileWithTabsById(id)?.let { TabProfileEntity.from(it) }

    /** True if another profile row still uses [contextId] (child tabs share it). */
    private suspend fun hasOtherProfileWithContext(contextId: String, excludeTabId: String): Boolean =
        profileDao.getAllProfilesSync().any { it.id != excludeTabId && it.contextId == contextId }


    /** Pestañas de un perfil, en orden. Fase 1 de restauración: por URL. */
    suspend fun getTabsForProfile(profileId: String): List<TabEntity> =
        tabDao.getTabsForProfile(profileId)


    suspend fun getActiveTabForProfile(profileId: String): TabEntity? =
        tabDao.getActiveTabForProfile(profileId)


    suspend fun getProfileWithTabs(profileId: String): ProfileWithTabs? =
        profileDao.getProfileWithTabsById(profileId)

    /** Una pestaña por su id (para resolver pestaña -> perfil origen). */
    suspend fun getTabById(tabId: String): TabEntity? =
        tabDao.getTabById(tabId)

    /** Pestañas de un perfil, observadas (la cuadrícula del perfil activo). */
    fun observeTabsForProfile(profileId: String): Flow<List<TabEntity>> =
        tabDao.observeTabsForProfile(profileId)

    /**
     * Marca una pestaña como activa dentro de su perfil (Paso 4): la
     * selección de la UI persiste en Room, así la navegación posterior
     * ([updateNavigationState], que actualiza la pestaña activa del
     * perfil) y el snapshot de cierre atribuyen a la pestaña que el
     * usuario está viendo, no a la que quedó activa antes.
     */
    suspend fun setActiveTab(tabId: String) {
        val tab = tabDao.getTabById(tabId) ?: return
        tabDao.setActiveTab(tab.profileId, tabId)
        profileDao.updateLastActiveTab(tab.profileId, tabId, System.currentTimeMillis())
    }

    /**
     * Creates a child tab for target="_blank" / window.open(): a new
     * [TabEntity] DENTRO del perfil origen (Paso 2). Comparte el
     * contextId, el proxy, la huella y las cookies del origen porque
     * son del perfil, no de la pestaña: no se crea ninguna fila de
     * perfil nueva y no se consume el tope de 10 perfiles. Id
     * determinista `"${origen}_tab_N"` (N = primer hueco libre, la
     * principal es `..._tab`). Devuelve null al llegar a
     * [MAX_TABS_PER_PROFILE] pestañas en ese perfil; quien llama debe
     * rechazar la ventana, nunca reutilizar una pestaña de otro perfil.
     */


    /**
     * Creates a child tab for target="_blank" / window.open(): a new
     * [TabEntity] DENTRO del perfil origen (Paso 2). Comparte el
     * contextId, el proxy, la huella y las cookies del origen porque
     * son del perfil, no de la pestaña: no se crea ninguna fila de
     * perfil nueva y no se consume el tope de 10 perfiles. Id
     * determinista `"${origen}_tab_N"` (N = primer hueco libre, la
     * principal es `..._tab`). Devuelve null al llegar a
     * [MAX_TABS_PER_PROFILE] pestañas en ese perfil; quien llama debe
     * rechazar la ventana, nunca reutilizar una pestaña de otro perfil.
     */
    suspend fun createChildTab(source: TabProfileEntity, initialUrl: String): TabEntity? {
        val withTabs = profileDao.getProfileWithTabsById(source.id) ?: return null
        val tabs = withTabs.tabs
        if (tabs.size >= MAX_TABS_PER_PROFILE) return null
        val usedSuffixes = tabs.mapNotNull { tab ->
            tab.id.removePrefix("${source.id}_tab_").toIntOrNull()
                .takeIf { tab.id.startsWith("${source.id}_tab_") }
        }.toSet()
        val suffix = generateSequence(2) { it + 1 }.first { it !in usedSuffixes }
        val now = System.currentTimeMillis()
        val child = TabEntity(
            id = "${source.id}_tab_$suffix",
            profileId = source.id,
            url = initialUrl.trim().ifEmpty { DEFAULT_HOME_URL },
            title = if (source.isIncognito) "Incógnito · Nueva pestaña" else "Nueva pestaña",
            sortOrder = (tabs.maxOfOrNull { it.sortOrder } ?: 0) + 1,
            isActive = true,
            createdAt = now,
            lastAccessedAt = now
        )
        tabDao.upsert(child)
        tabDao.setActiveTab(source.id, child.id)
        profileDao.updateLastActiveTab(source.id, child.id, now)
        return child
    }

    /**
     * Cierra UNA pestaña dentro de su perfil (no el perfil). Borra su
     * fila `tabs`; si era la activa, activa la primera que queda y
     * actualiza `lastActiveTabId`. Si era la última, el perfil queda
     * sin pestañas y `lastActiveTabId = null` (al relanzarlo se abre
     * su `startUrl`). Nunca toca historial/marcadores del contenedor:
     * son del perfil, no de la pestaña.
     */


    /**
     * Cierra UNA pestaña dentro de su perfil (no el perfil). Borra su
     * fila `tabs`; si era la activa, activa la primera que queda y
     * actualiza `lastActiveTabId`. Si era la última, el perfil queda
     * sin pestañas y `lastActiveTabId = null` (al relanzarlo se abre
     * su `startUrl`). Nunca toca historial/marcadores del contenedor:
     * son del perfil, no de la pestaña.
     */
    suspend fun closeTabInProfile(tabId: String): TabEntity? {
        val tab = tabDao.getTabById(tabId) ?: return null
        val wasActive = tab.isActive
        tabDao.deleteById(tabId)
        val remaining = tabDao.getTabsForProfile(tab.profileId)
        val now = System.currentTimeMillis()
        if (remaining.isEmpty()) {
            profileDao.updateLastActiveTab(tab.profileId, null, now)
        } else if (wasActive) {
            // Al cerrar la pestaña activa se activa la VECINA, no la
            // primera de la lista: la anterior en orden de pestañas y,
            // si no hay anterior (se cerró la primera), la siguiente.
            // Es el comportamiento estándar de un navegador y es lo que
            // espera el usuario: cerrar la última hija activa vuelve a
            // la hija anterior, no a la pestaña principal.
            // El código anterior usaba remaining.first() (la principal,
            // sortOrder más bajo), así que al cerrar la hija 2 la
            // activa pasaba a ser la principal y nunca la hija 1.
            val next = remaining.lastOrNull { it.sortOrder < tab.sortOrder }
                ?: remaining.first()
            tabDao.setActiveTab(tab.profileId, next.id)
            profileDao.updateLastActiveTab(tab.profileId, next.id, now)
        }
        return tab
    }

    /**
     * Lanza un perfil: lo marca ACTIVE y devuelve perfil + pestañas
     * (Fase 1: se restauran por URL). Si ya estaba ACTIVE, lo devuelve
     * tal cual, sin tocar su orden. No crea pestañas ni toca el motor.
     */


    /**
     * Navegación de la pestaña activa del perfil: actualiza la fila `tabs`
     * (URL/título) y la marca de acceso del perfil. Partial atomic UPDATE:
     * solo las columnas de navegación cambian, así que nunca puede revertir
     * una edición de proxy/configuración o de health concurrente.
     */
    suspend fun updateNavigationState(
        tabId: String,
        url: String? = null,
        title: String? = null
    ) {
        val now = System.currentTimeMillis()
        val withTabs = profileDao.getProfileWithTabsById(tabId) ?: return
        val activeTab = withTabs.activeTab()
        if (activeTab != null) {
            tabDao.updateNavigationState(
                id = activeTab.id,
                url = url?.takeIf { it.isNotBlank() && it != "about:blank" },
                title = title?.takeIf { it.isNotBlank() },
                lastAccessedAt = now
            )
        }
        profileDao.updateLastAccessedAt(id = tabId, lastAccessedAt = now)
    }


    // --- Historial por contenedor ---------------------------------------
    // Clave de aislamiento: contextId. Las pestañas hijas comparten
    // contenedor con su origen, así que comparten historial; perfiles
    // distintos jamás ven el historial de otro. También se registra en
    // perfiles incógnito (contenedor aislado que recuerda su estado para
    // identificarlo), con borrado fácil desde el menú Historial.

    fun observeHistory(contextId: String): Flow<List<HistoryEntryEntity>> =
        historyDao.observeHistory(contextId, HistoryRules.MAX_ENTRIES_PER_PROFILE)


    /**
     * Registra una visita http(s) sin duplicar la URL: si ya existe en el
     * contenedor actualiza fecha/título y suma visita solo fuera de la
     * ventana de ráfaga. Debe llamarse serializado (el ViewModel usa el
     * mismo Mutex que la navegación) para no pisar escrituras.
     */



    /**
     * Registra una visita http(s) sin duplicar la URL: si ya existe en el
     * contenedor actualiza fecha/título y suma visita solo fuera de la
     * ventana de ráfaga. Debe llamarse serializado (el ViewModel usa el
     * mismo Mutex que la navegación) para no pisar escrituras.
     */
    suspend fun recordHistoryVisit(tabId: String, url: String) {
        if (!HistoryRules.isRecordableUrl(url)) return
        val profile = fetchDomain(tabId) ?: return
        // Interruptor del editor: apagado = no se registra nada nuevo.
        // El historial anterior no se borra; eso sigue siendo la acción
        // explícita de la pantalla de historial.
        if (!profile.saveHistory) return
        val now = System.currentTimeMillis()
        val existing = historyDao.getByContextAndUrl(profile.contextId, url)
        if (existing == null) {
            val inserted = historyDao.insert(
                HistoryEntryEntity(
                    contextId = profile.contextId,
                    url = url,
                    title = "",
                    visitedAt = now,
                    visitCount = 1
                )
            )
            if (inserted != -1L) {
                historyDao.prune(profile.contextId, HistoryRules.MAX_ENTRIES_PER_PROFILE)
            }
        } else {
            historyDao.updateVisit(
                id = existing.id,
                title = "",
                visitedAt = now,
                countDelta = if (HistoryRules.shouldCountVisit(existing.visitedAt, now)) 1 else 0
            )
        }
    }


    suspend fun updateHistoryTitle(tabId: String, url: String, title: String) {
        if (!HistoryRules.isRecordableUrl(url) || title.isBlank()) return
        val profile = fetchDomain(tabId) ?: return
        if (!profile.saveHistory) return
        historyDao.updateTitle(profile.contextId, url, title.trim())
    }


    suspend fun deleteHistoryEntry(entryId: Long) {
        historyDao.deleteById(entryId)
    }

    /** Borrado explícito desde la pantalla de historial del contenedor. */


    /** Borrado explícito desde la pantalla de historial del contenedor. */
    suspend fun clearHistory(contextId: String) {
        historyDao.deleteByContext(contextId)
    }

    /**
     * Limpiar datos de la pestaña también borra el historial, salvo que una
     * pestaña hermana comparta el contenedor (su historial es el mismo).
     */


    /**
     * Limpiar datos de la pestaña también borra el historial, salvo que una
     * pestaña hermana comparta el contenedor (su historial es el mismo).
     */
    suspend fun clearHistoryForTab(tab: TabProfileEntity) {
        if (!hasOtherProfileWithContext(tab.contextId, tab.id)) {
            historyDao.deleteByContext(tab.contextId)
            // Las sesiones anteriores son historial: se van con él. Los
            // marcadores no: limpiar datos no es borrar el perfil.
            profileSessionDao?.deleteByContext(tab.contextId)
            // Limpiar datos del contenedor también olvida los permisos
            // recordados: la próxima petición vuelve a preguntar.
            sitePermissionDao?.deleteByContext(tab.contextId)
        }
    }


    // --- Marcadores y sesiones anteriores por contenedor ---------------
    // Misma clave de aislamiento que el historial: contextId. La hija
    // comparte con su origen; otro perfil jamás los ve.



    // --- Marcadores y sesiones anteriores por contenedor ---------------
    // Misma clave de aislamiento que el historial: contextId. La hija
    // comparte con su origen; otro perfil jamás los ve.

    fun observeBookmarks(contextId: String): Flow<List<BookmarkEntity>> =
        bookmarkDao?.observeBookmarks(contextId) ?: flowOf(emptyList())

    /**
     * Agrega la página como marcador del contenedor del perfil.
     * Devuelve false si la URL no es http(s) o ya estaba marcada.
     */


    /**
     * Agrega la página como marcador del contenedor del perfil.
     * Devuelve false si la URL no es http(s) o ya estaba marcada.
     */
    suspend fun addBookmark(tabId: String, url: String, title: String): Boolean {
        val bookmarks = bookmarkDao ?: return false
        if (!ProfileLibraryRules.isBookmarkableUrl(url)) return false
        val profile = fetchDomain(tabId) ?: return false
        return bookmarks.insert(
            BookmarkEntity(
                contextId = profile.contextId,
                url = url.trim(),
                title = title.trim(),
                createdAt = System.currentTimeMillis()
            )
        ) != -1L
    }


    suspend fun deleteBookmark(bookmarkId: Long) {
        bookmarkDao?.deleteById(bookmarkId)
    }


    fun observeSessions(contextId: String): Flow<List<ProfileSessionEntity>> =
        profileSessionDao?.observeSessions(
            contextId,
            ProfileLibraryRules.MAX_SESSIONS_PER_PROFILE
        ) ?: flowOf(emptyList())

    /**
     * Instantánea de sesión anterior al archivar: fecha, título y URL
     * principal recordados. No serializa SessionState ni cookies;
     * restaurar abre esa URL en el perfil. Si guardar historial está
     * apagado no se guarda nada nuevo. Archivar dos veces la misma
     * página solo actualiza la fecha de la última instantánea.
     */


    /**
     * Instantánea de sesión anterior al archivar: fecha, título y URL
     * principal recordados. No serializa SessionState ni cookies;
     * restaurar abre esa URL en el perfil. Si guardar historial está
     * apagado no se guarda nada nuevo. Archivar dos veces la misma
     * página solo actualiza la fecha de la última instantánea.
     */
    suspend fun recordSessionSnapshot(profile: TabProfileEntity): Boolean {
        val withTabs = profileDao.getProfileWithTabsById(profile.id)
        val activeTab = withTabs?.activeTab()
        return if (activeTab != null) {
            recordSessionSnapshotForTab(profile, activeTab)
        } else {
            // Sin pestañas en Room (perfil viejo en memoria): la activa
            // es la del modelo de dominio.
            recordSessionSnapshotForTab(
                profile,
                TabEntity(
                    id = profile.lastActiveTabId ?: ProfileEntity.tabIdFor(profile.id),
                    profileId = profile.id,
                    url = profile.currentUrl,
                    title = profile.pageTitle
                )
            )
        }
    }

    /**
     * Instantánea de sesión anterior de UNA pestaña del perfil
     * (Paso 2): misma regla que [recordSessionSnapshot], pero con la
     * URL/título de esa pestaña, no de la activa. Así cerrar el perfil
     * guarda todas sus pestañas para restaurarlas por URL (Fase 1).
     */


    /**
     * Instantánea de sesión anterior de UNA pestaña del perfil
     * (Paso 2): misma regla que [recordSessionSnapshot], pero con la
     * URL/título de esa pestaña, no de la activa. Así cerrar el perfil
     * guarda todas sus pestañas para restaurarlas por URL (Fase 1).
     */
    suspend fun recordSessionSnapshotForTab(profile: TabProfileEntity, tab: TabEntity): Boolean {
        val sessions = profileSessionDao ?: return false
        if (!profile.saveHistory) return false
        val url = tab.url.trim()
        if (!ProfileLibraryRules.isBookmarkableUrl(url)) return false
        val now = System.currentTimeMillis()
        val latest = sessions.latest(profile.contextId)
        if (latest != null && latest.url == url) {
            sessions.touch(latest.id, tab.title.trim(), now)
        } else {
            sessions.insert(
                ProfileSessionEntity(
                    contextId = profile.contextId,
                    url = url,
                    title = tab.title.trim(),
                    closedAt = now
                )
            )
            sessions.prune(
                profile.contextId,
                ProfileLibraryRules.MAX_SESSIONS_PER_PROFILE
            )
        }
        return true
    }


    suspend fun deleteSession(sessionId: Long) {
        profileSessionDao?.deleteById(sessionId)
    }

    /** Borrado explícito de todas las sesiones anteriores del contenedor. */


    /** Borrado explícito de todas las sesiones anteriores del contenedor. */
    suspend fun clearSessions(contextId: String) {
        profileSessionDao?.deleteByContext(contextId)
    }

    /**
     * Decisión recordada de un permiso para contenedor+origen, o null si
     * no hay ninguna (hay que preguntar; deny-by-default).
     */


    /**
     * Decisión recordada de un permiso para contenedor+origen, o null si
     * no hay ninguna (hay que preguntar; deny-by-default).
     */
    suspend fun storedSitePermission(
        contextId: String,
        origin: String,
        permissionKey: String
    ): Boolean? = sitePermissionDao?.getAllowed(contextId, origin, permissionKey)

    /** Guarda "permitir siempre" / "bloquear" para contenedor+origen. */


    /** Guarda "permitir siempre" / "bloquear" para contenedor+origen. */
    suspend fun rememberSitePermission(
        contextId: String,
        origin: String,
        permissionKey: String,
        allowed: Boolean
    ) {
        sitePermissionDao?.upsert(
            SitePermissionEntity(
                contextId = contextId,
                origin = origin,
                permission = permissionKey,
                allowed = allowed,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    /** Borra todas las decisiones recordadas de permisos de sitio para el contenedor. */


    /** Borra todas las decisiones recordadas de permisos de sitio para el contenedor. */
    suspend fun clearSitePermissions(contextId: String): Int =
        sitePermissionDao?.deleteByContext(contextId) ?: 0
}
