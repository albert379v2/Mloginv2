package com.albert379v2.mlogin

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.albert379v2.mlogin.data.BrowserDatabase
import com.albert379v2.mlogin.data.GeolocationSource
import com.albert379v2.mlogin.data.NewTabProfileConfig
import com.albert379v2.mlogin.data.ProfileRepository
import com.albert379v2.mlogin.data.ProfileStorageManager
import com.albert379v2.mlogin.data.ProfileWithTabs
import com.albert379v2.mlogin.data.TabRepository
import com.albert379v2.mlogin.ui.ProfileLifecycleController
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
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
 * Ciclo de vida del perfil a nivel controlador (Paso 5, keep-alive
 * como Chrome): salir a la lista de perfiles NO detiene el perfil —
 * sigue activo hasta Stop explícito o 30 minutos en segundo plano,
 * momento en que se detiene solo. Volver antes del límite reanuda
 * sin detener ni re-sincronizar; cambiar de perfil detiene el
 * primero y lanza el segundo. Sin motor Gecko aquí: se prueba el
 * controlador sobre Room en memoria; el cierre de sesiones Gecko lo
 * verifica la app / el CI.
 *
 * "Salir a la lista no detiene" vive en el controlador como
 * invariante (nada detiene el perfil salvo stop/switch/auto-stop) y
 * en la UI como [BrowserViewModel.goToProfileList], que solo cambia
 * flags de vista; el test de aquí cubre el invariante.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProfileLifecycleControllerTest {

    private lateinit var db: BrowserDatabase
    private lateinit var storageManager: ProfileStorageManager
    private lateinit var profiles: ProfileRepository
    private lateinit var tabs: TabRepository
    private lateinit var lifecycle: ProfileLifecycleController

    private val launched = mutableListOf<ProfileWithTabs>()
    private val closed = mutableListOf<ProfileRepository.ProfileSnapshot>()
    private var fakeNowMs: Long = 1_000L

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
        launched.clear()
        closed.clear()
        fakeNowMs = 1_000L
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
                override fun onProfileLaunched(launchedProfile: ProfileWithTabs) {
                    launched.add(launchedProfile)
                }

                override fun onProfileClosed(
                    snapshot: ProfileRepository.ProfileSnapshot
                ) {
                    closed.add(snapshot)
                }

                override fun showStatus(message: String) {}
            },
            nowMs = { fakeNowMs }
        )
    }

    /** Perfil sin IP sync (CUSTOM): lanzar nunca toca la red en tests. */
    private suspend fun createProfile(label: String) =
        profiles.createNewTabWithConfig(
            NewTabProfileConfig(label = label, geoSource = GeolocationSource.CUSTOM)
        )!!

    private suspend fun launchAndAwait(profileId: String) {
        lifecycle.launchProfile(profileId) {}
        lifecycle.activeProfileId.first { it == profileId }
    }

    @Test
    fun launchKeepsProfileActiveUntilExplicitStop() = runTest {
        buildController(this)
        val profile = createProfile("Contenedor 1")
        launchAndAwait(profile.id)

        // Sin llamar a stop/switch/auto-stop, el perfil sigue activo:
        // salir a la lista no lo detiene (Paso 5).
        advanceUntilIdle()
        assertEquals(profile.id, lifecycle.activeProfileId.value)
        assertTrue(profiles.getProfileById(profile.id)!!.isOpen)

        // Stop explícito sí lo detiene, con snapshot en silencio.
        val snapshot = lifecycle.stopProfileSuspend(profile.id)
        assertNotNull(snapshot)
        assertEquals(profile.id, snapshot!!.profileId)
        assertNull(lifecycle.activeProfileId.value)
        assertFalse(profiles.getProfileById(profile.id)!!.isOpen)
        assertEquals(1, closed.size)
    }

    @Test
    fun resumeLaunchedProfileKeepsItActive() = runTest {
        buildController(this)
        val profile = createProfile("Contenedor 1")
        launchAndAwait(profile.id)
        val firstLaunchCount = launched.size

        // Volver a lanzar el perfil ya activo (p. ej. tocarlo en la
        // lista tras salir sin detenerlo): reanuda, no cierra y
        // vuelve a abrir.
        //
        // La confirmación es el propio callback onReady, esperado
        // con un Deferred: launchProfile escribe en Room, que corre
        // en su executor real, y advanceUntilIdle() solo drena el
        // dispatcher del test — no espera a Room. Con el Deferred,
        // la coroutine del test se suspende hasta que el lanzamiento
        // termina de verdad; si el perfil se cerrara o el callback
        // no llegara, el test fallaría por timeout en vez de leer
        // el estado viejo (esa era la carrera que tumbaba este test
        // en CI: advanceUntilIdle() volvía antes de que Room
        // terminara y `resumed` seguía en false).
        val resumedDeferred = CompletableDeferred<ProfileWithTabs>()
        lifecycle.launchProfile(profile.id) { resumedDeferred.complete(it) }
        val resumedProfile = resumedDeferred.await()
        assertEquals(profile.id, resumedProfile.profile.id)
        assertEquals(profile.id, lifecycle.activeProfileId.value)
        assertTrue(profiles.getProfileById(profile.id)!!.isOpen)
        assertTrue(launched.size > firstLaunchCount)
    }

    @Test
    fun autoStopAfterThirtyMinutesInBackground() = runTest {
        buildController(this)
        val profile = createProfile("Contenedor 1")
        launchAndAwait(profile.id)

        lifecycle.noteAppBackgrounded(now = fakeNowMs)
        // Justo en el límite (30 min) ya se detiene solo.
        val snapshot = lifecycle.checkAutoStopSuspend(
            now = fakeNowMs + ProfileLifecycleController.AUTO_STOP_AFTER_MS
        )
        assertNotNull(snapshot)
        assertEquals(profile.id, snapshot!!.profileId)
        assertNull(lifecycle.activeProfileId.value)
        assertFalse(profiles.getProfileById(profile.id)!!.isOpen)
        assertEquals(1, closed.size)
    }

    @Test
    fun resumeWithinThirtyMinutesDoesNotStop() = runTest {
        buildController(this)
        val profile = createProfile("Contenedor 1")
        launchAndAwait(profile.id)

        lifecycle.noteAppBackgrounded(now = fakeNowMs)
        // Un milisegundo antes del límite: sigue activo, sin detener
        // ni re-sincronizar (la reanudación es solo volver a entrar).
        val snapshot = lifecycle.checkAutoStopSuspend(
            now = fakeNowMs + ProfileLifecycleController.AUTO_STOP_AFTER_MS - 1
        )
        assertNull(snapshot)
        assertEquals(profile.id, lifecycle.activeProfileId.value)
        assertTrue(profiles.getProfileById(profile.id)!!.isOpen)
        assertTrue(closed.isEmpty())
    }

    @Test
    fun backgroundWithoutActiveProfileDoesNothing() = runTest {
        buildController(this)
        lifecycle.noteAppBackgrounded(now = fakeNowMs)
        val snapshot = lifecycle.checkAutoStopSuspend(
            now = fakeNowMs + ProfileLifecycleController.AUTO_STOP_AFTER_MS * 10
        )
        assertNull(snapshot)
        assertNull(lifecycle.activeProfileId.value)
    }

    @Test
    fun launchingAnotherProfileStopsTheFirst() = runTest {
        buildController(this)
        val first = createProfile("Contenedor 1")
        val second = createProfile("Contenedor 2")
        launchAndAwait(first.id)

        // Con keep-alive, tocar otro perfil en la lista llama a
        // launchProfile (no a switchProfile): el lanzamiento mismo
        // debe detener el anterior, o quedarían dos ACTIVE.
        launchAndAwait(second.id)
        assertFalse(profiles.getProfileById(first.id)!!.isOpen)
        assertTrue(profiles.getProfileById(second.id)!!.isOpen)
        assertEquals(second.id, lifecycle.activeProfileId.value)
        assertEquals(1, closed.size)
        assertEquals(first.id, closed.single().profileId)
    }

    @Test
    fun switchProfileStopsFirstAndLaunchesNext() = runTest {
        buildController(this)
        val first = createProfile("Contenedor 1")
        val second = createProfile("Contenedor 2")
        launchAndAwait(first.id)

        var switched = false
        lifecycle.switchProfile(first.id, second.id) { switched = true }
        lifecycle.activeProfileId.first { it == second.id }
        assertTrue(switched)
        assertFalse(profiles.getProfileById(first.id)!!.isOpen)
        assertTrue(profiles.getProfileById(second.id)!!.isOpen)
        assertEquals(1, closed.size)
        assertEquals(first.id, closed.single().profileId)
    }

    @Test
    fun checkAutoStopOnResumeCallbackStopsProfile() = runTest {
        buildController(this)
        val profile = createProfile("Contenedor 1")
        launchAndAwait(profile.id)

        lifecycle.noteAppBackgrounded(now = fakeNowMs)
        fakeNowMs += ProfileLifecycleController.AUTO_STOP_AFTER_MS + 1
        val stopped = mutableListOf<ProfileRepository.ProfileSnapshot>()
        lifecycle.checkAutoStopOnResume { stopped.add(it) }
        // El callback es fire-and-forget (scope.launch + Room en su
        // executor real): esperar a que el flujo del perfil activo se
        // ponga en null es determinista, y el onStopped corre en ese
        // mismo launch sin más suspensiones antes, así que al
        // despertar ya está la lista llena.
        lifecycle.activeProfileId.first { it == null }
        advanceUntilIdle()
        assertEquals(1, stopped.size)
        assertEquals(profile.id, stopped.single().profileId)
        assertNull(lifecycle.activeProfileId.value)
        assertFalse(profiles.getProfileById(profile.id)!!.isOpen)
    }
}
