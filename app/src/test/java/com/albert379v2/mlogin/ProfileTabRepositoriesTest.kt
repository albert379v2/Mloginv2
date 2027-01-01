package com.albert379v2.mlogin

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.albert379v2.mlogin.data.BrowserDatabase
import com.albert379v2.mlogin.data.ProfileEntity
import com.albert379v2.mlogin.data.ProfileRepository
import com.albert379v2.mlogin.data.ProfileStorageManager
import com.albert379v2.mlogin.data.TabProfileRepository
import com.albert379v2.mlogin.data.TabRepository
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Paso 3: el repositorio está dividido en nivel perfil
 * ([ProfileRepository]) y nivel pestaña ([TabRepository]).
 * Estos tests construyen los dos repositorios directamente (sin la
 * fachada [TabProfileRepository]) y comprueban que cada uno cumple
 * su contrato por separado: topes, cambio de perfil sin mezclar
 * pestañas, cerrar una pestaña sin tocar las demás, y snapshot
 * silencioso al cerrar. La fachada se prueba indirectamente en los
 * demás tests, que siguen construyéndola igual que antes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProfileTabRepositoriesTest {

    private lateinit var db: BrowserDatabase
    private lateinit var storageManager: ProfileStorageManager
    private lateinit var profiles: ProfileRepository
    private lateinit var tabs: TabRepository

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

    @Test
    fun profileCapIsTen() = runTest {
        repeat(10) { assertNotNull(profiles.createNewTab()) }
        assertEquals(10, db.profileDao().countAllProfiles())
        assertNull(profiles.createNewTab())
        assertEquals(10, db.profileDao().countAllProfiles())
    }

    @Test
    fun childTabLimitIsTenPerProfileViaTabRepository() = runTest {
        val profile = profiles.createNewTab()!!
        val domain = profiles.getProfileById(profile.id)!!
        repeat(9) { i ->
            assertNotNull(tabs.createChildTab(domain, "https://example.com/$i"))
        }
        assertEquals(10, tabs.getTabsForProfile(profile.id).size)
        assertNull(tabs.createChildTab(domain, "https://example.com/once"))
        // La 11ª no crea fila de perfil ni de pestaña.
        assertEquals(10, tabs.getTabsForProfile(profile.id).size)
        assertEquals(1, db.profileDao().countAllProfiles())
    }

    @Test
    fun switchProfileDoesNotMixTabs() = runTest {
        val a = profiles.createNewTab()!!
        val b = profiles.createNewTab()!!
        val domainA = profiles.getProfileById(a.id)!!
        val domainB = profiles.getProfileById(b.id)!!
        tabs.createChildTab(domainA, "https://example.com/a-hija")
        tabs.createChildTab(domainB, "https://example.com/b-hija")

        val launched = profiles.switchProfile(a.id, b.id)!!
        assertEquals(b.id, launched.profile.id)
        assertEquals(1, db.profileDao().countActiveProfiles())
        assertEquals(2, tabs.getTabsForProfile(a.id).size)
        assertEquals(2, tabs.getTabsForProfile(b.id).size)
        assertEquals(
            "https://example.com/b-hija",
            tabs.getActiveTabForProfile(b.id)?.url
        )
        // El perfil A quedó cerrado con sus pestañas guardadas.
        assertEquals(ProfileEntity.STATE_CLOSED, db.profileDao().getProfileById(a.id)?.state)
    }

    @Test
    fun closeTabInProfileDeletesOnlyThatTab() = runTest {
        val profile = profiles.createNewTab()!!
        val domain = profiles.getProfileById(profile.id)!!
        val child = tabs.createChildTab(domain, "https://example.com/hija")!!

        val closed = tabs.closeTabInProfile(child.id)!!
        assertEquals(child.id, closed.id)
        assertEquals(1, tabs.getTabsForProfile(profile.id).size)
        assertEquals("${profile.id}_tab", tabs.getActiveTabForProfile(profile.id)?.id)
        assertNotNull(db.profileDao().getProfileById(profile.id))
    }

    @Test
    fun closeProfileSnapshotIsSilentAndKeepsTabs() = runTest {
        val profile = profiles.createNewTab()!!
        val domain = profiles.getProfileById(profile.id)!!
        tabs.createChildTab(domain, "https://example.com/hija")
        tabs.updateNavigationState(profile.id, url = "https://example.com/a", title = "A")

        val snapshot = profiles.closeProfile(profile.id)!!
        assertEquals(profile.id, snapshot.profileId)
        assertEquals(2, snapshot.tabCount)
        assertEquals(1, snapshot.snapshotVersion)
        assertTrue(snapshot.snapshotUpdatedAt > 0L)
        assertEquals(ProfileEntity.STATE_CLOSED, db.profileDao().getProfileById(profile.id)?.state)
        assertEquals(2, tabs.getTabsForProfile(profile.id).size)
        // Cerrar un perfil ya cerrado no duplica nada: mismo snapshot.
        val again = profiles.closeProfile(profile.id)!!
        assertEquals(2, again.tabCount)
    }

    @Test
    fun navigationBelongsToActiveTabOnly() = runTest {
        val profile = profiles.createNewTab()!!
        val domain = profiles.getProfileById(profile.id)!!
        val child = tabs.createChildTab(domain, "https://example.com/hija")!!

        tabs.updateNavigationState(profile.id, url = "https://example.com/activa", title = "Activa")
        val after = tabs.getTabsForProfile(profile.id)
        val main = after.first { it.id == "${profile.id}_tab" }
        assertEquals("https://duckduckgo.com", main.url)
        assertEquals(
            "https://example.com/activa",
            after.first { it.id == child.id }.url
        )
    }
}
