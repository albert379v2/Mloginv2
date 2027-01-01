package com.albert379v2.mlogin.ui

import com.albert379v2.mlogin.browser.IpQualityClient
import com.albert379v2.mlogin.browser.IpSyncRoute
import com.albert379v2.mlogin.browser.ProfileIpSyncRules
import com.albert379v2.mlogin.data.ProfileRepository
import com.albert379v2.mlogin.data.ProfileWithTabs
import com.albert379v2.mlogin.data.ProxyConfig
import com.albert379v2.mlogin.data.TabProfileEntity
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Nivel PERFIL del ViewModel (Paso 3 del rediseño).
 *
 * Ciclo de vida de un perfil (estilo GoLogin): un perfil abre el
 * motor y dentro funciona como un navegador normal con muchas
 * pestañas; al cerrar o cambiar se guarda su snapshot en silencio y
 * se libera el motor para el siguiente perfil. Solo un perfil activo
 * a la vez.
 *
 * Vive en su propio archivo con su propio [Mutex] ([profileMutex]):
 * las pulsaciones rápidas no dejan dos perfiles ACTIVE ni un
 * snapshot a medias. Las funciones públicas toman el Mutex y
 * delegan en las versiones `*Locked` (que asumen que ya se tiene);
 * nunca se anida el Mutex.
 *
 * No toca la UI directamente: avisa a través de [Host]. El
 * [BrowserViewModel] implementa el host (activa la pestaña en la
 * cuadrícula, limpia el estado vivo del perfil cerrado, muestra
 * mensajes) y delega en este controlador sus métodos
 * `launchProfile` / `stopProfile` / `switchProfile` /
 * `restoreProfileTabs` / `skipPreparingProfile`.
 */
