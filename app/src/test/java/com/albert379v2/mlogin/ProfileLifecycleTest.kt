package com.albert379v2.mlogin

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.albert379v2.mlogin.data.BrowserDatabase
import com.albert379v2.mlogin.data.ProfileEntity
import com.albert379v2.mlogin.data.ProfileStorageManager
import com.albert379v2.mlogin.data.TabProfileRepository
import kotlinx.coroutines.flow.first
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
 * Ciclo de vida del perfil (Paso 2, estilo GoLogin): un perfil abre el
 * motor y dentro lleva muchas pestañas normales; al cerrar o cambiar se
 * guarda su snapshot en silencio y se restaura por URL. Solo un perfil
 * activo a la vez. Sin motor Gecko aquí: se prueba el repositorio
 * (Room + snapshot); el cierre de sesiones Gecko lo verifica el CI
 * de integración / la app.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProfileLifecycleTest {

    private lateinit var db: BrowserDatabase
    private lateinit var storageManager: ProfileStorageManager
    private lateinit var repository: TabProfileRepository

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, BrowserDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        storageManager = ProfileStorageManager(context)
        storageManager.profilesRootDir.deleteRecursively()
        repository = TabProfileRepository(
            db.profileDao(),
            db.tabDao(),
            storageManager,
            db.historyDao(),
            db.sitePermissionDao(),
            db.proxyBankDao(),
            db.bookmarkDao(),
            db.profileSessionDao()
        )
    }

    @After
    fun tearDown() {
        db.close()
        storageManager.profilesRootDir.deleteRecursively()
    }

    @Test
    fun childTabIsATabInsideTheProfileNotANewProfile() = runTest {
        val profile = repository.createNewTab()!!
        val before = db.profileDao().countAllProfiles()

        val child = repository.createChildTab(profile, "https://example.com/hija")!!
        assertEquals(profile.id, child.profileId)
        assertTrue(child.id.startsWith("${profile.id}_tab_"))
        // Ninguna fila de perfil nueva: la hija no consume el tope
        // de 10 perfiles ni comparte contextId como fila.
        assertEquals(before, db.profileDao().countAllProfiles())

        val tabs = repository.getTabsForProfile(profile.id)
        assertEquals(2, tabs.size)
        assertEquals(child.id, repository.getActiveTabForProfile(profile.id)?.id)
        assertEquals(child.id, db.profileDao().getProfileById(profile.id)?.lastActiveTabId)
    }

    @Test
    fun childTabLimitIsTenPerProfile() = runTest {
        val profile = repository.createNewTab()!!
        // La principal + 9 hijas = 10 pestañas.
        repeat(9) { i ->
            assertNotNull(repository.createChildTab(profile, "https://example.com/$i"))
        }
        assertEquals(10, repository.getTabsForProfile(profile.id).size)
        // La 11ª se rechaza, sin crear fila nueva.
        assertNull(repository.createChildTab(profile, "https://example.com/once"))
        assertEquals(10, repository.getTabsForProfile(profile.id).size)
    }

    @Test
    fun closeTabInProfileDeletesOnlyThatTab() = runTest {
        val profile = repository.createNewTab()!!
        val child = repository.createChildTab(profile, "https://example.com/hija")!!
        val mainTabId = "${profile.id}_tab"

        val closed = repository.closeTabInProfile(child.id)!!
        assertEquals(child.id, closed.id)
        // El perfil sigue vivo con su pestaña principal, que vuelve
        // a ser la activa; el historial del contenedor no se toca.
        assertEquals(1, repository.getTabsForProfile(profile.id).size)
        assertEquals(mainTabId, repository.getActiveTabForProfile(profile.id)?.id)
        assertNotNull(db.profileDao().getProfileById(profile.id))
    }

    @Test
    fun closeProfileSavesSnapshotSilentlyAndKeepsTabs() = runTest {
        val profile = repository.createNewTab()!!
        repository.updateNavigationState(profile.id, url = "https://example.com/a", title = "A")
        repository.createChildTab(profile, "https://example.com/hija")!!

        val snapshot = repository.closeProfile(profile.id)!!
        assertEquals(profile.id, snapshot.profileId)
        assertEquals(2, snapshot.tabCount)
        assertEquals(1, snapshot.snapshotVersion)
        assertTrue(snapshot.snapshotUpdatedAt > 0L)
        assertEquals(
            repository.getActiveTabForProfile(profile.id)?.id,
            snapshot.lastActiveTabId
        )
        // Estado CLOSED, pero las pestañas SIGUEN en Room: no se
        // borra nada al cerrar (el storage tampoco se toca).
        assertEquals(ProfileEntity.STATE_CLOSED, db.profileDao().getProfileById(profile.id)?.state)
        assertEquals(2, repository.getTabsForProfile(profile.id).size)
        // Cerrar un perfil ya cerrado no duplica nada.
        val again = repository.closeProfile(profile.id)!!
        assertEquals(2, again.tabCount)
        assertEquals(snapshot.snapshotUpdatedAt, again.snapshotUpdatedAt)
    }

    @Test
    fun launchProfileRestoresTabsByUrl() = runTest {
        val profile = repository.createNewTab()!!
        repository.updateNavigationState(profile.id, url = "https://example.com/a", title = "A")
        repository.createChildTab(profile, "https://example.com/hija")!!
        repository.closeProfile(profile.id)

        val launched = repository.launchProfile(profile.id)!!
        assertTrue(launched.profile.isActive)
        // Fase 1: restauración por URL, con las mismas URLs.
        val urls = repository.restoreProfileTabs(profile.id).map { it.url }
        assertEquals(
            listOf("https://example.com/a", "https://example.com/hija"),
            urls
        )
    }

    @Test
    fun launchProfileCreatesFirstTabWhenProfileHasNoTabs() = runTest {
        // Paso 4b: abrir un perfil abre DIRECTO el navegador. Un
        // perfil sin filas de pestaña llegaba al navegador sin
        // TabEntity (página en blanco, sin sesión que asegurar):
        // al lanzar se crea su primera pestaña (la principal).
        val profile = repository.createNewTab()!!
        repository.closeProfile(profile.id)
        db.tabDao().deleteTabsForProfile(profile.id)
        assertEquals(0, repository.getTabsForProfile(profile.id).size)

        val launched = repository.launchProfile(profile.id)!!
        assertTrue(launched.profile.isActive)
        assertEquals(1, launched.tabs.size)
        val main = launched.tabs.single()
        assertEquals("${profile.id}_tab", main.id)
        assertTrue(main.isActive)
        assertEquals("https://duckduckgo.com", main.url)
        assertEquals(main.id, repository.getActiveTabForProfile(profile.id)?.id)

        // Idempotente: relanzar no duplica la pestaña principal.
        val relaunched = repository.launchProfile(profile.id)!!
        assertEquals(1, relaunched.tabs.size)
        assertEquals(main.id, relaunched.tabs.single().id)
    }

    @Test
    fun switchProfileClosesPreviousAndOpensNextWithoutMixingTabs() = runTest {
        val profileA = repository.createNewTab()!!
        repository.createChildTab(profileA, "https://example.com/a-hija")!!
        val profileB = repository.createNewTab()!!

        val launched = repository.switchProfile(profileA.id, profileB.id)!!
        assertEquals(profileB.id, launched.profile.id)
        assertTrue(launched.profile.isActive)

        // A quedó CLOSED con su snapshot y sus 2 pestañas guardadas.
        assertEquals(ProfileEntity.STATE_CLOSED, db.profileDao().getProfileById(profileA.id)?.state)
        assertEquals(2, repository.getTabsForProfile(profileA.id).size)
        // B solo tiene su pestaña principal: nada de A se mezcló.
        assertEquals(1, repository.getTabsForProfile(profileB.id).size)
        assertFalse(
            repository.getTabsForProfile(profileB.id).any { it.url.contains("a-hija") }
        )
        // Solo un perfil activo a la vez.
        assertEquals(1, db.profileDao().countActiveProfiles())
    }

    @Test
    fun closeProfileSnapshotSavesAllTabsAsPreviousSessions() = runTest {
        val profile = repository.createNewTab()!!
        repository.updateNavigationState(profile.id, url = "https://example.com/a", title = "A")
        repository.createChildTab(profile, "https://example.com/hija")!!

        repository.closeProfile(profile.id)
        val sessions = repository.observeSessions(profile.contextId)
        // Una instantánea por pestaña (Fase 1: restaurar por URL).
        assertEquals(2, sessions.first().size)
    }
}
