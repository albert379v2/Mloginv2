package com.albert379v2.mlogin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.albert379v2.mlogin.browser.ContextMenuRequest
import com.albert379v2.mlogin.browser.ProxyBlockLog
import com.albert379v2.mlogin.browser.SitePermissionRequest
import com.albert379v2.mlogin.browser.GeckoEngineManager
import com.albert379v2.mlogin.browser.TabLiveState
import com.albert379v2.mlogin.browser.WebPromptRequest
import com.albert379v2.mlogin.data.TabProfileEntity
import com.albert379v2.mlogin.ui.BrowserUiState
import com.albert379v2.mlogin.ui.BrowserViewModel
import com.albert379v2.mlogin.ui.components.BrowserTopBar
import com.albert379v2.mlogin.ui.components.ContextMenuDialog
import com.albert379v2.mlogin.ui.components.HistoryDialog
import com.albert379v2.mlogin.ui.components.CloseTabConfirmDialog
import com.albert379v2.mlogin.ui.components.ProfileEditorDialog
import com.albert379v2.mlogin.ui.components.ProfileTabGridScreen
import com.albert379v2.mlogin.ui.components.ProfileTemplatesDialog
import com.albert379v2.mlogin.ui.components.ProxyBankDialog
import com.albert379v2.mlogin.ui.components.ProxyBlockLogDialog
import com.albert379v2.mlogin.ui.components.RenameTabDialog
import com.albert379v2.mlogin.ui.components.SessionHealthDialog
import com.albert379v2.mlogin.ui.components.SitePermissionDialog
import com.albert379v2.mlogin.ui.components.TabManagerGridScreen
import com.albert379v2.mlogin.ui.components.WebPromptDialogHost
import com.albert379v2.mlogin.ui.theme.CyberTeal
import com.albert379v2.mlogin.ui.theme.ElevatedContainer
import com.albert379v2.mlogin.ui.theme.HairlineBorder
import com.albert379v2.mlogin.ui.theme.MidnightSurface
import com.albert379v2.mlogin.ui.theme.ObsidianBg
import com.albert379v2.mlogin.ui.theme.SlateTextMuted
import com.albert379v2.mlogin.ui.theme.SlateTextPrimary
import com.albert379v2.mlogin.ui.theme.SlateTextSecondary
import kotlinx.coroutines.launch

