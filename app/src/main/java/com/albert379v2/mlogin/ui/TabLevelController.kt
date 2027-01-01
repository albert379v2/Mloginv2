package com.albert379v2.mlogin.ui

import com.albert379v2.mlogin.browser.ProfileIpSyncRules
import com.albert379v2.mlogin.browser.TabLiveState
import com.albert379v2.mlogin.data.ProfileRepository
import com.albert379v2.mlogin.data.TabEntity
import com.albert379v2.mlogin.data.TabProfileEntity
import com.albert379v2.mlogin.data.TabRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Nivel PESTAÑA del ViewModel (Paso 3 del rediseño).
 *
 * Operaciones sobre la pestaña activa y las pestañas dentro del
 * perfil activo: seleccionar, preparar (IP sync antes del primer
 * lanzamiento), abrir hija, cerrar una pestaña, y persistir la
 * navegación (URL/título) con su historial.
 *
 * Vive en su propio archivo y opera sobre [TabRepository] (y
 * [ProfileRepository] solo para resolver el perfil origen de una
 * hija). El [BrowserViewModel] le pasa los flujos de estado que
 * estas operaciones actualizan y delega en él sus métodos
 * `selectTab` / `selectAndPrepareTab` / `openChildTab` /
 * `onLocationChanged` / `onTitleChanged` / `onProgressChanged` /
 * `onNavigationCapabilitiesChanged` / `closeTabInProfile`.
 *
 * La sincronización previa al lanzamiento la hace el controlador de
 * nivel perfil ([ProfileLifecycleController.runWithPreLaunchSync]);
 * el serializado de las escrituras de navegación es
 * [navigationWriteMutex] (mismo Mutex que antes: los callbacks de
 * ubicación/título llegan rápido y sin orden).
 */
