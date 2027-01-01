package com.albert379v2.mlogin.ui

import android.graphics.Bitmap
import com.albert379v2.mlogin.browser.TabLiveState
import com.albert379v2.mlogin.data.ProfileEntity
import com.albert379v2.mlogin.data.TabEntity
import com.albert379v2.mlogin.data.TabProfileEntity
import com.albert379v2.mlogin.data.TabProfileRepository
import com.albert379v2.mlogin.data.TabRepository

data class FindInPageState(
    val isActive: Boolean = false,
    val query: String = "",
    val currentMatch: Int = 0,
    val totalMatches: Int = 0
)

/**
 * Identidad del perfil activo para la barra del navegador (Paso 4b,
 * estilo GoLogin Android: el contenedor se ve SIEMPRE dentro del
 * navegador, nunca se duda en qué perfil se está). Datos puros, sin
 * Compose: la UI mapea [colorIndex] a un color de la paleta.
 * [countryCode] en mayúsculas o vacío; [ip] la IP detectada por el
 * pre-launch sync o vacío; [proxyLabel] "Directo" o "Proxy HTTP/…".
 */
data class ProfileIdentity(
    val label: String,
    /** Inicial para el avatar (primera letra de [label], o "•"). */
    val initial: String,
    /** Índice determinista en la paleta de avatares (por id de perfil). */
    val colorIndex: Int,
    val countryCode: String,
    val ip: String,
    val proxyLabel: String
) {
    companion object {
        /** Nº de colores de la paleta de avatares de la barra. */
        const val PALETTE_SIZE = 4
    }
}

data class BrowserUiState(
    val openTabs: List<TabProfileEntity> = emptyList(),
    val archivedProfiles: List<TabProfileEntity> = emptyList(),
    /** Id de la PESTAÑA activa ([TabEntity.id], Paso 4), no del perfil. */
    val activeTabId: String? = null,
    val launchedTabIds: Set<String> = emptySet(),
    val showTabGrid: Boolean = true,
    /**
     * Paso 5 (keep-alive): la lista de perfiles está visible con un
     * perfil activo, sin detenerlo. Con showProfileList la raíz
     * muestra la lista de PERFILES; sin él y con showTabGrid, la
     * cuadrícula de PESTAÑAS del perfil activo.
     */
    val showProfileList: Boolean = false,
    val liveStates: Map<String, TabLiveState> = emptyMap(),
    val thumbnails: Map<String, Bitmap> = emptyMap(),
    /** Pestañas activas dormidas por ahorro de memoria (sin sesión viva). */
    val suspendedTabIds: Set<String> = emptySet(),
    val editingTab: TabProfileEntity? = null,
    val renamingTab: TabProfileEntity? = null,
    val closingTabConfirmation: TabProfileEntity? = null,
    val newTabSetupSuggestedSlot: Int? = null,
    val findInPage: FindInPageState = FindInPageState(),
    val statusMessage: String? = null,
    val isInitialized: Boolean = false,
    /** Error al abrir la base de datos (p. ej. salto de esquema sin migración). Los datos no se borraron. */
    val databaseError: String? = null,
    // --- Paso 4: perfil activo y sus pestañas ---------------------------
    /** Id del perfil activo (lo posee ProfileLifecycleController). */
    val activeProfileId: String? = null,
    /** Pestañas del perfil activo, en orden (TabDao.observeTabsForProfile). */
    val activeProfileTabs: List<TabEntity> = emptyList()
) {
    /**
     * La pestaña activa dentro del perfil activo, derivada de
     * [activeProfileTabs] y [activeTabId] (Paso 4): así vale igual
     * construyendo el estado a mano (tests) que desde el ViewModel.
     * Antes era un campo del constructor que por defecto era null y
     * dejaba [activeTab], [canReturnToActiveTab] y [activeTabToEnsure]
     * rotos cuando no se pasaba explícitamente.
     */
    val activeTabEntity: TabEntity?
        get() = activeProfileTabs.firstOrNull { it.id == activeTabId }
    /**
     * Vista "perfil + pestaña activa" (Paso 4): el perfil activo con la
     * URL/título de su pestaña activa. Su [TabProfileEntity.id] sigue
     * siendo el id del PERFIL (lo usan los diálogos y el editor, que
     * editan el perfil); la pestaña activa es [activeTabId] /
     * [activeTabEntity].
     */
    val activeTab: TabProfileEntity?
        get() {
            val profile = activeProfileId?.let { pid ->
                openTabs.firstOrNull { it.id == pid }
            } ?: return null
            val tab = activeTabEntity ?: return profile
            return profile.copy(
                currentUrl = tab.url,
                pageTitle = tab.title,
                lastActiveTabId = tab.id
            )
        }

    val canReturnToActiveTab: Boolean
        get() = activeTabId != null && activeTabId in launchedTabIds &&
            activeTabEntity != null

    /**
     * Active tab whose Gecko session must exist right now: it was already
     * launched by the user and the grid is not covering it. After an
     * Activity recreation the ViewModel survives with this state but the
     * new GeckoEngineManager has no sessions, so the root composable
     * re-ensures this tab instead of showing a blank page. On cold start
     * nothing is launched and the grid is up, so this stays null and no
     * profile auto-launches. Resuelve contra la pestaña activa
     * ([TabEntity], Paso 4), no contra `openTabs` (perfiles).
     */
    val activeTabToEnsure: TabEntity?
        get() = if (!showTabGrid) {
            activeTabEntity?.takeIf { it.id in launchedTabIds }
        } else {
            null
        }

    /**
     * Crear pestaña DENTRO del perfil activo (Paso 4): tope de
     * [TabRepository.MAX_TABS_PER_PROFILE] pestañas por perfil, no de
     * perfiles abiertos. Sin perfil activo no hay dónde crearla.
     */
    val canCreateNewTab: Boolean
        get() = activeProfileId != null &&
            activeProfileTabs.size < TabRepository.MAX_TABS_PER_PROFILE

    /** Crear un perfil nuevo (desde la lista de perfiles): tope de perfiles activos. */
    val canCreateNewProfile: Boolean
        get() = openTabs.size < TabProfileRepository.MAX_OPEN_TABS

    /** Id de la pestaña principal del perfil activo, o null. */
    val activeProfileMainTabId: String?
        get() = activeProfileId?.let { ProfileEntity.tabIdFor(it) }

    /**
     * Identidad del perfil activo para la barra del navegador
     * (Paso 4b): null sin perfil activo. Se deriva de [activeTab]
     * (vista perfil + pestaña activa), así que el nombre, el país,
     * la IP y el proxy son los del contenedor que se está usando.
     */
    val activeProfileIdentity: ProfileIdentity?
        get() {
            val profile = activeTab ?: return null
            val proxy = profile.toProxyConfig()
            val proxyLabel = if (proxy.isConfigured) {
                "Proxy ${proxy.type.displayName}"
            } else {
                "Directo"
            }
            val label = profile.label.ifBlank { "Perfil" }
            return ProfileIdentity(
                label = label,
                initial = label.firstOrNull()?.uppercaseChar()?.toString() ?: "•",
                colorIndex = (profile.id.hashCode() and Int.MAX_VALUE) % ProfileIdentity.PALETTE_SIZE,
                countryCode = profile.detectedCountryCode.trim().uppercase(),
                ip = profile.detectedIp.trim(),
                proxyLabel = proxyLabel
            )
        }
}
