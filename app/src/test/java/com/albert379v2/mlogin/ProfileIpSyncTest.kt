package com.albert379v2.mlogin

import com.albert379v2.mlogin.browser.DetectedProxyExit
import com.albert379v2.mlogin.browser.IpSyncRoute
import com.albert379v2.mlogin.browser.ProfileIpSyncRules
import com.albert379v2.mlogin.data.GeolocationMode
import com.albert379v2.mlogin.data.GeolocationSource
import com.albert379v2.mlogin.data.ProfileLocale
import com.albert379v2.mlogin.data.ProxyConfig
import com.albert379v2.mlogin.data.ProxyType
import com.albert379v2.mlogin.data.TabProfileEntity
import com.albert379v2.mlogin.ui.components.TimezoneCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class ProfileIpSyncTest {

    private fun baseProfile(
        proxyType: ProxyType = ProxyType.DIRECT,
        proxyHost: String = "",
        proxyPort: Int = 0,
        localeFromIp: Boolean = false,
        timezoneFromIp: Boolean = false,
        geoMode: GeolocationMode = GeolocationMode.PROMPT,
        geoSource: GeolocationSource = GeolocationSource.CUSTOM
    ) = TabProfileEntity(
        id = "tab_1",
        slotNumber = 1,
        label = "Test",
        currentUrl = "https://example.com",
        pageTitle = "Example",
        contextId = "ctx_1",
        profileDirName = "tab_1",
        proxyType = proxyType.name,
        proxyHost = proxyHost,
        proxyPort = proxyPort,
        localeFromIp = localeFromIp,
        timezoneFromIp = timezoneFromIp,
        geoMode = geoMode.name,
        geoSource = geoSource.name
    )

    @Test
    fun routeForDistinguishesDirectProxyAndInvalidProxy() {
        assertEquals(
            IpSyncRoute.DIRECT_OR_VPN,
            ProfileIpSyncRules.routeFor(ProxyConfig(type = ProxyType.DIRECT))
        )
        assertEquals(
            IpSyncRoute.PROXY,
            ProfileIpSyncRules.routeFor(
                ProxyConfig(type = ProxyType.SOCKS5, host = "1.2.3.4", port = 1080)
            )
        )
        assertEquals(
            IpSyncRoute.PROXY_INVALID,
            ProfileIpSyncRules.routeFor(
                ProxyConfig(type = ProxyType.HTTP, host = "", port = 0)
            )
        )
    }

    @Test
    fun needsIpSyncOnlyWhenAnySettingIsIpBasedAndActive() {
        assertFalse(
            ProfileIpSyncRules.needsIpSync(
                baseProfile(
                    localeFromIp = false,
                    timezoneFromIp = false,
                    geoMode = GeolocationMode.ALLOW,
                    geoSource = GeolocationSource.LOCATION
                )
            )
        )
        assertFalse(
            ProfileIpSyncRules.needsIpSync(
                baseProfile(
                    localeFromIp = false,
                    timezoneFromIp = false,
                    geoMode = GeolocationMode.BLOCK,
                    geoSource = GeolocationSource.IP_BASED
                )
            )
        )
        assertTrue(ProfileIpSyncRules.needsIpSync(baseProfile(localeFromIp = true)))
        assertTrue(ProfileIpSyncRules.needsIpSync(baseProfile(timezoneFromIp = true)))
        assertTrue(
            ProfileIpSyncRules.needsIpSync(
                baseProfile(geoMode = GeolocationMode.ALLOW, geoSource = GeolocationSource.IP_BASED)
            )
        )
    }

    @Test
    fun resolveFromExitUpdatesOnlyIpBasedFields() {
        val exit = DetectedProxyExit(
            ip = "203.0.113.10",
            country = "Japan",
            countryCode = "JP",
            city = "Tokyo",
            timezone = "Asia/Tokyo",
            latitude = 35.6762,
            longitude = 139.6503
        )
        val profile = baseProfile(
            localeFromIp = true,
            timezoneFromIp = false,
            geoMode = GeolocationMode.ALLOW,
            geoSource = GeolocationSource.IP_BASED
        )
        val resolved = ProfileIpSyncRules.resolveFromExit(profile, exit)
        assertTrue(resolved.hasUpdates)
        assertNull(resolved.timezoneOverride)
        assertEquals("ja-JP", resolved.localeCode)
        assertEquals(35.6762, resolved.geoLatitude!!, 0.0001)
        assertEquals(139.6503, resolved.geoLongitude!!, 0.0001)
        assertEquals("Tokyo, JP", resolved.geoCityName)
    }

    @Test
    fun resolveSystemFallbackMatchesDeviceLocaleAndNeverFabricatesCoords() {
        val profile = baseProfile(
            localeFromIp = true,
            timezoneFromIp = true,
            geoMode = GeolocationMode.ALLOW,
            geoSource = GeolocationSource.IP_BASED
        )
        val fallback = ProfileIpSyncRules.resolveSystemFallback(
            profile = profile,
            systemTzId = "America/Mexico_City",
            systemLocale = Locale("es", "MX")
        )
        assertEquals("America/Mexico_City", fallback.timezoneOverride)
        assertEquals("es-MX", fallback.localeCode)
        assertNull(fallback.geoLatitude)
        assertNull(fallback.geoLongitude)
        assertNull(fallback.geoCityName)
    }

    @Test
    fun systemFallbackLocaleHandlesExactCountryAndLanguage() {
        assertEquals(ProfileLocale.ES_MX, ProfileIpSyncRules.systemFallbackLocale(Locale("es", "MX")))
        assertEquals(ProfileLocale.EN_CA, ProfileIpSyncRules.systemFallbackLocale(Locale("en", "CA")))
        assertEquals(ProfileLocale.DE_DE, ProfileIpSyncRules.systemFallbackLocale(Locale("de", "AT")))
    }

    @Test
    fun timezoneFormatModeSummaryReflectsIpBasedState() {
        assertEquals(
            "Basada en IP · pendiente de detectar",
            TimezoneCatalog.formatModeSummary("", fromIp = true)
        )
        assertTrue(
            TimezoneCatalog.formatModeSummary("America/New_York", fromIp = true)
                .startsWith("Basada en IP · ")
        )
        assertEquals(
            "Sistema (sin override)",
            TimezoneCatalog.formatModeSummary("", fromIp = false, hasProxy = false)
        )
    }
}