class TabLevelController(
    private val scope: CoroutineScope,
    private val tabs: TabRepository,
    private val profiles: ProfileRepository,
    private val lifecycle: ProfileLifecycleController,
    private val activeTabId: MutableStateFlow<String?>,
    private val launchedTabIds: MutableStateFlow<Set<String>>,
    private val showTabGrid: MutableStateFlow<Boolean>,
    private val findInPage: MutableStateFlow<FindInPageState>,
    private val liveStates: MutableStateFlow<Map<String, TabLiveState>>,
    private val navigationWriteMutex: Mutex,
    /** Mensaje de límite alcanzado (lo compone el ViewModel, que tiene los recursos). */
    private val onTabLimitReached: () -> Unit
) {
    /**
     * Activa una pestaña por su id de PESTAÑA ([TabEntity.id], Paso 4):
     * la pestaña pasa a ser la visible y la activa en Room (así la
     * navegación posterior y el snapshot atribuyen a ella). El perfil
     * activo sigue en [ProfileLifecycleController.activeProfileId].
     */
    fun selectTab(tabId: String) {
        activeTabId.value = tabId
        launchedTabIds.update { it + tabId }
        showTabGrid.value = false
        findInPage.value = FindInPageState()
        scope.launch {
            navigationWriteMutex.withLock {
                tabs.setActiveTab(tabId)
            }
        }
    }

    /**
     * Opens a tab from the profile tab grid. If the tab has not been
     * launched yet in this session AND its profile has any "Basado en
     * IP" setting, resolves exit IP data first ("Preparando perfil…")
     * before activating the GeckoView session. Switching between
     * already-launched tabs stays instant. The IP sync is per PROFILE
     * ([profile]); the tab itself only carries URL/title.
     */
    fun selectAndPrepareTab(
        tab: TabEntity,
        profile: TabProfileEntity,
        onReady: (TabEntity) -> Unit
    ) {
        val needsFirstLaunchSync = tab.id !in launchedTabIds.value &&
            ProfileIpSyncRules.needsIpSync(profile)
        if (!needsFirstLaunchSync) {
            selectTab(tab.id)
            onReady(tab)
            return
        }
        lifecycle.runWithPreLaunchSync(profile) {
            selectTab(tab.id)
            onReady(tab)
        }
    }

    /**
     * Opens a child tab when the USER asks for one (long-press menu ->
     * "Abrir en pestaña hija", o "Nueva pestaña" dentro del perfil
     * activo). La hija es una [TabEntity] DENTRO del perfil origen
     * (mismo contextId/proxy/cookies), no un perfil nuevo. [sourceTabId]
     * es el id de la pestaña origen (Paso 4); el perfil se resuelve
     * desde ella. La hija pasa a ser la pestaña activa visible.
     * [onCreated] recibe la pestaña creada (o null si hay que
     * rechazarla: límite de 10 pestañas por perfil u origen
     * desaparecido); quien llama asegura su sesión Gecko con
     * `ensureTabSession(perfil, hija)`.
     */
    fun openChildTab(
        sourceTabId: String,
        uri: String,
        onCreated: (TabEntity?) -> Unit
    ) {
        scope.launch {
            onCreated(openChildTabSuspend(sourceTabId, uri))
        }
    }

    /**
     * Núcleo suspendido de [openChildTab]: hace TODO el trabajo
     * (resolver el perfil origen, crear la hija en Room, marcarla
     * activa visible en los flujos de UI) y solo devuelve cuando ya
     * está hecho. La versión con callback lo lanza en [scope]
     * (fire-and-forget, como la usa la UI), pero quien necesita
     * observar el resultado —un test, o un llamador que encadene otra
     * acción— llama a esta versión y sabe que al retornar la creación
     * está completa.
     *
     * Por qué hace falta: la versión antigua hacía todo dentro del
     * launch, con la escritura en Room ANTES de actualizar los flujos
     * de UI. El test esperaba `awaitTabsCount(2)`, pero esa emisión
     * del Flow de Room la dispara el upsert dentro de
     * `createChildTab`, ANTES de que el launch reanude y ponga
     * `activeTabId` / `launchedTabIds` / `showTabGrid`. El test podía
     * reanudar y leer el estado viejo, y `advanceUntilIdle()` no
     * ayuda: solo drena el dispatcher del test, no el executor real
     * de Room donde está suspendido el launch. Por eso el test pasaba
     * en el CI #13 y falló en el CI #14 sin que el Paso 4b tocara
     * este camino: es una carrera latente, no una regresión del 4b.
     * Con la versión suspendida no hay carrera que ganar: el retorno
     * ES la confirmación. Mismo patrón que
     * [closeTabInProfileSuspend].
     */
    suspend fun openChildTabSuspend(sourceTabId: String, uri: String): TabEntity? {
        val sourceTab = tabs.getTabById(sourceTabId)
        val source = sourceTab?.let { profiles.getProfileById(it.profileId) }
            ?: profiles.getProfileById(sourceTabId)
            ?: return null
        val child = tabs.createChildTab(source, uri)
        if (child == null) {
            onTabLimitReached()
            return null
        }
        activeTabId.value = child.id
        launchedTabIds.update { it + child.id }
        showTabGrid.value = false
        findInPage.value = FindInPageState()
        return child
    }

    /**
     * Cierra UNA pestaña dentro de su perfil (no el perfil). Limpia su
     * estado vivo de la UI; si era la pestaña activa, activa otra del
     * mismo perfil (la que el repositorio marcó activa al cerrar) y la
     * devuelve en [onClosed] como `newActiveTab`; si no queda ninguna,
     * `newActiveTab` es null y se vuelve a la cuadrícula de pestañas
     * del perfil.
     */
    fun closeTabInProfile(
        tabId: String,
        onClosed: (closed: TabEntity?, newActiveTab: TabEntity?) -> Unit
    ) {
        scope.launch {
            val (closed, newActiveTab) = closeTabInProfileSuspend(tabId)
            onClosed(closed, newActiveTab)
        }
    }

    /**
     * Núcleo suspendido de [closeTabInProfile]: hace TODO el trabajo
     * (borrar en Room, reasignar la activa, actualizar los flujos de
     * UI) y solo devuelve cuando ya está hecho. La versión con
     * callback lo lanza en [scope] (fire-and-forget, como la usa la
     * UI), pero quien necesita observar el resultado —un test, o un
     * llamador que encadene otra acción— llama a esta versión y sabe
     * que al retornar el cierre está completo.
     *
     * Por qué hace falta: el cierre antiguo era solo `scope.launch`
     * y su estado final (activeTabId/showTabGrid/callback) se
     * actualizaba DESPUÉS de varias llamadas suspendidas a Room,
     * que corren en el executor real de Room, no en el dispatcher
     * del test. Esperar a que el Flow de Room emitiese "sin
     * pestañas" no garantizaba nada: esa emisión la dispara el
     * borrado, que ocurre ANTES de que el launch actualice la UI.
     * `advanceUntilIdle()` tampoco ayuda: solo drena el dispatcher
     * del test, no los hilos reales de Room. El test leía entonces
     * el estado viejo (activeTabId todavía con la pestaña cerrada,
     * showTabGrid en false, callback sin llamar) y fallaba de forma
     * intermitente según la carrera. Con la versión suspendida no
     * hay carrera que ganar: el retorno ES la confirmación.
     */
    suspend fun closeTabInProfileSuspend(tabId: String): Pair<TabEntity?, TabEntity?> {
        val wasActive = tabId == activeTabId.value
        val closed = tabs.closeTabInProfile(tabId)
        if (closed != null) {
            launchedTabIds.update { it - tabId }
            // liveStates va por id de PERFIL (los delegates del motor
            // reportan con el id del perfil): su limpieza la hace el
            // ViewModel con closed.profileId.
        }
        val newActiveTab = if (closed != null && wasActive) {
            val next = tabs.getActiveTabForProfile(closed.profileId)
            if (next != null) {
                activeTabId.value = next.id
                launchedTabIds.update { it + next.id }
                showTabGrid.value = false
            } else {
                activeTabId.value = null
                showTabGrid.value = true
            }
            next
        } else {
            null
        }
        return closed to newActiveTab
    }

    fun onLocationChanged(tabId: String, url: String) {
        liveStates.update { map ->
            val prev = map[tabId] ?: TabLiveState()
            map + (tabId to prev.copy(url = url))
        }
        scope.launch {
            navigationWriteMutex.withLock {
                tabs.updateNavigationState(tabId, url = url)
                // Mismo Mutex que la navegación: orden de eventos y sin
                // pisar escrituras. También en incógnito (contenedor
                // aislado que recuerda su estado); borrable desde Historial.
                tabs.recordHistoryVisit(tabId, url)
            }
        }
    }

    fun onTitleChanged(tabId: String, title: String) {
        val currentUrl = liveStates.value[tabId]?.url.orEmpty()
        liveStates.update { map ->
            val prev = map[tabId] ?: TabLiveState()
            map + (tabId to prev.copy(title = title))
        }
        scope.launch {
            navigationWriteMutex.withLock {
                tabs.updateNavigationState(tabId, title = title)
                tabs.updateHistoryTitle(tabId, currentUrl, title)
            }
        }
    }

    fun onProgressChanged(tabId: String, progress: Int, isLoading: Boolean) {
        liveStates.update { map ->
            val prev = map[tabId] ?: TabLiveState()
            map + (tabId to prev.copy(progress = progress, isLoading = isLoading))
        }
    }

    fun onNavigationCapabilitiesChanged(tabId: String, canGoBack: Boolean, canGoForward: Boolean) {
        liveStates.update { map ->
            val prev = map[tabId] ?: TabLiveState()
            map + (tabId to prev.copy(canGoBack = canGoBack, canGoForward = canGoForward))
        }
    }
}