@Composable
internal fun MLoginRoot(
    uiState: BrowserUiState,
    engineManager: GeckoEngineManager,
    activity: ComponentActivity,
    viewModel: BrowserViewModel,
    activeWebPrompt: WebPromptRequest?,
    onWebPromptFinished: (WebPromptRequest) -> Unit,
    activeContextMenu: ContextMenuRequest? = null,
    onContextMenuFinished: (ContextMenuRequest) -> Unit = {},
    activeSitePermission: SitePermissionRequest? = null,
    onSitePermissionDecision: (SitePermissionRequest, Boolean, Boolean) -> Unit =
        { _, _, _ -> },
    fullScreenTabId: String? = null
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val sessionHealthReport by viewModel.sessionHealthReport.collectAsStateWithLifecycle()
    val proxyBlockEvents by ProxyBlockLog.events.collectAsStateWithLifecycle()
    var showProxyBlockLog by remember { mutableStateOf(false) }
    val historyProfile by viewModel.historyProfile.collectAsStateWithLifecycle()
    val historyEntries by viewModel.historyEntries.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val previousSessions by viewModel.previousSessions.collectAsStateWithLifecycle()
    val savedProxies by viewModel.savedProxies.collectAsStateWithLifecycle()
    val showProxyBank by viewModel.showProxyBank.collectAsStateWithLifecycle()
    val profileTemplates by viewModel.profileTemplates.collectAsStateWithLifecycle()
    val showTemplates by viewModel.showTemplates.collectAsStateWithLifecycle()
    val batchState by viewModel.batchState.collectAsStateWithLifecycle()
    val preparingProfile by viewModel.preparingProfile.collectAsStateWithLifecycle()
    val activeTab = uiState.activeTab
    val activeLiveState = activeTab?.let { uiState.liveStates[it.id] } ?: TabLiveState()
    // Fullscreen DOM de la pestaña visible: sin barra superior y con las
    // barras del sistema ocultas (modo inmersivo en MainActivity).
    // fullScreenTabId lo reporta el motor con el id del PERFIL (sus
    // delegates van por perfil), así que se compara con activeTab.id,
    // no con activeTabId (id de pestaña, Paso 4).
    val isFullScreen = fullScreenTabId != null &&
        fullScreenTabId == activeTab?.id && !uiState.showTabGrid

    // Do NOT auto-launch profiles on startup: GeckoView sessions start only when the user
    // selects, restores, or creates a profile from the menu. The one
    // exception is an already-launched active tab after an Activity
    // recreation (theme/locale/font-scale change): the ViewModel survives
    // but the new engine has no sessions, so re-ensure the active tab
    // instead of leaving a blank page. ensureTabSession is idempotent
    // and fail-closed for proxy profiles, so this is a no-op in normal
    // composition and never loads a proxy tab direct.
    // Paso 4: activeTabToEnsure es la pestaña activa (TabEntity) y la
    // sesión se asegura con (perfil, pestaña); setVisibleTab recibe el
    // id de la pestaña.
    LaunchedEffect(uiState.activeTabId, uiState.showTabGrid, uiState.launchedTabIds) {
        val tabToEnsure = uiState.activeTabToEnsure
        val profileToEnsure = uiState.activeTab
        if (tabToEnsure != null && profileToEnsure != null) {
            engineManager.ensureTabSession(
                profileToEnsure, tabToEnsure, activity, makeActive = true
            )
        } else {
            engineManager.setVisibleTab(uiState.activeTabId, uiState.showTabGrid)
        }
    }

    // Error de base de datos (salto de esquema sin migración): diálogo
    // bloqueante. Los datos siguen en disco; cerrar la app es la salida
    // segura hasta actualizar a una versión con la migración.
    uiState.databaseError?.let { error ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Base de datos no disponible") },
            text = { Text(error) },
            confirmButton = {
                TextButton(onClick = { activity.finish() }) { Text("Cerrar") }
            }
        )
    }

    // Miniaturas bajo demanda: cargar de disco solo al mostrar la
    // cuadrícula, no todas al arrancar la app.
    LaunchedEffect(uiState.showTabGrid, uiState.openTabs) {
        if (uiState.showTabGrid) {
            viewModel.ensureThumbnailsLoaded(uiState.openTabs)
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        val message = uiState.statusMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeStatusMessage()
        }
    }

    // Paso 5 (keep-alive, como Chrome): el reloj de auto-stop corre
    // en SEGUNDO PLANO. Al salir la app, se anota el momento; al
    // volver, si pasaron 30 minutos el perfil activo se detiene solo
    // (snapshot + cerrar sus sesiones Gecko). Una rotación también
    // dispara ON_STOP/ON_START, pero pasan milisegundos: no detiene
    // nada. Salir a la lista de perfiles NO anota nada: con la app
    // en primer plano el perfil se queda activo hasta Stop.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.noteAppBackgrounded()
                Lifecycle.Event.ON_START -> viewModel.checkAutoStopOnResume { snapshot ->
                    engineManager.closeProfileSessions(
                        tabIds = snapshot.tabIds,
                        contextId = snapshot.contextId,
                        clearContextStorage = false,
                        hasRemainingProfiles = true
                    )
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Handle system Back cleanly across modals, web prompts, find bar, tab grid, and browser history
    BackHandler(
        enabled = isFullScreen ||
            activeSitePermission != null ||
            activeContextMenu != null ||
            activeWebPrompt != null ||
            sessionHealthReport != null ||
            showProxyBlockLog ||
            historyProfile != null ||
            uiState.editingTab != null ||
            uiState.renamingTab != null ||
            uiState.closingTabConfirmation != null ||
            uiState.newTabSetupSuggestedSlot != null ||
            uiState.findInPage.isActive ||
            (uiState.showTabGrid && uiState.canReturnToActiveTab) ||
            activeLiveState.canGoBack
    ) {
        when {
            isFullScreen -> uiState.activeTabId?.let { engineManager.exitFullScreen(it) }
            activeSitePermission != null ->
                onSitePermissionDecision(activeSitePermission, false, false)
            activeContextMenu != null -> onContextMenuFinished(activeContextMenu)
            activeWebPrompt != null -> {
                activeWebPrompt.dismiss()
                onWebPromptFinished(activeWebPrompt)
            }
            sessionHealthReport != null -> viewModel.dismissSessionHealth()
            showProxyBlockLog -> showProxyBlockLog = false
            historyProfile != null -> viewModel.dismissHistory()
            uiState.editingTab != null -> viewModel.dismissTabConfig()
            uiState.renamingTab != null -> viewModel.dismissRenameDialog()
            uiState.closingTabConfirmation != null -> viewModel.dismissCloseTabConfirmation()
            uiState.newTabSetupSuggestedSlot != null -> viewModel.dismissNewTabSetup()
            uiState.findInPage.isActive -> {
                uiState.activeTabId?.let { engineManager.clearFindInPage(it) }
                viewModel.closeFindInPage()
            }
            uiState.showTabGrid && uiState.canReturnToActiveTab -> {
                viewModel.setTabGridVisible(false)
            }
            uiState.activeTabId != null && activeLiveState.canGoBack -> {
                uiState.activeTabId?.let { engineManager.goBack(it) }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            if (!uiState.showTabGrid && !isFullScreen) {
                // Paso 4: la barra opera sobre la PESTAÑA activa
                // (uiState.activeTabId, id de pestaña) para todo lo que
                // toca sesiones Gecko (loadUrl, reload, stop, atrás,
                // adelante, find, desktop, limpiar datos, miniatura).
                // activeTab sigue siendo la vista del PERFIL (proxy,
                // nombre, URL de reserva) para mostrar y para los
                // diálogos, que editan el perfil.
                BrowserTopBar(
                activeTab = activeTab,
                liveState = activeLiveState,
                openTabCount = uiState.activeProfileTabs.size,
                canCreateNewTab = uiState.canCreateNewTab,
                findInPage = uiState.findInPage,
                profileIdentity = uiState.activeProfileIdentity,
                // Paso 5: Stop explícito desde la barra. "Perfiles"
                // ya no detiene: solo va a la lista.
                onStopProfile = activeTab?.let { profile ->
                    {
                        viewModel.stopProfile(profile.id) { snapshot ->
                            engineManager.closeProfileSessions(
                                tabIds = snapshot.tabIds,
                                contextId = snapshot.contextId,
                                clearContextStorage = false,
                                hasRemainingProfiles = true
                            )
                        }
                    }
                },
                onSubmitUrl = { url ->
                    uiState.activeTabId?.let { engineManager.loadUrl(it, url) }
                },
                onReloadOrStop = {
                    uiState.activeTabId?.let { tabId ->
                        if (activeLiveState.isLoading) {
                            engineManager.stop(tabId)
                        } else {
                            engineManager.reload(tabId)
                        }
                    }
                },
                onGoBack = {
                    uiState.activeTabId?.let { engineManager.goBack(it) }
                },
                onGoForward = {
                    uiState.activeTabId?.let { engineManager.goForward(it) }
                },
                onOpenTabGrid = {
                    scope.launch {
                        uiState.activeTabId?.let { tabId ->
                            val bmp = engineManager.captureThumbnail(tabId)
                            if (bmp != null && activeTab != null) {
                                viewModel.saveCapturedThumbnail(
                                    tabId, activeTab.profileDirName, bmp
                                )
                            }
                        }
                        viewModel.setTabGridVisible(true)
                    }
                },
                onNewIsolatedTab = {
                    // Dentro de un perfil activo, "Nueva pestaña" crea
                    // una HIJA en ese perfil (Paso 4), no un perfil
                    // nuevo; crear perfiles solo se hace desde la
                    // lista de perfiles.
                    val profile = activeTab
                    val tabId = uiState.activeTabId
                    if (profile != null && tabId != null) {
                        viewModel.openChildTab(
                            tabId, profile.toSearchEngine().homeUrl
                        ) { child ->
                            if (child != null) {
                                engineManager.ensureTabSession(
                                    profile, child, activity, makeActive = true
                                )
                                engineManager.setVisibleTab(child.id, false)
                            }
                        }
                    } else {
                        viewModel.requestNewTabSetup()
                    }
                },
                onConfigureProxy = {
                    activeTab?.let { viewModel.openTabConfig(it) }
                },
                onCheckSessionHealth = {
                    activeTab?.let { tab ->
                        viewModel.openSessionHealth(tab) { target ->
                            engineManager.runBackgroundCheckMyIp(target, activity)
                        }
                    }
                },
                onOpenProxyBlockLog = {
                    showProxyBlockLog = true
                },
                onRenameTab = {
                    activeTab?.let { viewModel.openRenameDialog(it) }
                },
                onClearTabData = {
                    activeTab?.let { tab ->
                        viewModel.clearActiveTabData(tab) {
                            uiState.activeTabId?.let { tabId ->
                                engineManager.clearTabData(tabId) {
                                    viewModel.purgeContextAfterGeckoClear(tab.contextId, tab.label)
                                }
                            }
                        }
                    }
                },
                onToggleDesktopSite = {
                    activeTab?.let { tab ->
                        viewModel.toggleDesktopMode(tab.id) { enabled ->
                            uiState.activeTabId?.let { tabId ->
                                engineManager.setDesktopMode(tabId, enabled)
                            }
                        }
                    }
                },
                onOpenFindInPage = {
                    viewModel.openFindInPage()
                },
                onOpenHistory = {
                    activeTab?.let { viewModel.openHistory(it) }
                },
                onAddBookmark = {
                    activeTab?.let { tab ->
                        val url = activeLiveState.url.ifBlank { tab.currentUrl }
                        val title = activeLiveState.title.ifBlank { tab.pageTitle }
                        viewModel.addBookmark(tab, url, title)
                    }
                },
                onOpenProxyBank = {
                    viewModel.openProxyBank()
                },
                onShareLink = {
                    val url = activeLiveState.url.ifBlank { activeTab?.currentUrl.orEmpty() }
                    if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
                        shareLink(activity, url, activeLiveState.title)
                    } else {
                        viewModel.showStatusMessage(
                            activity.getString(R.string.no_link_to_share_msg)
                        )
                    }
                },
                onCopyLink = {
                    val url = activeLiveState.url.ifBlank { activeTab?.currentUrl.orEmpty() }
                    if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
                        copyToClipboard(activity, url)
                        viewModel.showStatusMessage(
                            activity.getString(R.string.link_copied_msg)
                        )
                    } else {
                        viewModel.showStatusMessage(
                            activity.getString(R.string.no_link_to_share_msg)
                        )
                    }
                },
                onFindQueryChange = { query ->
                    viewModel.updateFindQuery(query)
                    uiState.activeTabId?.let { tabId ->
                        if (query.isEmpty()) {
                            engineManager.clearFindInPage(tabId)
                            viewModel.updateFindMatches(0, 0)
                        } else {
                            engineManager.findInPage(tabId, query, backwards = false) { cur, tot ->
                                viewModel.updateFindMatches(cur, tot)
                            }
                        }
                    }
                },
                onFindNext = {
                    uiState.activeTabId?.let { tabId ->
                        val q = uiState.findInPage.query
                        if (q.isNotEmpty()) {
                            engineManager.findInPage(tabId, null, backwards = false) { cur, tot ->
                                viewModel.updateFindMatches(cur, tot)
                            }
                        }
                    }
                },
                onFindPrevious = {
                    uiState.activeTabId?.let { tabId ->
                        val q = uiState.findInPage.query
                        if (q.isNotEmpty()) {
                            engineManager.findInPage(tabId, null, backwards = true) { cur, tot ->
                                viewModel.updateFindMatches(cur, tot)
                            }
                        }
                    }
                },
                    onCloseFindInPage = {
                        uiState.activeTabId?.let { engineManager.clearFindInPage(it) }
                        viewModel.closeFindInPage()
                    }
                )
            }

            // Persistent FrameLayout holding all live GeckoView instances in memory
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        setBackgroundColor(0xFF17171A.toInt())
                        engineManager.attachContainer(this)
                    }
                },
                update = { frame ->
                    engineManager.attachContainer(frame)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }

        // Grid overlay (opaque surface prevents bleed/click-through).
        // Paso 4b (estilo GoLogin Android): tres niveles visibles, pero
        // la cuadrícula de pestañas ya NO es un paso intermedio al
        // abrir un perfil — lanzar un perfil abre directo el navegador
        // (onProfileLaunched pone showTabGrid en false) y la cuadrícula
        // solo se abre desde el botón contador de la barra, como vista
        // general de las pestañas del perfil activo:
        // a. Sin perfil activo, o con showProfileList (Paso 5): lista
        //    de PERFILES (TabManagerGridScreen). Con perfil activo la
        //    lista ya NO lo detiene: sigue en marcha hasta Stop o el
        //    auto-stop de 30 minutos en segundo plano.
        // b. Con perfil activo y cuadrícula abierta desde el contador:
        //    solo las PESTAÑAS de ese perfil (ProfileTabGridScreen).
        // c. Sin cuadrícula: el navegador (BrowserTopBar + GeckoView).
        if (uiState.showTabGrid) {
            Surface(
                color = ObsidianBg,
                modifier = Modifier.fillMaxSize()
            ) {
                val activeProfile = uiState.activeTab
                if (activeProfile != null && !uiState.showProfileList) {
                    ProfileTabGridScreen(
                        profile = activeProfile,
                        tabs = uiState.activeProfileTabs,
                        activeTabId = uiState.activeTabId,
                        launchedTabIds = uiState.launchedTabIds,
                        suspendedTabIds = uiState.suspendedTabIds,
                        activeTabLiveState = activeLiveState,
                        thumbnails = uiState.thumbnails,
                        canCreateNewTab = uiState.canCreateNewTab,
                        canReturnToActiveTab = uiState.canReturnToActiveTab,
                        onSelectTab = { tab ->
                            viewModel.selectAndPrepareTab(tab, activeProfile) { selected ->
                                engineManager.ensureTabSession(
                                    activeProfile, selected, activity, makeActive = true
                                )
                                engineManager.setVisibleTab(selected.id, false)
                                viewModel.ensureInitialHealthCheckIfNeeded(activeProfile) { target ->
                                    engineManager.runBackgroundCheckMyIp(target, activity)
                                }
                            }
                        },
                        onCloseTab = { tab ->
                            viewModel.closeTabInProfile(tab.id) { _, newActiveTab ->
                                engineManager.closeTabSession(
                                    tab.id, clearContextStorage = false
                                )
                                if (newActiveTab != null) {
                                    engineManager.ensureTabSession(
                                        activeProfile, newActiveTab, activity, makeActive = true
                                    )
                                    engineManager.setVisibleTab(newActiveTab.id, false)
                                }
                            }
                        },
                        onCreateNewTab = {
                            // Paso 4b: sin pestaña activa (perfil con 0
                            // pestañas, cuadrícula vacía) la fuente es
                            // el PERFIL: openChildTab resuelve el perfil
                            // desde su id. Antes, con activeTabId null,
                            // el botón no hacía nada.
                            val sourceId = uiState.activeTabId ?: activeProfile.id
                            viewModel.openChildTab(
                                sourceId, activeProfile.toSearchEngine().homeUrl
                            ) { child ->
                                if (child != null) {
                                    engineManager.ensureTabSession(
                                        activeProfile, child, activity, makeActive = true
                                    )
                                    engineManager.setVisibleTab(child.id, false)
                                }
                            }
                        },
                        onBackToProfiles = {
                            // Paso 5 (keep-alive): "Perfiles" solo va
                            // a la lista; el perfil sigue ACTIVE con
                            // sus sesiones vivas. Detener es solo el
                            // botón Stop (onStopProfile) o el
                            // auto-stop de 30 minutos en segundo plano.
                            viewModel.goToProfileList()
                        },
                        onStopProfile = {
                            viewModel.stopProfile(activeProfile.id) { snapshot ->
                                engineManager.closeProfileSessions(
                                    tabIds = snapshot.tabIds,
                                    contextId = snapshot.contextId,
                                    clearContextStorage = false,
                                    hasRemainingProfiles = true
                                )
                            }
                        },
                        onReturnToActiveTab = {
                            viewModel.setTabGridVisible(false)
                        }
                    )
                } else {
                    TabManagerGridScreen(
                        openTabs = uiState.openTabs,
                        archivedProfiles = uiState.archivedProfiles,
                        activeProfileId = uiState.activeProfileId,
                        canReturnToActiveTab = uiState.canReturnToActiveTab,
                        liveStates = uiState.liveStates,
                        thumbnails = uiState.thumbnails,
                        canCreateNewProfile = uiState.canCreateNewProfile,
                        onSelectTab = { tab ->
                            viewModel.launchProfile(tab.id) { launched ->
                                val prepared = TabProfileEntity.from(launched)
                                val active = launched.activeTab()
                                if (active != null) {
                                    engineManager.ensureTabSession(
                                        prepared, active, activity, makeActive = true
                                    )
                                    engineManager.setVisibleTab(active.id, false)
                                    viewModel.ensureInitialHealthCheckIfNeeded(prepared) { target ->
                                        engineManager.runBackgroundCheckMyIp(target, activity)
                                    }
                                }
                            }
                        },
                        onCreateNewTab = {
                            viewModel.requestNewTabSetup()
                        },
                        onRequestCloseTab = { tab ->
                            viewModel.requestCloseTab(tab)
                        },
                        onEditTabConfig = { tab ->
                            viewModel.openTabConfig(tab)
                        },
                        onRestoreArchived = { archived ->
                            viewModel.restoreArchivedProfile(archived.id) { restored ->
                                engineManager.ensureTabSession(restored, activity, makeActive = true)
                                engineManager.setVisibleTab(restored.activeTabId, false)
                                viewModel.ensureInitialHealthCheckIfNeeded(restored) { target ->
                                    engineManager.runBackgroundCheckMyIp(target, activity)
                                }
                            }
                        },
                        onEditArchived = { archived ->
                            viewModel.openTabConfig(archived)
                        },
                        onDeleteArchived = { archived ->
                            viewModel.deleteArchivedProfile(archived.id) { deleted, hasRemaining, contextStillUsed ->
                                // A sibling child tab may share this contextId;
                                // clearing it would wipe the sibling's data.
                                if (!contextStillUsed) {
                                    engineManager.clearContextStorageOnly(
                                        contextId = deleted.contextId,
                                        hasRemainingProfiles = hasRemaining
                                    ) {
                                        viewModel.purgeContextAfterGeckoClear(deleted.contextId, deleted.label)
                                    }
                                }
                            }
                        },
                        onReturnToActiveTab = {
                            viewModel.setTabGridVisible(false)
                        },
                        onOpenProxyBank = {
                            viewModel.openProxyBank()
                        },
                        savedProxyCount = savedProxies.size,
                        onCloneProfile = { tab ->
                            viewModel.cloneProfile(tab)
                        },
                        onSaveOrganization = { tab, folder, tags, status, pinned ->
                            viewModel.saveOrganization(
                                tabId = tab.id,
                                folderName = folder,
                                tagsInput = tags,
                                statusLabel = status,
                                isPinned = pinned
                            )
                        },
                        onOpenTemplates = {
                            viewModel.openTemplates()
                        },
                        templateCount = profileTemplates.size,
                        onSaveAsTemplate = { tab, templateName ->
                            viewModel.saveTemplateFromProfile(tab, templateName)
                        }
                    )
                }
            }
        }

        // Editor de perfil por secciones (editable también tras crear).
        uiState.editingTab?.let { tab ->
            ProfileEditorDialog(
                tab = tab,
                suggestedSlot = tab.slotNumber,
                allProfiles = uiState.openTabs + uiState.archivedProfiles,
                onDismiss = { viewModel.dismissTabConfig() },
                onSave = { updatedConfig ->
                    viewModel.saveFullTabConfiguration(tab.id, updatedConfig) { updated ->
                        engineManager.applyUpdatedProfile(updated, reloadPage = true)
                    }
                },
                savedProxies = savedProxies,
                onSaveProxyToBank = { entry ->
                    viewModel.saveProxyToBank(entry, isEdit = false)
                },
                onAnalyzeSession = { candidate ->
                    viewModel.openSessionHealth(candidate) { target ->
                        engineManager.runBackgroundCheckMyIp(target, activity)
                    }
                },
                onResetSitePermissions = { candidate, onDone ->
                    viewModel.clearSitePermissions(candidate, onDone)
                },
                onOpenHistory = { candidate ->
                    viewModel.dismissTabConfig()
                    viewModel.openHistory(candidate)
                },
                onDeleteProfile = { candidate ->
                    viewModel.dismissTabConfig()
                    if (candidate.isOpen) {
                        viewModel.requestCloseTab(candidate)
                    } else {
                        viewModel.deleteArchivedProfile(candidate.id) {
                                deleted, hasRemaining, contextStillUsed ->
                            if (!contextStillUsed) {
                                engineManager.clearContextStorageOnly(
                                    contextId = deleted.contextId,
                                    hasRemainingProfiles = hasRemaining
                                ) {
                                    viewModel.purgeContextAfterGeckoClear(
                                        deleted.contextId, deleted.label
                                    )
                                }
                            }
                        }
                    }
                }
            )
        }

        sessionHealthReport?.let { report ->
            SessionHealthDialog(
                report = report,
                onDismiss = { viewModel.dismissSessionHealth() },
                onRefresh = {
                    val target = viewModel.getCurrentSessionHealthProfile() ?: return@SessionHealthDialog
                    viewModel.startSessionHealthCheck(target) { p ->
                        engineManager.runBackgroundCheckMyIp(p, activity)
                    }
                },
                onAlignWithIp = { timezone, locale ->
                    viewModel.alignSessionProfileWithIp(
                        timezone = timezone,
                        locale = locale,
                        onUpdated = { updated ->
                            engineManager.applyUpdatedProfile(updated, reloadPage = true)
                        },
                        runBackgroundCheck = { p ->
                            engineManager.runBackgroundCheckMyIp(p, activity)
                        }
                    )
                },
                onOpenCheckMyIpInTab = {
                    val target = viewModel.getCurrentSessionHealthProfile()
                    viewModel.dismissSessionHealth()
                    viewModel.dismissTabConfig()
                    if (target != null) {
                        if (target.isOpen) {
                            viewModel.selectTab(target.activeTabId)
                            engineManager.ensureTabSession(target, activity, makeActive = true)
                            engineManager.setVisibleTab(target.activeTabId, false)
                            engineManager.loadUrl(target.activeTabId, "https://checkmyip.com/es")
                        } else {
                            viewModel.restoreArchivedProfile(target.id) { restored ->
                                engineManager.ensureTabSession(restored, activity, makeActive = true)
                                engineManager.setVisibleTab(restored.activeTabId, false)
                                engineManager.loadUrl(restored.activeTabId, "https://checkmyip.com/es")
                            }
                        }
                    }
                }
            )
        }

        if (showProxyBlockLog) {
            ProxyBlockLogDialog(
                events = proxyBlockEvents,
                onCopyAll = { text ->
                    val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("MLogin Proxy Block Log", text))
                },
                onClear = { ProxyBlockLog.clear() },
                onDismiss = { showProxyBlockLog = false }
            )
        }

        // Rename Tab Dialog
        uiState.renamingTab?.let { tab ->
            RenameTabDialog(
                tab = tab,
                onDismiss = { viewModel.dismissRenameDialog() },
                onSave = { newLabel ->
                    viewModel.renameTab(tab.id, newLabel)
                }
            )
        }

        // Nuevo perfil: mismo editor por secciones, sin perfil previo.
        uiState.newTabSetupSuggestedSlot?.let { slot ->
            ProfileEditorDialog(
                tab = null,
                suggestedSlot = slot,
                allProfiles = uiState.openTabs + uiState.archivedProfiles,
                onDismiss = { viewModel.dismissNewTabSetup() },
                savedProxies = savedProxies,
                onSaveProxyToBank = { entry ->
                    viewModel.saveProxyToBank(entry, isEdit = false)
                },
                onSave = { config ->
                    viewModel.createNewTabWithConfig(config) { created ->
                        engineManager.ensureTabSession(created, activity, makeActive = true)
                        engineManager.setVisibleTab(created.activeTabId, false)
                        viewModel.ensureInitialHealthCheckIfNeeded(created) { target ->
                            engineManager.runBackgroundCheckMyIp(target, activity)
                        }
                    }
                }
            )
        }

        // Plantillas y creación en lote: perfiles nuevos en disco,
        // sin abrirse ni consumir límite de pestañas.
        if (showTemplates) {
            ProfileTemplatesDialog(
                templates = profileTemplates,
                savedProxies = savedProxies,
                batchState = batchState,
                onDismiss = { viewModel.dismissTemplates() },
                onDeleteTemplate = { template ->
                    viewModel.deleteTemplate(template)
                },
                onCreateBatch = { template, count, pattern, mode, sameProxy, autodetect ->
                    viewModel.createProfilesBatch(
                        template = template,
                        count = count,
                        namePattern = pattern,
                        mode = mode,
                        sameProxy = sameProxy,
                        autodetect = autodetect
                    )
                },
                onCancelBatch = { viewModel.cancelProfilesBatch() },
                onDismissBatchResult = { viewModel.dismissBatchResult() }
            )
        }

        // Banco de proxies: copias independientes de los perfiles.
        if (showProxyBank) {
            ProxyBankDialog(
                entries = savedProxies,
                allProfiles = uiState.openTabs + uiState.archivedProfiles,
                onDismiss = { viewModel.dismissProxyBank() },
                onSave = { entry, isEdit ->
                    viewModel.saveProxyToBank(entry, isEdit)
                },
                onDelete = { entry -> viewModel.deleteProxyFromBank(entry) },
                onImport = { entries -> viewModel.importProxiesToBank(entries) },
                onCopyExport = { text ->
                    copyToClipboard(activity, text)
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            "Banco copiado. Contiene credenciales: " +
                                "pégalo solo donde confíes."
                        )
                    }
                }
            )
        }

        // Close Tab Wipe / Keep Data Confirmation Dialog
        uiState.closingTabConfirmation?.let { tab ->
            CloseTabConfirmDialog(
                tab = tab,
                onDismiss = { viewModel.dismissCloseTabConfirmation() },
                onCloseAndKeepData = {
                    // Botón stop (Paso 2): guardar en silencio y
                    // liberar el motor SIN borrar el storage del
                    // perfil, para restaurarlo después.
                    viewModel.stopProfile(tab.id) { snapshot ->
                        engineManager.closeProfileSessions(
                            tabIds = snapshot.tabIds,
                            contextId = snapshot.contextId,
                            clearContextStorage = false,
                            hasRemainingProfiles = true
                        )
                    }
                },
                onCloseAndWipeData = {
                    viewModel.confirmCloseTab(tab.id, wipeData = true) { closed, hasRemaining, contextStillUsed, tabIds ->
                        // Solo se borra el contexto cuando ningún otro
                        // perfil (heredado de la migración v15) sigue
                        // usándolo.
                        engineManager.closeProfileSessions(
                            tabIds = tabIds,
                            contextId = closed.contextId,
                            clearContextStorage = !contextStillUsed,
                            hasRemainingProfiles = hasRemaining
                        ) {
                            if (!contextStillUsed) {
                                viewModel.purgeContextAfterGeckoClear(closed.contextId, closed.label)
                            }
                        }
                    }
                }
            )
        }

        // Historial/marcadores/sesiones del contenedor: abrir carga en
        // ESE perfil (restaurándolo si está en disco) por el flujo
        // fail-closed existente (loadUrl), nunca en otro perfil.
        historyProfile?.let { profile ->
            HistoryDialog(
                profile = profile,
                entries = historyEntries,
                bookmarks = bookmarks,
                previousSessions = previousSessions,
                onDismiss = { viewModel.dismissHistory() },
                onOpenEntry = { url ->
                    viewModel.dismissHistory()
                    if (profile.isOpen) {
                        viewModel.selectTab(profile.activeTabId)
                        engineManager.ensureTabSession(profile, activity, makeActive = true)
                        engineManager.setVisibleTab(profile.activeTabId, false)
                        engineManager.loadUrl(profile.activeTabId, url)
                    } else {
                        viewModel.restoreArchivedProfile(profile.id) { restored ->
                            engineManager.ensureTabSession(
                                restored, activity, makeActive = true
                            )
                            engineManager.setVisibleTab(restored.activeTabId, false)
                            engineManager.loadUrl(restored.activeTabId, url)
                        }
                    }
                },
                onDeleteEntry = { entryId -> viewModel.deleteHistoryEntry(entryId) },
                onClearHistory = { viewModel.clearHistoryForCurrentProfile() },
                onDeleteBookmark = { id -> viewModel.deleteBookmark(id) },
                onDeleteSession = { id -> viewModel.deletePreviousSession(id) },
                onClearSessions = { viewModel.clearPreviousSessionsForCurrentProfile() }
            )
        }

        // Long-press context menu for links/images. Opening in another
        // profile loads through that profile's own proxy and fail-closed
        // gate; child tabs share the source container (PR #7 flow).
        activeContextMenu?.let { request ->
            val sourceTab = uiState.openTabs.firstOrNull { it.id == request.tabId }
            val otherProfiles = (uiState.openTabs + uiState.archivedProfiles)
                .filter { it.id != request.tabId && it.contextId != sourceTab?.contextId }
            ContextMenuDialog(
                request = request,
                otherProfiles = otherProfiles,
                onDismiss = { onContextMenuFinished(request) },
                onOpenInChildTab = { uri ->
                    onContextMenuFinished(request)
                    val sourceProfile =
                        uiState.openTabs.firstOrNull { it.id == request.tabId }
                    // request.tabId lo reporta el motor con el id del
                    // PERFIL; la hija se abre desde la pestaña activa
                    // de ese perfil (o el id del perfil como respaldo,
                    // que openChildTab también resuelve).
                    val sourceTabId = sourceProfile?.activeTabId ?: request.tabId
                    viewModel.openChildTab(sourceTabId, uri) { child ->
                        if (child != null && sourceProfile != null) {
                            engineManager.ensureTabSession(
                                sourceProfile, child, activity, makeActive = true
                            )
                            engineManager.setVisibleTab(child.id, false)
                        }
                    }
                },
                onOpenInProfile = { profile, uri ->
                    onContextMenuFinished(request)
                    if (profile.isOpen) {
                        viewModel.selectTab(profile.activeTabId)
                        engineManager.ensureTabSession(profile, activity, makeActive = true)
                        engineManager.setVisibleTab(profile.activeTabId, false)
                        engineManager.loadUrl(profile.activeTabId, uri)
                    } else {
                        viewModel.restoreArchivedProfile(profile.id) { restored ->
                            engineManager.ensureTabSession(restored, activity, makeActive = true)
                            engineManager.setVisibleTab(restored.activeTabId, false)
                            engineManager.loadUrl(restored.activeTabId, uri)
                        }
                    }
                },
                onCopyLink = { uri ->
                    onContextMenuFinished(request)
                    copyToClipboard(activity, uri)
                    viewModel.showStatusMessage(activity.getString(R.string.link_copied_msg))
                },
                onShareLink = { uri ->
                    onContextMenuFinished(request)
                    shareLink(activity, uri, null)
                },
                onSaveImage = { uri ->
                    onContextMenuFinished(request)
                    // saveImage busca la sesión por id de PESTAÑA;
                    // request.tabId es el id del perfil (delegates).
                    val tabId = sourceTab?.activeTabId ?: request.tabId
                    engineManager.saveImage(tabId, uri, request.pageUri)
                },
                onCopyImageAddress = { uri ->
                    onContextMenuFinished(request)
                    copyToClipboard(activity, uri)
                    viewModel.showStatusMessage(
                        activity.getString(R.string.image_address_copied_msg)
                    )
                },
                onExternalLinkRefused = {
                    onContextMenuFinished(request)
                    viewModel.showStatusMessage(
                        "Enlace externo no abierto para no salir del contenedor."
                    )
                }
            )
        }

        // Permiso de sitio (ubicación, cámara, micrófono, notificaciones):
        // una vez / siempre / bloquear, recordado por contenedor+origen.
        activeSitePermission?.let { request ->
            SitePermissionDialog(
                request = request,
                onDecision = onSitePermissionDecision
            )
        }

        // Native dark-theme prompts for <select> dropdowns, alerts, confirms, text/date/color inputs, and files
        activeWebPrompt?.let { prompt ->
            WebPromptDialogHost(
                prompt = prompt,
                onFinished = { onWebPromptFinished(prompt) }
            )
        }

        // Pre-launch overlay while resolving "Basado en IP" settings before opening the page
        preparingProfile?.let { state ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBg.copy(alpha = 0.78f))
                    .testTag("preparing_profile_overlay"),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MidnightSurface,
                    border = BorderStroke(1.dp, HairlineBorder.copy(alpha = 0.8f)),
                    modifier = Modifier
                        .padding(horizontal = 32.dp)
                        .widthIn(max = 320.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            color = CyberTeal,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "Preparando \"${state.label}\"…",
                            style = MaterialTheme.typography.titleSmall,
                            color = SlateTextPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = state.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        TextButton(
                            onClick = { viewModel.skipPreparingProfile() },
                            modifier = Modifier.testTag("preparing_profile_skip_button")
                        ) {
                            Text("Omitir", color = SlateTextMuted)
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = ElevatedContainer,
                contentColor = SlateTextPrimary
            )
        }
    }
}




/** Explicit user action: share the URL they are looking at. */
private fun shareLink(context: Context, url: String, title: String?) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, url)
        if (!title.isNullOrBlank()) {
            putExtra(Intent.EXTRA_SUBJECT, title)
        }
    }
    context.startActivity(
        Intent.createChooser(intent, context.getString(R.string.share_link_chooser))
    )
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("MLogin", text))
}
