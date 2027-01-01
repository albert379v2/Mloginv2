package com.albert379v2.mlogin.data

/**
 * Modelo de dominio transitorio (Paso 1 del rediseño, REDISENO.md §2).
 *
 * YA NO es una entidad Room: las tablas son `profiles` ([ProfileEntity]) y
 * `tabs` ([TabEntity]). Esta clase es la vista "perfil + su pestaña activa"
 * que usan hoy el ViewModel, la UI, el motor Gecko y los tests, para que el
 * Paso 1 no obligue a reescribirlos todos a la vez.
 *
 * - `currentUrl` / `pageTitle` viven en la pestaña activa ([TabEntity]).
 * - `isOpen` es una vista de `ProfileEntity.state` (ACTIVE = abierto).
 * - `slotNumber` se deriva del id (`tab_N` -> N); ya no se guarda en Room.
 *   La carpeta en disco sigue llamándose `tab_N` para no mover nada.
 *
 * Conversiones: [toProfileEntity] / [toTabEntity] para persistir, y
 * [from] para reconstruir desde Room.
 *
 * DECISIÓN Paso 2: el adaptador SE MANTIENE (no se elimina en este
 * paso). El ciclo de vida perfil/pestaña ya es el modelo nuevo
 * (ProfileRepository: launch/close/switch, TabEntity por hija), pero
 * la UI (MLoginRoot, cuadrícula, diálogos) y el ViewModel todavía
 * identifican cada perfil por su vista "perfil + pestaña activa" en
 * 23 archivos / ~156 referencias: quitarlo ahora obligaría a
 * reescribir toda la UI en este mismo paso (eso es el Paso 4).
 * Se elimina en el Paso 3/4, cuando ViewModel/UI usen
 * [ProfileEntity] + [TabEntity] directamente (ver PASO2-NOTAS.md).
 */
