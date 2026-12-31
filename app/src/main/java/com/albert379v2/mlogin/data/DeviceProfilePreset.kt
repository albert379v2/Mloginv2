package com.albert379v2.mlogin.data

import kotlin.random.Random

enum class DevicePreset(
    val displayName: String,
    val shortBadge: String,
    val userAgent: String,
    val platform: String,
    val hardwareConcurrency: Int,
    val deviceMemoryGb: Int,
    val webglVendor: String,
    val webglRenderer: String,
    val screenWidth: Int,
    val screenHeight: Int,
    val pixelRatio: Float
) {
    NATIVE(
        displayName = "Nativo (Snapdragon 870 · Firefox real)",
        shortBadge = "Nativo",
        userAgent = "",
        platform = "",
        hardwareConcurrency = 0,
        deviceMemoryGb = 0,
        webglVendor = "",
        webglRenderer = "",
        screenWidth = 0,
        screenHeight = 0,
        pixelRatio = 0f
    ),
    POCO_F3(
        displayName = "POCO F3 · SD 870 · Firefox 143 (Android 13)",
        shortBadge = "POCO F3",
        userAgent = "Mozilla/5.0 (Android 13; Mobile; rv:143.0) Gecko/143.0 Firefox/143.0",
        platform = "",
        hardwareConcurrency = 8,
        deviceMemoryGb = 0,
        webglVendor = "Qualcomm",
        webglRenderer = "Adreno (TM) 650",
        screenWidth = 393,
        screenHeight = 873,
        pixelRatio = 2.75f
    ),
    POCO_F4(
        displayName = "POCO F4 · SD 870 · Firefox 143 (Android 14)",
        shortBadge = "POCO F4",
        userAgent = "Mozilla/5.0 (Android 14; Mobile; rv:143.0) Gecko/143.0 Firefox/143.0",
        platform = "",
        hardwareConcurrency = 8,
        deviceMemoryGb = 0,
        webglVendor = "Qualcomm",
        webglRenderer = "Adreno (TM) 650",
        screenWidth = 393,
        screenHeight = 873,
        pixelRatio = 3.0f
    ),
    XIAOMI_12X(
        displayName = "Xiaomi 12X · SD 870 · Firefox 143 (Android 13)",
        shortBadge = "Xiaomi 12X",
        userAgent = "Mozilla/5.0 (Android 13; Mobile; rv:143.0) Gecko/143.0 Firefox/143.0",
        platform = "",
        hardwareConcurrency = 8,
        deviceMemoryGb = 0,
        webglVendor = "Qualcomm",
        webglRenderer = "Adreno (TM) 650",
        screenWidth = 360,
        screenHeight = 800,
        pixelRatio = 3.0f
    ),
    ONEPLUS_9R(
        displayName = "OnePlus 9R · SD 870 · Firefox 143 (Android 14)",
        shortBadge = "OnePlus 9R",
        userAgent = "Mozilla/5.0 (Android 14; Mobile; rv:143.0) Gecko/143.0 Firefox/143.0",
        platform = "",
        hardwareConcurrency = 8,
        deviceMemoryGb = 0,
        webglVendor = "Qualcomm",
        webglRenderer = "Adreno (TM) 650",
        screenWidth = 412,
        screenHeight = 915,
        pixelRatio = 2.625f
    ),
    REALME_GT_NEO2(
        displayName = "Realme GT Neo2 · SD 870 · Firefox 143 (Android 13)",
        shortBadge = "GT Neo2",
        userAgent = "Mozilla/5.0 (Android 13; Mobile; rv:143.0) Gecko/143.0 Firefox/143.0",
        platform = "",
        hardwareConcurrency = 8,
        deviceMemoryGb = 0,
        webglVendor = "Qualcomm",
        webglRenderer = "Adreno (TM) 650",
        screenWidth = 384,
        screenHeight = 854,
        pixelRatio = 2.8125f
    ),
    MOTO_EDGE_20_PRO(
        displayName = "Moto Edge 20 Pro · SD 870 · Firefox 143 (Android 12)",
        shortBadge = "Edge 20 Pro",
        userAgent = "Mozilla/5.0 (Android 12; Mobile; rv:143.0) Gecko/143.0 Firefox/143.0",
        platform = "",
        hardwareConcurrency = 8,
        deviceMemoryGb = 0,
        webglVendor = "Qualcomm",
        webglRenderer = "Adreno (TM) 650",
        screenWidth = 412,
        screenHeight = 915,
        pixelRatio = 2.75f
    ),
    CUSTOM(
        displayName = "User-Agent personalizado",
        shortBadge = "Custom UA",
        userAgent = "",
        platform = "",
        hardwareConcurrency = 8,
        deviceMemoryGb = 0,
        webglVendor = "Qualcomm",
        webglRenderer = "Adreno (TM) 650",
        screenWidth = 393,
        screenHeight = 873,
        pixelRatio = 2.75f
    );

    companion object {
        fun fromString(value: String): DevicePreset {
            return when (value.uppercase()) {
                "PIXEL_8_PRO" -> POCO_F3
                "PIXEL_9_PRO", "IPHONE_15_PRO" -> POCO_F4
                "XIAOMI_14" -> XIAOMI_12X
                "ONEPLUS_12" -> ONEPLUS_9R
                "GALAXY_S24_ULTRA" -> REALME_GT_NEO2
                "REDMI_NOTE_13" -> MOTO_EDGE_20_PRO
                else -> entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: NATIVE
            }
        }

        fun randomPhonePreset(): DevicePreset {
            val pool = listOf(
                POCO_F3,
                POCO_F4,
                XIAOMI_12X,
                ONEPLUS_9R,
                REALME_GT_NEO2,
                MOTO_EDGE_20_PRO
            )
            return pool[Random.nextInt(pool.size)]
        }
    }
}

