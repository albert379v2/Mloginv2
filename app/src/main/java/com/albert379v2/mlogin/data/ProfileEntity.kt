package com.albert379v2.mlogin.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Perfil estilo GoLogin (Paso 1 del rediseño, REDISENO.md §2.1).
 *
 * Un perfil es UNA identidad completa: proxy, huella, geo, idioma y zona
 * horaria. Dentro de un perfil activo, las pestañas son pestañas normales
 * de navegador ([TabEntity]) que comparten el [contextId], el proxy, la
 * huella y las cookies de este perfil. Solo hay un perfil activo a la vez.
 *
 * Esta entidad es la antigua [TabProfileEntity] renacida como perfil: los
 * campos de pestaña (`currentUrl` / `pageTitle`) se mudaron a [TabEntity],
 * `slotNumber` se eliminó (los perfiles se ordenan por `sortOrder` y las
 * carpetas en disco siguen llamándose `tab_N` para no mover nada) y
 * `isOpen` se sustituyó por [state] (`ACTIVE` / `CLOSED`).
 *
 * [contextId] es único y no cambia nunca: es la clave de aislamiento de
 * historial, marcadores, permisos y storage Gecko. Un `contextId` nuevo se
 * genera solo al crear el perfil.
 *
 * Límites confirmados por Alberto (2026-12-31): máximo [MAX_PROFILES]
 * perfiles en total y máximo [MAX_TABS_PER_PROFILE] pestañas por perfil.
 * Se aplican en el repositorio, no como constraint de Room.
 */