data class TabProfileEntity(
    val id: String,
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
    val timezoneFromIp: Boolean = false,
    // v16 (rediseño): lo último detectado por el pre-launch IP sync.
    val detectedIp: String = "",
    val detectedCountryCode: String = "",
    val lastIpSyncAt: Long = 0L,
    val lastActiveTabId: String? = null,
    val snapshotVersion: Int = 1,
    val snapshotUpdatedAt: Long = 0L
) {
    fun toProxyConfig(): ProxyConfig = ProxyConfig(
        type = ProxyType.fromString(proxyType),
        host = proxyHost,
        port = proxyPort,
        username = proxyUsername,
        password = proxyPassword
    )

    /**
     * Id de la pestaña activa de este perfil (Paso 4): `lastActiveTabId`
     * si Room lo tiene, o la pestaña principal determinista
     * ([ProfileEntity.tabIdFor]). Los llamadores de la UI que necesitan
     * el id de PESTAÑA (sesiones Gecko, `loadUrl`, `setVisibleTab`)
     * usan esto, no [id] (que es el id del PERFIL).
     */
    val activeTabId: String
        get() = lastActiveTabId ?: ProfileEntity.tabIdFor(id)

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

    // --- Conversión al modelo nuevo (Room) ------------------------------

    /** La fila `profiles` de este perfil. `currentUrl`/`pageTitle`/slot no se guardan aquí. */
    fun toProfileEntity(): ProfileEntity = ProfileEntity(
        id = id,
        label = label,
        contextId = contextId,
        profileDirName = profileDirName,
        proxyType = proxyType,
        proxyHost = proxyHost,
        proxyPort = proxyPort,
        proxyUsername = proxyUsername,
        proxyPassword = proxyPassword,
        isIncognito = isIncognito,
        devicePreset = devicePreset,
        customUserAgent = customUserAgent,
        localeCode = localeCode,
        timezoneOverride = timezoneOverride,
        antiFingerprint = antiFingerprint,
        blockWebRtc = blockWebRtc,
        fingerprintSeed = fingerprintSeed,
        sortOrder = sortOrder,
        lastAccessedAt = lastAccessedAt,
        cachedHealthJson = cachedHealthJson,
        cachedHealthAt = cachedHealthAt,
        folderName = folderName,
        tagsCsv = tagsCsv,
        statusLabel = statusLabel,
        isPinned = isPinned,
        note = note,
        startUrl = startUrl,
        searchEngine = searchEngine,
        saveHistory = saveHistory,
        geoMode = geoMode,
        geoLatitude = geoLatitude,
        geoLongitude = geoLongitude,
        localeFromIp = localeFromIp,
        geoSource = geoSource,
        geoCityName = geoCityName,
        canvasMode = canvasMode,
        webglImageMode = webglImageMode,
        webglMetaMode = webglMetaMode,
        audioMode = audioMode,
        cpuCoresOverride = cpuCoresOverride,
        customWebglVendor = customWebglVendor,
        customWebglRenderer = customWebglRenderer,
        screenWidthOverride = screenWidthOverride,
        screenHeightOverride = screenHeightOverride,
        pixelRatioOverride = pixelRatioOverride,
        timezoneFromIp = timezoneFromIp,
        detectedIp = detectedIp,
        detectedCountryCode = detectedCountryCode,
        lastIpSyncAt = lastIpSyncAt,
        lastActiveTabId = lastActiveTabId ?: ProfileEntity.tabIdFor(id),
        state = if (isOpen) ProfileEntity.STATE_ACTIVE else ProfileEntity.STATE_CLOSED,
        snapshotVersion = snapshotVersion,
        snapshotUpdatedAt = snapshotUpdatedAt
    )

    /** La pestaña activa de este perfil (id determinista, ver ProfileEntity.tabIdFor). */
    fun toTabEntity(): TabEntity = TabEntity(
        id = lastActiveTabId ?: ProfileEntity.tabIdFor(id),
        profileId = id,
        url = currentUrl,
        title = pageTitle,
        sortOrder = 0,
        isActive = true,
        desktopMode = false,
        createdAt = lastAccessedAt,
        lastAccessedAt = lastAccessedAt,
        sessionStatePath = ""
    )

    companion object {
        /** Nº de hueco derivado del id (`tab_N` -> N, otro formato -> 0). */
        fun slotNumberForId(id: String): Int =
            id.removePrefix("tab_").toIntOrNull() ?: 0

        /** Reconstruye la vista dominio desde un perfil y su pestaña activa (o null). */
        fun from(profile: ProfileEntity, tab: TabEntity?): TabProfileEntity =
            TabProfileEntity(
                id = profile.id,
                slotNumber = slotNumberForId(profile.id),
                label = profile.label,
                currentUrl = tab?.url ?: profile.startUrl.ifEmpty { "" },
                pageTitle = tab?.title ?: "",
                contextId = profile.contextId,
                profileDirName = profile.profileDirName,
                proxyType = profile.proxyType,
                proxyHost = profile.proxyHost,
                proxyPort = profile.proxyPort,
                proxyUsername = profile.proxyUsername,
                proxyPassword = profile.proxyPassword,
                isIncognito = profile.isIncognito,
                devicePreset = profile.devicePreset,
                customUserAgent = profile.customUserAgent,
                localeCode = profile.localeCode,
                timezoneOverride = profile.timezoneOverride,
                antiFingerprint = profile.antiFingerprint,
                blockWebRtc = profile.blockWebRtc,
                fingerprintSeed = profile.fingerprintSeed,
                isOpen = profile.isActive,
                sortOrder = profile.sortOrder,
                lastAccessedAt = profile.lastAccessedAt,
                cachedHealthJson = profile.cachedHealthJson,
                cachedHealthAt = profile.cachedHealthAt,
                folderName = profile.folderName,
                tagsCsv = profile.tagsCsv,
                statusLabel = profile.statusLabel,
                isPinned = profile.isPinned,
                note = profile.note,
                startUrl = profile.startUrl,
                searchEngine = profile.searchEngine,
                saveHistory = profile.saveHistory,
                geoMode = profile.geoMode,
                geoLatitude = profile.geoLatitude,
                geoLongitude = profile.geoLongitude,
                localeFromIp = profile.localeFromIp,
                geoSource = profile.geoSource,
                geoCityName = profile.geoCityName,
                canvasMode = profile.canvasMode,
                webglImageMode = profile.webglImageMode,
                webglMetaMode = profile.webglMetaMode,
                audioMode = profile.audioMode,
                cpuCoresOverride = profile.cpuCoresOverride,
                customWebglVendor = profile.customWebglVendor,
                customWebglRenderer = profile.customWebglRenderer,
                screenWidthOverride = profile.screenWidthOverride,
                screenHeightOverride = profile.screenHeightOverride,
                pixelRatioOverride = profile.pixelRatioOverride,
                timezoneFromIp = profile.timezoneFromIp,
                detectedIp = profile.detectedIp,
                detectedCountryCode = profile.detectedCountryCode,
                lastIpSyncAt = profile.lastIpSyncAt,
                lastActiveTabId = profile.lastActiveTabId,
                snapshotVersion = profile.snapshotVersion,
                snapshotUpdatedAt = profile.snapshotUpdatedAt
            )

        /** Reconstruye desde un [ProfileWithTabs] (perfil + pestaña activa). */
        fun from(withTabs: ProfileWithTabs): TabProfileEntity =
            from(withTabs.profile, withTabs.activeTab())
    }
}
