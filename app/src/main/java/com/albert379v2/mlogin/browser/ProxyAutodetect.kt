package com.albert379v2.mlogin.browser

import com.albert379v2.mlogin.data.ProfileLocale
import com.albert379v2.mlogin.data.ProxyConfig

/**
 * Data detected from the exit of the proxy the user already chose in the
 * profile form. Only what the form needs: no exact coordinates are kept.
 */
data class DetectedProxyExit(
    val ip: String,
    val country: String,
    val countryCode: String,
    val city: String,
    val timezone: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val region: String = "",
    val regionCode: String = "",
    val languages: String = ""
) {
    val hasCoordinates: Boolean
        get() = latitude != null && longitude != null &&
            latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0

    fun summaryLabel(): String {
        val place = listOf(city, country).filter { it.isNotBlank() }.joinToString(", ")
        val parts = mutableListOf<String>()
        if (place.isNotBlank()) parts.add(place)
        if (timezone.isNotBlank()) parts.add(timezone)
        if (ip.isNotBlank()) parts.add("IP $ip")
        return parts.joinToString(" · ")
    }
}

/** Result of applying a detection to the form fields, before saving. */
data class AutodetectFormUpdate(
    val timezoneOverride: String,
    val locale: ProfileLocale,
    val localeSuggested: Boolean,
    val message: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val cityName: String = ""
)

object ProxyAutodetectRules {

    /**
     * Autodetect only makes sense through a complete proxy. A direct profile
     * must never be "detected" from the device's real IP, and an incomplete
     * proxy must not open any connection at all.
     */
    fun canAutodetect(config: ProxyConfig): Boolean = config.isConfigured

    /**
     * Matches comma-separated BCP-47 language tags reported by an IP API
     * (e.g. ipapi.co's "en-CA,fr-CA,iu") against the exact locales offered by
     * the profile form. Returns null when no offered tag matches exactly.
     */
    fun localeFromLanguages(rawLanguages: String): ProfileLocale? {
        if (rawLanguages.isBlank()) return null
        val tags = rawLanguages.split(',')
            .map { it.substringBefore(';').trim() }
            .filter { it.isNotEmpty() }
        for (tag in tags) {
            val exact = ProfileLocale.entries.firstOrNull {
                it.code.equals(tag, ignoreCase = true)
            }
            if (exact != null) return exact
        }
        return null
    }

    /**
     * Resolves the best profile locale for a detected proxy exit: prefers an
     * exact match from the API's reported languages list when available, then
     * falls back to country-code mapping.
     */
    fun resolveLocale(detected: DetectedProxyExit): ProfileLocale? =
        localeFromLanguages(detected.languages) ?: localeForCountry(detected.countryCode)

    /**
     * Suggested profile locale for an exit country, limited to the locales
     * the profile form offers. Ambiguous countries without a dominant offered
     * locale (e.g. CH) or unmapped countries return null so the form keeps
     * whatever the user had selected. Canada maps to EN_CA (whose
     * Accept-Language header also includes fr-CA as a secondary preference).
     */
    fun localeForCountry(countryCode: String): ProfileLocale? =
        when (countryCode.trim().uppercase()) {
            "US", "NZ", "IE" -> ProfileLocale.EN_US
            "CA" -> ProfileLocale.EN_CA
            "GB" -> ProfileLocale.EN_GB
            "AU" -> ProfileLocale.EN_AU
            "MX" -> ProfileLocale.ES_MX
            "ES" -> ProfileLocale.ES_ES
            "AR" -> ProfileLocale.ES_AR
            "CO" -> ProfileLocale.ES_CO
            // Spanish-speaking Latin America: closest offered locale.
            "BO", "CL", "CR", "CU", "DO", "EC", "GT", "HN",
            "NI", "PA", "PE", "PR", "PY", "SV", "UY", "VE" -> ProfileLocale.ES_MX
            "BR" -> ProfileLocale.PT_BR
            "PT" -> ProfileLocale.PT_PT
            "FR", "MC" -> ProfileLocale.FR_FR
            "DE", "AT" -> ProfileLocale.DE_DE
            "IT" -> ProfileLocale.IT_IT
            "NL" -> ProfileLocale.NL_NL
            "PL" -> ProfileLocale.PL_PL
            "RO" -> ProfileLocale.RO_RO
            "SE" -> ProfileLocale.SV_SE
            "NO" -> ProfileLocale.NO_NO
            "DK" -> ProfileLocale.DA_DK
            "FI" -> ProfileLocale.FI_FI
            "TR" -> ProfileLocale.TR_TR
            "RU" -> ProfileLocale.RU_RU
            "UA" -> ProfileLocale.UK_UA
            "SA", "AE", "EG", "QA", "KW", "OM", "BH", "JO" -> ProfileLocale.AR_SA
            "IN" -> ProfileLocale.HI_IN
            "JP" -> ProfileLocale.JA_JP
            "KR" -> ProfileLocale.KO_KR
            "CN" -> ProfileLocale.ZH_CN
            "TW", "HK" -> ProfileLocale.ZH_TW
            else -> null
        }

    /**
     * Applies a detection to the current form values. The timezone field is
     * filled only when the exit reported one; the locale changes only when
     * the exit languages or country map clearly; coordinates are carried only
     * when valid. Nothing is saved: the user reviews and saves with the normal flow.
     */
    fun applyToForm(
        currentTimezoneOverride: String,
        currentLocale: ProfileLocale,
        detected: DetectedProxyExit
    ): AutodetectFormUpdate {
        val suggestedLocale = resolveLocale(detected)
        val newTimezone = detected.timezone.ifBlank { currentTimezoneOverride }
        val cityLabel = listOf(detected.city, detected.countryCode)
            .filter { it.isNotBlank() }
            .joinToString(", ")
        val message = buildString {
            append("Detectado desde el proxy: ")
            append(detected.summaryLabel().ifBlank { "salida sin datos de ubicación" })
            append(".")
            if (detected.timezone.isBlank()) {
                append(" La salida no reportó zona horaria; ese campo quedó como estaba.")
            }
            if (detected.hasCoordinates) {
                append(" Coordenadas listas para geolocalización.")
            }
            if (suggestedLocale != null) {
                append(" Idioma sugerido: ${suggestedLocale.code}.")
            } else {
                append(" Sin idioma claro para ese país; el idioma quedó como estaba.")
            }
            append(" Revisa y guarda cuando quieras.")
        }
        return AutodetectFormUpdate(
            timezoneOverride = newTimezone,
            locale = suggestedLocale ?: currentLocale,
            localeSuggested = suggestedLocale != null,
            message = message,
            latitude = if (detected.hasCoordinates) detected.latitude else null,
            longitude = if (detected.hasCoordinates) detected.longitude else null,
            cityName = if (detected.hasCoordinates) cityLabel else ""
        )
    }
}