@Entity(
    tableName = "profiles",
    // Índice NO único (Paso 1 y 2, decisión documentada): desde el
    // Paso 2 las hijas ya NO crean fila de perfil, así que ningún
    // perfil NUEVO comparte contextId con otro (cada creación genera
    // uno fresco). PERO el índice se mantiene no único a propósito:
    // las bases migradas de v15 ya contienen filas duplicadas
    // (en el modelo viejo cada pestaña hija ERA una fila de perfil
    // con el contextId del origen), y poner unique=true rompería
    // la migración v15->v16 / la validación de Room en esas bases.
    // La unicidad la garantiza el código, no el constraint.
    indices = [Index(value = ["contextId"], unique = false)]
)
data class ProfileEntity(
    @PrimaryKey val id: String,
    val label: String,
    val contextId: String,
    val profileDirName: String,
    val proxyType: String = ProxyType.DIRECT.name,
    val proxyHost: String = "",
    val proxyPort: Int = 0,
    val proxyUsername: String = "",
    val proxyPassword: String = "",
    val isIncognito: Boolean = false,
    val devicePreset: String = DevicePreset.NATIVE.name,
    val customUserAgent: String = "",
    val localeCode: String = ProfileLocale.ES_ES.code,
    val timezoneOverride: String = "",
    val antiFingerprint: Boolean = true,
    val blockWebRtc: Boolean = true,
    val fingerprintSeed: Int = 424242,
    val sortOrder: Int = 0,
    val lastAccessedAt: Long = System.currentTimeMillis(),
    val cachedHealthJson: String = "",
    val cachedHealthAt: Long = 0L,
    // Organización de la lista de perfiles: carpeta libre opcional,
    // etiquetas separadas por comas, estado corto y fijado.
    // Solo presentación/orden; no afectan contenedor, proxy ni sesión.
    val folderName: String = "",
    val tagsCsv: String = "",
    val statusLabel: String = "",
    val isPinned: Boolean = false,
    // Editor por secciones: nota libre, URL de inicio (vacía = página
    // del buscador), buscador del omnibox y si se registra historial
    // nuevo. Defaults = comportamiento anterior.
    val note: String = "",
    val startUrl: String = "",
    val searchEngine: String = SearchEngine.DUCKDUCKGO.name,
    val saveHistory: Boolean = true,
    // Geolocalización por perfil: modo PROMPT/ALLOW/BLOCK y coordenadas
    // opcionales (desde la IP del proxy o manuales).
    val geoMode: String = GeolocationMode.PROMPT.name,
    val geoLatitude: Double? = null,
    val geoLongitude: Double? = null,
    // Modo "Basado en IP" para idioma + fuente y ciudad de geolocalización.
    val localeFromIp: Boolean = false,
    val geoSource: String = GeolocationSource.IP_BASED.name,
    val geoCityName: String = "",
    // Ajustes de Hardware estilo GoLogin (solo APIs reales de Firefox).
    // Canvas y WebGL imagen arrancan en REAL para no introducir ruido artificial.
    val canvasMode: String = CanvasMode.REAL.name,
    val webglImageMode: String = SignalMode.REAL.name,
    val webglMetaMode: String = WebglMetaMode.MASK.name,
    val audioMode: String = SignalMode.NOISE.name,
    val cpuCoresOverride: Int = 0,
    val customWebglVendor: String = "",
    val customWebglRenderer: String = "",
    val screenWidthOverride: Int = 0,
    val screenHeightOverride: Int = 0,
    val pixelRatioOverride: Float = 0f,
    // Modo "Basada en IP" para zona horaria (se sincroniza antes de abrir).
    val timezoneFromIp: Boolean = false,
    // Campos nuevos del rediseño (v16): lo último detectado por el
    // pre-launch IP sync y cuándo se sincronizó, para saber si el
    // autollenado está fresco o es viejo.
    val detectedIp: String = "",
    val detectedCountryCode: String = "",
    val lastIpSyncAt: Long = 0L,
    // Pestaña que estaba activa al cerrar el perfil (null = abrir
    // `startUrl` al lanzar). La decide el snapshot al cerrar.
    val lastActiveTabId: String? = null,
    // ACTIVE = perfil lanzado (contenedor en uso); CLOSED = perfil
    // guardado en Room, sin sesiones vivas. Sustituye a `isOpen`.
    val state: String = STATE_CLOSED,
    // Versión del formato de snapshot (local por ahora; imprescindible
    // para la futura nube: un snapshot v1 local debe poder exportarse
    // y, más tarde, cifrarse y subirse sin reescribir el modelo).
    val snapshotVersion: Int = 1,
    val snapshotUpdatedAt: Long = 0L
) {
    companion object {
        const val STATE_ACTIVE = "ACTIVE"
        const val STATE_CLOSED = "CLOSED"

        /** Máximo de perfiles en total (decisión de Alberto, 2026-12-31). */
        const val MAX_PROFILES = 10

        /** Máximo de pestañas dentro de un perfil (como MAX_OPEN_TABS antes). */
        const val MAX_TABS_PER_PROFILE = 10

        /**
         * Id determinista de la pestaña principal de un perfil: cada perfil
         * migrado o creado aporta exactamente una pestaña con este id, así
         * la conversión perfil <-> pestaña no necesita inventar ids.
         */
        fun tabIdFor(profileId: String): String = "${profileId}_tab"
    }

    val isActive: Boolean get() = state == STATE_ACTIVE

    fun toProxyConfig(): ProxyConfig = ProxyConfig(
        type = ProxyType.fromString(proxyType),
        host = proxyHost,
        port = proxyPort,
        username = proxyUsername,
        password = proxyPassword
    )

    fun toDevicePreset(): DevicePreset = DevicePreset.fromString(devicePreset)

    fun toProfileLocale(): ProfileLocale = ProfileLocale.fromCode(localeCode)

    fun toSearchEngine(): SearchEngine = SearchEngine.fromString(searchEngine)

    fun toGeolocationMode(): GeolocationMode = GeolocationMode.fromString(geoMode)

    fun toGeolocationSource(): GeolocationSource = GeolocationSource.fromString(geoSource)

    fun toCanvasMode(): CanvasMode = CanvasMode.fromString(canvasMode)

    fun toWebglImageMode(): SignalMode = SignalMode.fromString(webglImageMode)

    fun toWebglMetaMode(): WebglMetaMode = WebglMetaMode.fromString(webglMetaMode)

    fun toAudioMode(): SignalMode = SignalMode.fromString(audioMode)

    val hasSpoofedGeo: Boolean
        get() {
            val lat = geoLatitude
            val lon = geoLongitude
            return lat != null && lon != null &&
                lat.isFinite() && lon.isFinite() &&
                lat in -90.0..90.0 && lon in -180.0..180.0
        }

    fun resolvedUserAgent(): String {
        val preset = toDevicePreset()
        return when (preset) {
            DevicePreset.NATIVE -> ""
            DevicePreset.CUSTOM -> customUserAgent.trim()
            else -> preset.userAgent
        }
    }
}
