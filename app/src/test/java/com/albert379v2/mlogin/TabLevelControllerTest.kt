package com.albert379v2.mlogin

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.albert379v2.mlogin.browser.TabLiveState
import com.albert379v2.mlogin.data.BrowserDatabase
import com.albert379v2.mlogin.data.GeolocationSource
import com.albert379v2.mlogin.data.NewTabProfileConfig
import com.albert379v2.mlogin.data.ProfileRepository
import com.albert379v2.mlogin.data.ProfileStorageManager
import com.albert379v2.mlogin.data.ProfileWithTabs
import com.albert379v2.mlogin.data.TabEntity
import com.albert379v2.mlogin.data.TabRepository
import com.albert379v2.mlogin.ui.FindInPageState
import com.albert379v2.mlogin.ui.ProfileLifecycleController
import com.albert379v2.mlogin.ui.TabLevelController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Nivel PESTAÑA del ViewModel (Paso 4): la pestaña activa se guarda
 * por su id de PESTAÑA ([TabEntity.id]), no por el id del perfil.
 * Seleccionar una pestaña la activa en Room y en la UI; crear una
 * hija la deja como activa visible; cerrar la activa activa otra del
 * mismo perfil (o vuelve a la cuadrícula si no queda ninguna).
 * Sin motor Gecko aquí: se prueban los controladores sobre Room en
 * memoria; la sesión Gecko la verifica el CI / la app.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TabLevelControllerTest {

    private lateinit var db: BrowserDatabase
    private lateinit var storageManager: ProfileStorageManager
    private lateinit var profiles: ProfileRepository
    private lateinit var tabs: TabRepository
    private lateinit var lifecycle: ProfileLifecycleController
    private lateinit var controller: TabLevelController

    private val activeTabId = MutableStateFlow<String?>(null)
    private val launchedTabIds = MutableStateFlow<Set<String>>(emptySet())
    private val showTabGrid = MutableStateFlow(true)
    private val findInPage = MutableStateFlow(FindInPageState())
    private val liveStates = MutableStateFlow<Map<String, TabLiveState>>(emptyMap())

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, BrowserDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        storageManager = ProfileStorageManager(context)
        storageManager.profilesRootDir.deleteRecursively()
        tabs = TabRepository(
            db.profileDao(),
            db.tabDao(),
            db.historyDao(),
            db.sitePermissionDao(),
            db.bookmarkDao(),
            db.profileSessionDao()
        )
        profiles = ProfileRepository(
            db.profileDao(),
            db.tabDao(),
            storageManager,
            db.historyDao(),
            db.sitePermissionDao(),
            db.proxyBankDao(),
            db.bookmarkDao(),
            db.profileSessionDao(),
            db.profileTemplateDao(),
            tabs
        )
    }

    @After
    fun tearDown() {
        db.close()
        storageManager.profilesRootDir.deleteRecursively()
    }

    private fun buildController(scope: kotlinx.coroutines.CoroutineScope) {
        lifecycle = ProfileLifecycleController(
            scope = scope,
            profiles = profiles,
            host = object : ProfileLifecycleController.Host {
                override fun onProfileLaunched(launched: ProfileWithTabs) {}
                override fun onProfileClosed(
                    snapshot: ProfileRepository.ProfileSnapshot
                ) {
                }

                override fun showStatus(message: String) {}
            }
        )
        controller = TabLevelController(
            scope = scope,
            tabs = tabs,
            profiles = profiles,
            lifecycle = lifecycle,
            activeTabId = activeTabId,
            launchedTabIds = launchedTabIds,
            showTabGrid = showTabGrid,
            findInPage = findInPage,
            liveStates = liveStates,
            navigationWriteMutex = Mutex(),
            onTabLimitReached = {}
        )
    }

    /**
     * Los métodos del controlador persisten en Room con scope.launch
     * (fire-and-forget): runCurrent no basta, porque la escritura
     * suspende en el executor de Room y su reanudación llega después
     * de que el test ya leyó el estado viejo. Esperar a que el Flow
     * de Room refleje el cambio es determinista: si ya está, la
     * primera emisión coincide; si no, la emisión del cambio despierta
     * el test. Después advanceUntilIdle drena el resto del trabajo en
     * el dispatcher del test (flujos de UI, callbacks).
     */
    private suspend fun awaitActiveTab(profileId: String, expectedId: String?) {
        db.tabDao().observeTabsForProfile(profileId)
            .first { tabs -> tabs.firstOrNull { it.isActive }?.id == expectedId }
    }

    private suspend fun awaitNoTabs(profileId: String) {
        db.tabDao().observeTabsForProfile(profileId).first { it.isEmpty() }
    }

    @Test
    fun selectTabActivatesTabIdAndPersistsActiveInRoom() = runTest {
        buildController(this)
        val profile = profiles.createNewTab()!!
        val child = tabs.createChildTab(profile, "https://example.com/hija")!!
        // La hija nace activa en Room; seleccionar la principal cambia
        // la activa a ella, por id de pestaña.
        controller.selectTab(profile.activeTabId)
        awaitActiveTab(profile.id, profile.activeTabId)
        advanceUntilIdle()
        assertEquals(profile.activeTabId, activeTabId.value)
        assertFalse(showTabGrid.value)
        assertEquals(
            profile.activeTabId,
            db.tabDao().getActiveTabForProfile(profile.id)?.id
        )
        // Y al revés: seleccionar la hija vuelve a activarla.
        controller.selectTab(child.id)
        awaitActiveTab(profile.id, child.id)
        advanceUntilIdle()
        assertEquals(child.id, activeTabId.value)
        assertEquals(child.id, db.tabDao().getActiveTabForProfile(profile.id)?.id)
    }

    @Test
    fun openChildTabMakesChildTheActiveVisibleTab() = runTest {
        buildController(this)
        val profile = profiles.createNewTab()!!
        // Versión suspendida: al retornar, la hija ya está creada en
        // Room Y marcada activa visible en los flujos de UI. La
        // versión con callback es fire-and-forget y su estado final
        // no es observable de forma determinista: awaitTabsCount(2)
        // se despierta con el upsert en Room, ANTES de que el launch
        // actualice activeTabId/launchedTabIds/showTabGrid, y
        // advanceUntilIdle no drena el executor real de Room
        // (ver openChildTabSuspend). Por eso este test era
        // intermitente: pasó en el CI #13 y falló en el #14 sin que
        // el Paso 4b tocara este camino.
        val created = controller.openChildTabSuspend(
            profile.activeTabId, "https://example.com/hija"
        )
        assertNotNull(created)
        assertEquals(profile.id, created!!.profileId)
        assertEquals(created!!.id, activeTabId.value)
        assertFalse(showTabGrid.value)
        assertTrue(created!!.id in launchedTabIds.value)
        assertEquals(created!!.id, db.tabDao().getActiveTabForProfile(profile.id)?.id)
    }

    @Test
    fun closeTabInProfileActivatesAnotherTabOfTheSameProfile() = runTest {
        buildController(this)
        val profile = profiles.createNewTab()!!
        val child1 = tabs.createChildTab(profile, "https://example.com/1")!!
        val child2 = tabs.createChildTab(profile, "https://example.com/2")!!
        controller.selectTab(child2.id)
        awaitActiveTab(profile.id, child2.id)
        advanceUntilIdle()
        assertEquals(child2.id, activeTabId.value)

        // Cierre con la versión suspendida: al retornar, el borrado en
        // Room, la reasignación de la activa y los flujos de UI ya
        // están hechos. La versión con callback es fire-and-forget y
        // su estado final no es observable de forma determinista
        // (ver closeTabInProfileSuspend).
        val (closed, newActive) = controller.closeTabInProfileSuspend(child2.id)
        awaitActiveTab(profile.id, child1.id)
        advanceUntilIdle()
        assertEquals(child2.id, closed?.id)
        assertNotNull(newActive)
        assertEquals(child1.id, newActive!!.id)
        assertEquals(child1.id, activeTabId.value)
        assertFalse(showTabGrid.value)
        assertFalse(child2.id in launchedTabIds.value)
    }

    @Test
    fun closeLastTabInProfileReturnsToProfileTabGrid() = runTest {
        buildController(this)
        val profile = profiles.createNewTab()!!
        controller.selectTab(profile.activeTabId)
        awaitActiveTab(profile.id, profile.activeTabId)
        advanceUntilIdle()
        assertEquals(profile.activeTabId, activeTabId.value)

        // Igual que en el test anterior: versión suspendida, el
        // retorno es la confirmación de que el cierre terminó.
        val (closed, newActive) = controller.closeTabInProfileSuspend(profile.activeTabId)
        awaitNoTabs(profile.id)
        advanceUntilIdle()
        assertNotNull(closed)
        assertNull(newActive)
        assertNull(activeTabId.value)
        assertTrue(showTabGrid.value)
        assertTrue(db.tabDao().getTabsForProfile(profile.id).isEmpty())
    }

    @Test
    fun selectAndPrepareTabActivatesChildTabWithProfile() = runTest {
        buildController(this)
        // Perfil sin sincronización por IP (geoSource CUSTOM): el perfil
        // por defecto es IP_BASED y selectAndPrepareTab pasaría por
        // runWithPreLaunchSync, que hace una consulta HTTP real de la
        // IP de salida y nunca completa bajo runTest. Este test cubre
        // la activación de la pestaña, no el IP sync (lo cubre
        // ProfileIpSyncTest).
        val profile = profiles.createNewTabWithConfig(
            NewTabProfileConfig(label = "Contenedor 1", geoSource = GeolocationSource.CUSTOM)
        )!!
        val child = tabs.createChildTab(profile, "https://example.com/hija")!!
        var ready: TabEntity? = null
        controller.selectAndPrepareTab(child, profile) { ready = it }
        awaitActiveTab(profile.id, child.id)
        advanceUntilIdle()
        assertEquals(child, ready)
        assertEquals(child.id, activeTabId.value)
        assertFalse(showTabGrid.value)
    }
}
