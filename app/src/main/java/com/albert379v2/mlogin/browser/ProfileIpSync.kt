package com.albert379v2.mlogin.browser

import com.albert379v2.mlogin.data.GeolocationMode
import com.albert379v2.mlogin.data.GeolocationSource
import com.albert379v2.mlogin.data.ProfileLocale
import com.albert379v2.mlogin.data.ProxyConfig
import com.albert379v2.mlogin.data.ProxyType
import com.albert379v2.mlogin.data.TabProfileEntity
import java.util.Locale
import java.util.TimeZone

/**
 * How the pre-launch IP sync should obtain the profile's exit information.
 * - [PROXY]: strictly through the configured proxy (fail-closed, never direct).
 * - [DIRECT_OR_VPN]: explicitly direct profile — queries the device's active
 *   connection so any system-wide Android VPN exit country is picked up.
 * - [PROXY_INVALID]: profile requests a proxy but host/port is incomplete;
 *   never opens any connection or falls back to direct.
 */
enum class IpSyncRoute {
    PROXY,
    DIRECT_OR_VPN,
    PROXY_INVALID
}

/**
 * Only non-null fields should be written to Room during a pre-launch IP sync.
 * Null preserves the profile's previously stored value.
 */
data class IpSyncResolution(
    val timezoneOverride: String? = null,
    val localeCode: String? = null,
    val geoLatitude: Double? = null,
    val geoLongitude: Double? = null,
    val geoCityName: String? = null,
    // IP y país detectados en la salida (v16: se guardan en el perfil
    // para saber si el autollenado está fresco). Null = no actualizar.
    val detectedIp: String? = null,
    val detectedCountryCode: String? = null,
    val summary: String = ""
) {
    val hasUpdates: Boolean
        get() = timezoneOverride != null ||
            localeCode != null ||
            (geoLatitude != null && geoLongitude != null)
}

object ProfileIpSyncRules {

    /**
     * Returns true when at least one active profile setting depends on the
     * exit IP. Geolocation is ignored when blocked so blocked-geo profiles
     * don't pay an unnecessary pre-launch lookup.
     */
    fun needsIpSync(profile: TabProfileEntity): Boolean {
        val geoNeedsIp = profile.toGeolocationSource() == GeolocationSource.IP_BASED &&
            profile.toGeolocationMode() != GeolocationMode.BLOCK
        return profile.localeFromIp || profile.timezoneFromIp || geoNeedsIp
    }

    /**
     * Same check as [needsIpSync] for an unsaved config.
     */
    fun needsIpSync(
        localeFromIp: Boolean,
        timezoneFromIp: Boolean,
        geoSource: GeolocationSource,
        geoMode: GeolocationMode
    ): Boolean {
        val geoNeedsIp = geoSource == GeolocationSource.IP_BASED &&
            geoMode != GeolocationMode.BLOCK
        return localeFromIp || timezoneFromIp || geoNeedsIp
    }

    fun routeFor(proxy: ProxyConfig): IpSyncRoute = when {
        proxy.type == ProxyType.DIRECT -> IpSyncRoute.DIRECT_OR_VPN
        proxy.isConfigured -> IpSyncRoute.PROXY
        else -> IpSyncRoute.PROXY_INVALID
    }

    /**
     * Maps the Android device's current Locale to the closest offered
     * [ProfileLocale], returning null when unmatched.
     */
    fun systemFallbackLocale(systemLocale: Locale = Locale.getDefault()): ProfileLocale? {
        val lang = systemLocale.language.trim()
        val country = systemLocale.country.trim()
        if (lang.isNotEmpty() && country.isNotEmpty()) {
            val tag = "$lang-$country"
            val exact = ProfileLocale.entries.firstOrNull {
                it.code.equals(tag, ignoreCase = true)
            }
            if (exact != null) return exact
        }
        if (country.isNotEmpty()) {
            val byCountry = ProxyAutodetectRules.localeForCountry(country)
            if (byCountry != null) return byCountry
        }
        if (lang.isNotEmpty()) {
            val byLang = ProfileLocale.entries.firstOrNull {
                it.code.substringBefore('-').equals(lang, ignoreCase = true)
            }
            if (byLang != null) return byLang
        }
        return null
    }

    /**
     * Computes which profile columns to update from a live [DetectedProxyExit].
     * Only touches settings explicitly configured as "Basado en IP".
     */
    fun resolveFromExit(
        profile: TabProfileEntity,
        detected: DetectedProxyExit
    ): IpSyncResolution {
        val newTz = if (profile.timezoneFromIp && detected.timezone.isNotBlank()) {
            detected.timezone.trim()
        } else {
            null
        }
        val newLocale = if (profile.localeFromIp) {
            ProxyAutodetectRules.resolveLocale(detected)?.code
        } else {
            null
        }
        val geoNeedsIp = profile.toGeolocationSource() == GeolocationSource.IP_BASED &&
            profile.toGeolocationMode() != GeolocationMode.BLOCK
        val hasCoords = geoNeedsIp && detected.hasCoordinates
        val cityLabel = if (hasCoords) {
            listOf(detected.city, detected.countryCode)
                .filter { it.isNotBlank() }
                .joinToString(", ")
        } else {
            null
        }
        val summaryParts = mutableListOf<String>()
        val place = listOf(detected.city, detected.countryCode)
            .filter { it.isNotBlank() }
            .joinToString(", ")
        if (place.isNotBlank()) summaryParts.add(place)
        if (newTz != null) summaryParts.add(newTz)
        if (newLocale != null) summaryParts.add(newLocale)

        return IpSyncResolution(
            timezoneOverride = newTz,
            localeCode = newLocale,
            geoLatitude = if (hasCoords) detected.latitude else null,
            geoLongitude = if (hasCoords) detected.longitude else null,
            geoCityName = cityLabel,
            detectedIp = detected.ip.takeIf { it.isNotBlank() },
            detectedCountryCode = detected.countryCode.takeIf { it.isNotBlank() },
            summary = summaryParts.joinToString(" · ")
        )
    }

    /**
     * Offline fallback ONLY for explicit [IpSyncRoute.DIRECT_OR_VPN] profiles
     * when the live exit lookup fails/times out. Never fabricates coordinates
     * and never runs for proxy profiles.
     */
    fun resolveSystemFallback(
        profile: TabProfileEntity,
        systemTzId: String = TimeZone.getDefault().id,
        systemLocale: Locale = Locale.getDefault()
    ): IpSyncResolution {
        val newTz = if (profile.timezoneFromIp && systemTzId.isNotBlank()) {
            systemTzId.trim()
        } else {
            null
        }
        val newLocale = if (profile.localeFromIp) {
            systemFallbackLocale(systemLocale)?.code
        } else {
            null
        }
        val summaryParts = listOfNotNull(
            newTz,
            newLocale
        )
        return IpSyncResolution(
            timezoneOverride = newTz,
            localeCode = newLocale,
            summary = summaryParts.joinToString(" · ")
        )
    }
}
