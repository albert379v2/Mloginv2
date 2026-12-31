package com.albert379v2.mlogin.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class GeolocationMode(val displayName: String) {
    PROMPT("Preguntar"),
    ALLOW("Permitir"),
    BLOCK("Bloquear");

    companion object {
        fun fromString(value: String): GeolocationMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: PROMPT
    }
}

enum class GeolocationSource(val displayName: String) {
    IP_BASED("Basada en IP"),
    CUSTOM("Manual"),
    LOCATION("Ubicación");

    companion object {
        fun fromString(value: String): GeolocationSource =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: IP_BASED
    }
}

@Entity(tableName = "tab_profiles")
data class TabProfileEntity(
    @PrimaryKey val id: String,
    val slotNumber: Int,
    val label: String,
    val currentUrl: String,
    val pageTitle: String,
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
    val isOpen: Boolean = true,
    val sortOrder: Int = 0,
    val lastAccessedAt: Long = System.currentTimeMillis(),
    val cachedHealthJson: String = "",
    val cachedHealthAt: Long = 0L,
    // Organización de la lista de perfiles (rediseño PR 1): carpeta libre
    // opcional, etiquetas separadas por comas, estado corto y fijado.
    // Solo presentación/orden; no afectan contenedor, proxy ni sesión.
    val folderName: String = "",
    val tagsCsv: String = "",
    val statusLabel: String = "",
    val isPinned: Boolean = false,
    // Editor por secciones (rediseño PR 2): nota libre, URL de inicio
    // (vacía = página del buscador), buscador del omnibox y si se
    // registra historial nuevo. Defaults = comportamiento anterior.
    val note: String = "",
    val startUrl: String = "",
    val searchEngine: String = SearchEngine.DUCKDUCKGO.name,
    val saveHistory: Boolean = true,
    // Geolocalización por perfil (v12): modo PROMPT/ALLOW/BLOCK y
    // coordenadas opcionales (desde la IP del proxy o manuales).
    val geoMode: String = GeolocationMode.PROMPT.name,
    val geoLatitude: Double? = null,
    val geoLongitude: Double? = null,
    // v13: modo "Basado en IP" para idioma + fuente y ciudad de geolocalización.
    val localeFromIp: Boolean = false,
    val geoSource: String = GeolocationSource.IP_BASED.name,
    val geoCityName: String = "",
    // v14: ajustes de Hardware estilo GoLogin (solo APIs reales de Firefox).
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
    // v15: modo "Basada en IP" para zona horaria (se sincroniza antes de abrir).
    val timezoneFromIp: Boolean = false
) {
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