enum class ProfileLocale(val code: String, val acceptLanguageHeader: String, val displayLabel: String) {
    ES_ES("es-ES", "es-ES,es;q=0.9,en;q=0.8", "Español (ES)"),
    ES_MX("es-MX", "es-MX,es;q=0.9,en;q=0.8", "Español (MX)"),
    ES_AR("es-AR", "es-AR,es;q=0.9,en;q=0.8", "Español (AR)"),
    ES_CO("es-CO", "es-CO,es;q=0.9,en;q=0.8", "Español (CO)"),
    EN_US("en-US", "en-US,en;q=0.9", "English (US)"),
    EN_GB("en-GB", "en-GB,en;q=0.9", "English (UK)"),
    EN_CA("en-CA", "en-CA,en;q=0.9,fr-CA;q=0.7", "English (CA)"),
    EN_AU("en-AU", "en-AU,en;q=0.9", "English (AU)"),
    PT_BR("pt-BR", "pt-BR,pt;q=0.9,en;q=0.8", "Português (BR)"),
    PT_PT("pt-PT", "pt-PT,pt;q=0.9,en;q=0.8", "Português (PT)"),
    FR_FR("fr-FR", "fr-FR,fr;q=0.9,en;q=0.8", "Français (FR)"),
    FR_CA("fr-CA", "fr-CA,fr;q=0.9,en;q=0.8", "Français (CA)"),
    DE_DE("de-DE", "de-DE,de;q=0.9,en;q=0.8", "Deutsch (DE)"),
    IT_IT("it-IT", "it-IT,it;q=0.9,en;q=0.8", "Italiano (IT)"),
    NL_NL("nl-NL", "nl-NL,nl;q=0.9,en;q=0.8", "Nederlands (NL)"),
    PL_PL("pl-PL", "pl-PL,pl;q=0.9,en;q=0.8", "Polski (PL)"),
    RO_RO("ro-RO", "ro-RO,ro;q=0.9,en;q=0.8", "Română (RO)"),
    SV_SE("sv-SE", "sv-SE,sv;q=0.9,en;q=0.8", "Svenska (SE)"),
    NO_NO("nb-NO", "nb-NO,nb;q=0.9,no;q=0.8,en;q=0.7", "Norsk (NO)"),
    DA_DK("da-DK", "da-DK,da;q=0.9,en;q=0.8", "Dansk (DK)"),
    FI_FI("fi-FI", "fi-FI,fi;q=0.9,en;q=0.8", "Suomi (FI)"),
    TR_TR("tr-TR", "tr-TR,tr;q=0.9,en;q=0.8", "Türkçe (TR)"),
    RU_RU("ru-RU", "ru-RU,ru;q=0.9,en;q=0.8", "Русский (RU)"),
    UK_UA("uk-UA", "uk-UA,uk;q=0.9,en;q=0.8", "Українська (UA)"),
    AR_SA("ar-SA", "ar-SA,ar;q=0.9,en;q=0.8", "العربية (SA)"),
    HI_IN("hi-IN", "hi-IN,hi;q=0.9,en;q=0.8", "हिन्दी (IN)"),
    JA_JP("ja-JP", "ja-JP,ja;q=0.9,en;q=0.8", "日本語 (JP)"),
    KO_KR("ko-KR", "ko-KR,ko;q=0.9,en;q=0.8", "한국어 (KR)"),
    ZH_CN("zh-CN", "zh-CN,zh;q=0.9,en;q=0.8", "中文 (CN)"),
    ZH_TW("zh-TW", "zh-TW,zh;q=0.9,en;q=0.8", "中文 (TW)");

    companion object {
        fun fromCode(code: String): ProfileLocale =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ES_ES
    }
}

data class NewTabProfileConfig(
    val label: String,
    val initialUrl: String = TabProfileRepository.DEFAULT_HOME_URL,
    val isIncognito: Boolean = false,
    val devicePreset: DevicePreset = DevicePreset.POCO_F3,
    val customUserAgent: String = "",
    val locale: ProfileLocale = ProfileLocale.ES_ES,
    val localeFromIp: Boolean = false,
    val timezoneOverride: String = "",
    val timezoneFromIp: Boolean = false,
    val antiFingerprint: Boolean = true,
    val blockWebRtc: Boolean = true,
    val proxyConfig: ProxyConfig = ProxyConfig(),
    val fingerprintSeed: Int = Random.nextInt(10000, 999999),
    // Editor por secciones: organización + ajustes nuevos. Defaults =
    // perfil sin organizar, DuckDuckGo y guardar historial, como antes.
    val note: String = "",
    val folderName: String = "",
    val tagsInput: String = "",
    val statusLabel: String = "",
    val isPinned: Boolean = false,
    val startUrl: String = "",
    val searchEngine: SearchEngine = SearchEngine.DUCKDUCKGO,
    val saveHistory: Boolean = true,
    val geoMode: GeolocationMode = GeolocationMode.PROMPT,
    val geoSource: GeolocationSource = GeolocationSource.IP_BASED,
    val geoCityName: String = "",
    val geoLatitude: Double? = null,
    val geoLongitude: Double? = null,
    val canvasMode: CanvasMode = CanvasMode.REAL,
    val webglImageMode: SignalMode = SignalMode.REAL,
    val webglMetaMode: WebglMetaMode = WebglMetaMode.MASK,
    val audioMode: SignalMode = SignalMode.NOISE,
    val cpuCoresOverride: Int = 0,
    val customWebglVendor: String = "",
    val customWebglRenderer: String = "",
    val screenWidthOverride: Int = 0,
    val screenHeightOverride: Int = 0,
    val pixelRatioOverride: Float = 0f
)
