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
    fun selectTab(tabId: String) {
        activeTabId.value = tabId
        launchedTabIds.update { it + tabId }
        showTabGrid.value = false
        findInPage.value = FindInPageState()
    }

    /**
     * Opens a tab from the grid. If the tab has not been launched yet in this
     * session AND has any "Basado en IP" setting, resolves exit IP data first
     * ("Preparando perfil…") before activating the GeckoView session. Switching
     * between already-launched tabs stays instant.
     */
    fun selectAndPrepareTab(
        tab: TabProfileEntity,
        onReady: (TabProfileEntity) -> Unit
    ) {
        val needsFirstLaunchSync = tab.id !in launchedTabIds.value &&
            ProfileIpSyncRules.needsIpSync(tab)
        if (!needsFirstLaunchSync) {
            selectTab(tab.id)
            onReady(tab)
            return
        }
        lifecycle.runWithPreLaunchSync(tab) { prepared ->
            selectTab(prepared.id)
            onReady(prepared)
        }
    }

    /**
     * Opens a child tab when the USER asks for one (long-press menu ->
     * "Abrir en pestaña hija"). La hija es una [TabEntity] DENTRO del
     * perfil origen (mismo contextId/proxy/cookies), no un perfil
     * nuevo. [onCreated] recibe la pestaña creada (o null si hay que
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
            val source = profiles.getProfileById(sourceTabId)
            if (source == null) {
                onCreated(null)
                return@launch
            }
            val child = tabs.createChildTab(source, uri)
            if (child == null) {
                onTabLimitReached()
                onCreated(null)
                return@launch
            }
            launchedTabIds.update { it + child.id }
            showTabGrid.value = false
            findInPage.value = FindInPageState()
            onCreated(child)
        }
    }

    /**
     * Cierra UNA pestaña dentro de su perfil (no el perfil). Limpia su
     * estado vivo de la UI; si era la pestaña activa, el host debe
     * activar otra (el repositorio ya reasignó la activa en Room).
     */
    fun closeTabInProfile(tabId: String, onClosed: (TabEntity?) -> Unit) {
        scope.launch {
            val closed = tabs.closeTabInProfile(tabId)
            if (closed != null) {
                launchedTabIds.update { it - tabId }
                liveStates.update { it - tabId }
            }
            onClosed(closed)
        }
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