class ProfileLifecycleController(
    private val scope: CoroutineScope,
    private val profiles: ProfileRepository,
    private val host: Host
) {
    /** Lo que el controlador necesita del ViewModel que lo aloja. */
    interface Host {
        /**
         * Un perfil quedó ACTIVE: activar su pestaña en la UI (Paso 4:
         * recibe el [ProfileWithTabs] lanzado, no solo el id del
         * perfil, porque la pestaña activa inicial es su pestaña
         * principal o su `lastActiveTabId`, no el perfil).
         */
        fun onProfileLaunched(launched: ProfileWithTabs)

        /** Un perfil se cerró con snapshot: limpiar su estado vivo de la UI. */
        fun onProfileClosed(snapshot: ProfileRepository.ProfileSnapshot)

        /** Mensaje de estado (snackbar) para el usuario. */
        fun showStatus(message: String)
    }

    private val profileMutex = Mutex()
    private val activeProfileIdFlow = MutableStateFlow<String?>(null)
    val activeProfileId: StateFlow<String?> = activeProfileIdFlow.asStateFlow()

    private val preparingProfileFlow = MutableStateFlow<PreparingProfileState?>(null)
    val preparingProfile: StateFlow<PreparingProfileState?> = preparingProfileFlow.asStateFlow()
    private var preparingJob: Job? = null
    private var pendingSkipPrepare: (() -> Unit)? = null

    /** Lanza un perfil (lo marca ACTIVE, restaura sus pestañas por URL). */
    fun launchProfile(profileId: String, onReady: (ProfileWithTabs) -> Unit) {
        scope.launch {
            val domain = profiles.getProfileById(profileId) ?: return@launch
            val doLaunch: () -> Unit = {
                scope.launch {
                    val launched = profileMutex.withLock { launchProfileLocked(profileId) }
                    if (launched != null) onReady(launched)
                }
            }
            if (activeProfileIdFlow.value != domain.id && ProfileIpSyncRules.needsIpSync(domain)) {
                runWithPreLaunchSync(domain) { doLaunch() }
            } else {
                doLaunch()
            }
        }
    }

    /** Cierra un perfil guardando su snapshot en silencio (botón stop). */
    fun stopProfile(profileId: String, onStopped: (ProfileRepository.ProfileSnapshot) -> Unit) {
        scope.launch {
            val snapshot = profileMutex.withLock { closeProfileLocked(profileId) }
            if (snapshot != null) onStopped(snapshot)
        }
    }

    /** Cambia de perfil: cierra el anterior (snapshot silencioso) y lanza el siguiente. */
    fun switchProfile(
        fromProfileId: String?,
        toProfileId: String,
        onReady: (ProfileWithTabs) -> Unit
    ) {
        scope.launch {
            val domain = profiles.getProfileById(toProfileId) ?: return@launch
            val doSwitch: () -> Unit = {
                scope.launch {
                    val launched = profileMutex.withLock {
                        if (fromProfileId != null && fromProfileId != toProfileId) {
                            closeProfileLocked(fromProfileId)
                        }
                        launchProfileLocked(toProfileId)
                    }
                    if (launched != null) onReady(launched)
                }
            }
            if (activeProfileIdFlow.value != domain.id && ProfileIpSyncRules.needsIpSync(domain)) {
                runWithPreLaunchSync(domain) { doSwitch() }
            } else {
                doSwitch()
            }
        }
    }

    /** Pestañas guardadas de un perfil (Fase 1: restaurar por URL). */
    fun restoreProfileTabs(profileId: String, onTabs: (List<com.albert379v2.mlogin.data.TabEntity>) -> Unit) {
        scope.launch {
            onTabs(profiles.restoreProfileTabs(profileId))
        }
    }

    /** Asume profileMutex: marca ACTIVE y avisa al host para activar la UI. */
    private suspend fun launchProfileLocked(profileId: String): ProfileWithTabs? {
        val launched = profiles.launchProfile(profileId) ?: return null
        activeProfileIdFlow.value = profileId
        host.onProfileLaunched(launched)
        return launched
    }

    /** Asume profileMutex: snapshot silencioso + avisa al host para limpiar la UI. */
    private suspend fun closeProfileLocked(profileId: String): ProfileRepository.ProfileSnapshot? {
        val snapshot = profiles.closeProfile(profileId) ?: return null
        if (activeProfileIdFlow.value == profileId) activeProfileIdFlow.value = null
        host.onProfileClosed(snapshot)
        return snapshot
    }

    fun skipPreparingProfile() {
        val skip = pendingSkipPrepare ?: return
        pendingSkipPrepare = null
        preparingJob?.cancel()
        preparingJob = null
        preparingProfileFlow.value = null
        skip()
    }

    /**
     * Paso previo "Preparando perfil…" antes de abrir/recargar: si el
     * perfil tiene algún ajuste "Basado en IP", resuelve los datos de
     * la IP de salida antes de activar la sesión Gecko. También lo
     * usan crear-perfil y guardar-configuración, que no pasan por
     * launchProfile.
     */
    fun runWithPreLaunchSync(
        profile: TabProfileEntity,
        onComplete: (TabProfileEntity) -> Unit
    ) {
        preparingJob?.cancel()
        val finished = AtomicBoolean(false)
        val finishOnce: (TabProfileEntity) -> Unit = { result ->
            if (finished.compareAndSet(false, true)) {
                pendingSkipPrepare = null
                preparingProfileFlow.value = null
                onComplete(result)
            }
        }
        if (!ProfileIpSyncRules.needsIpSync(profile)) {
            finishOnce(profile)
            return
        }
        val proxy = profile.toProxyConfig()
        val route = ProfileIpSyncRules.routeFor(proxy)
        if (route == IpSyncRoute.PROXY_INVALID) {
            host.showStatus(
                "Proxy incompleto en \"${profile.label}\": no se consultó la IP."
            )
            finishOnce(profile)
            return
        }
        val detail = if (route == IpSyncRoute.PROXY) {
            "Sincronizando idioma, zona y ubicación con el proxy…"
        } else {
            "Sincronizando idioma, zona y ubicación con tu IP actual (VPN)…"
        }
        pendingSkipPrepare = { finishOnce(profile) }
        preparingProfileFlow.value = PreparingProfileState(
            profileId = profile.id,
            label = profile.label,
            detail = detail
        )
        preparingJob = scope.launch {
            val resolved = resolveAndPersistIpSync(profile, proxy, route)
            if (finished.get()) return@launch
            finishOnce(resolved)
        }
    }

    private suspend fun resolveAndPersistIpSync(
        profile: TabProfileEntity,
        proxy: ProxyConfig,
        route: IpSyncRoute
    ): TabProfileEntity {
        val exitResult = when (route) {
            IpSyncRoute.PROXY -> IpQualityClient.fetchExit(proxy)
            IpSyncRoute.DIRECT_OR_VPN -> IpQualityClient.fetchExitDirect()
            IpSyncRoute.PROXY_INVALID -> return profile
        }
        val resolution = exitResult.fold(
            onSuccess = { detected ->
                ProfileIpSyncRules.resolveFromExit(profile, detected)
            },
            onFailure = {
                if (route == IpSyncRoute.DIRECT_OR_VPN) {
                    val fallback = ProfileIpSyncRules.resolveSystemFallback(profile)
                    host.showStatus(
                        "Sin respuesta al consultar la IP actual; usando valores del sistema."
                    )
                    fallback
                } else {
                    host.showStatus(
                        "No se pudo consultar la IP del proxy; usando los últimos datos guardados."
                    )
                    return profile
                }
            }
        )
        if (!resolution.hasUpdates) return profile
        val updated = profiles.updateIpSyncedFields(
            tabId = profile.id,
            timezoneOverride = resolution.timezoneOverride,
            localeCode = resolution.localeCode,
            geoLatitude = resolution.geoLatitude,
            geoLongitude = resolution.geoLongitude,
            geoCityName = resolution.geoCityName,
            detectedIp = resolution.detectedIp,
            detectedCountryCode = resolution.detectedCountryCode
        ) ?: profile
        if (resolution.summary.isNotBlank()) {
            host.showStatus("Perfil sincronizado: ${resolution.summary}")
        }
        return updated
    }
}
