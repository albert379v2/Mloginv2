package com.albert379v2.mlogin

import com.albert379v2.mlogin.data.TabEntity
import com.albert379v2.mlogin.data.TabProfileEntity
import com.albert379v2.mlogin.ui.BrowserUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regression tests for the blank tab after an Activity recreation
 * (theme/locale/font-scale change): the ViewModel survives with a
 * launched active tab, but the new GeckoEngineManager has no sessions.
 * [BrowserUiState.activeTabToEnsure] decides when the root composable
 * must re-ensure that tab, without auto-launching anything on cold
 * start or while the tab grid is up.
 *
 * Paso 4: la pestaña activa se identifica por su id de PESTAÑA
 * ([TabEntity.id]), no por el id del perfil; el perfil activo va en
 * [BrowserUiState.activeProfileId] y sus pestañas en
 * [BrowserUiState.activeProfileTabs] (la fuente de la cuadrícula de
 * pestañas del perfil).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrowserUiStateRecreationTest {

    private fun profile(id: String) = TabProfileEntity(
        id = id,
        slotNumber = 1,
        label = "Profile $id",
        currentUrl = "https://profile-$id.example/",
        pageTitle = "Profile $id",
        contextId = "ctx_$id",
        profileDirName = "tab_$id"
    )

    private fun tab(
        id: String,
        profileId: String,
        url: String = "https://example.com/",
        title: String = "Example",
        isActive: Boolean = false
    ) = TabEntity(
        id = id,
        profileId = profileId,
        url = url,
        title = title,
        isActive = isActive
    )

    @Test
    fun launchedActiveTabIsEnsuredWhenGridHidden() {
        val active = tab("a_tab", "a", isActive = true)
        val state = BrowserUiState(
            openTabs = listOf(profile("a")),
            activeProfileId = "a",
            activeProfileTabs = listOf(active),
            activeTabId = "a_tab",
            launchedTabIds = setOf("a_tab"),
            showTabGrid = false
        )
        assertEquals(active, state.activeTabToEnsure)
    }

    @Test
    fun coldStartDoesNotAutoLaunch() {
        val state = BrowserUiState(
            openTabs = listOf(profile("a")),
            activeProfileId = null,
            activeProfileTabs = emptyList(),
            activeTabId = null,
            launchedTabIds = emptySet(),
            showTabGrid = true
        )
        assertNull(state.activeTabToEnsure)
    }

    @Test
    fun gridVisibleDoesNotEnsureInBackground() {
        val active = tab("a_tab", "a", isActive = true)
        val state = BrowserUiState(
            openTabs = listOf(profile("a")),
            activeProfileId = "a",
            activeProfileTabs = listOf(active),
            activeTabId = "a_tab",
            launchedTabIds = setOf("a_tab"),
            showTabGrid = true
        )
        assertNull(state.activeTabToEnsure)
    }

    @Test
    fun unlaunchedActiveTabIsNotEnsured() {
        val active = tab("a_tab", "a", isActive = true)
        val state = BrowserUiState(
            openTabs = listOf(profile("a")),
            activeProfileId = "a",
            activeProfileTabs = listOf(active),
            activeTabId = "a_tab",
            launchedTabIds = emptySet(),
            showTabGrid = false
        )
        assertNull(state.activeTabToEnsure)
    }

    @Test
    fun startupShowsProfileListWithoutActiveProfile() {
        val state = BrowserUiState()
        assertTrue(state.showTabGrid)
        assertNull(state.activeProfileId)
        assertNull(state.activeTabId)
        assertNull(state.activeTab)
        assertTrue(state.activeProfileTabs.isEmpty())
        assertFalse(state.canReturnToActiveTab)
        assertNull(state.activeTabToEnsure)
    }

    @Test
    fun activeProfileTabGridShowsOnlyItsTabs() {
        val tabA1 = tab("a_tab", "a", "https://a1.example/", "A1", isActive = true)
        val tabA2 = tab("a_tab_2", "a", "https://a2.example/", "A2")
        val state = BrowserUiState(
            openTabs = listOf(profile("a"), profile("b")),
            activeProfileId = "a",
            activeProfileTabs = listOf(tabA1, tabA2),
            activeTabId = "a_tab",
            launchedTabIds = setOf("a_tab", "a_tab_2"),
            showTabGrid = true
        )
        // La cuadrícula del perfil activo se alimenta de
        // activeProfileTabs: solo pestañas del perfil "a".
        assertTrue(state.activeProfileTabs.all { it.profileId == "a" })
        assertEquals(2, state.activeProfileTabs.size)
        // La vista activa es el perfil "a" con la URL/título de SU
        // pestaña activa, no del perfil "b".
        assertEquals("a", state.activeTab?.id)
        assertEquals("https://a1.example/", state.activeTab?.currentUrl)
        assertEquals("A1", state.activeTab?.pageTitle)
        assertEquals(tabA1, state.activeTabEntity)
        assertTrue(state.canReturnToActiveTab)
    }

    @Test
    fun canCreateNewTabIsLimitedByTabsInActiveProfile() {
        val tenTabs = (1..10).map { n ->
            tab(if (n == 1) "a_tab" else "a_tab_$n", "a", isActive = n == 1)
        }
        val full = BrowserUiState(
            openTabs = listOf(profile("a")),
            activeProfileId = "a",
            activeProfileTabs = tenTabs,
            activeTabId = "a_tab",
            launchedTabIds = setOf("a_tab"),
            showTabGrid = false
        )
        assertFalse(full.canCreateNewTab)

        val nineTabs = tenTabs.dropLast(1)
        assertTrue(full.copy(activeProfileTabs = nineTabs).canCreateNewTab)

        // Sin perfil activo no hay dónde crear una pestaña hija.
        assertFalse(BrowserUiState().canCreateNewTab)
    }

    @Test
    fun activeProfileIdentityIsVisibleInBrowser() {
        // Paso 4b: dentro del navegador el perfil activo se ve
        // siempre (nombre, país/IP, proxy) para no dudar en qué
        // contenedor se está.
        val active = tab("a_tab", "a", isActive = true)
        val withIdentity = profile("a").copy(
            label = "Contenedor 2",
            detectedCountryCode = "us",
            detectedIp = "203.0.113.7",
            proxyType = "HTTP",
            proxyHost = "proxy.example",
            proxyPort = 8080
        )
        val state = BrowserUiState(
            openTabs = listOf(withIdentity),
            activeProfileId = "a",
            activeProfileTabs = listOf(active),
            activeTabId = "a_tab",
            launchedTabIds = setOf("a_tab"),
            showTabGrid = false
        )
        val identity = state.activeProfileIdentity
        assertNotNull(identity)
        assertEquals("Contenedor 2", identity?.label)
        assertEquals("C", identity?.initial)
        assertEquals("US", identity?.countryCode)
        assertEquals("203.0.113.7", identity?.ip)
        assertEquals("Proxy HTTP", identity?.proxyLabel)
        assertTrue((identity?.colorIndex ?: -1) in 0..3)
    }

    @Test
    fun activeProfileIdentityIsNullWithoutActiveProfile() {
        val state = BrowserUiState(
            openTabs = listOf(profile("a")),
            activeProfileId = null,
            activeProfileTabs = emptyList(),
            activeTabId = null,
            launchedTabIds = emptySet(),
            showTabGrid = true
        )
        assertNull(state.activeProfileIdentity)
    }

    @Test
    fun activeProfileIdentityShowsDirectWhenNoProxy() {
        val active = tab("a_tab", "a", isActive = true)
        val state = BrowserUiState(
            openTabs = listOf(profile("a")),
            activeProfileId = "a",
            activeProfileTabs = listOf(active),
            activeTabId = "a_tab",
            launchedTabIds = setOf("a_tab"),
            showTabGrid = false
        )
        assertEquals("Directo", state.activeProfileIdentity?.proxyLabel)
        assertEquals("", state.activeProfileIdentity?.countryCode)
        assertEquals("", state.activeProfileIdentity?.ip)
    }

    @Test
    fun canReturnToActiveTabRequiresLaunchedTab() {
        val active = tab("a_tab", "a", isActive = true)
        val base = BrowserUiState(
            openTabs = listOf(profile("a")),
            activeProfileId = "a",
            activeProfileTabs = listOf(active),
            activeTabId = "a_tab",
            showTabGrid = true
        )
        assertFalse(base.copy(launchedTabIds = emptySet()).canReturnToActiveTab)
        assertTrue(base.copy(launchedTabIds = setOf("a_tab")).canReturnToActiveTab)
    }
}
