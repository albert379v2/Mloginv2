package com.albert379v2.mlogin.ui.components

import com.albert379v2.mlogin.browser.DetectedProxyExit
import com.albert379v2.mlogin.data.GeolocationSource
import com.albert379v2.mlogin.data.ProfileLocale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyVerifyFormattingTest {

    @Test
    fun countryCodeToFlagConvertsIsoCodesSafely() {
        assertEquals("🇺🇸", ProxyVerifyFormatting.countryCodeToFlag("us"))
        assertEquals("🇲🇽", ProxyVerifyFormatting.countryCodeToFlag("MX"))
        assertEquals("", ProxyVerifyFormatting.countryCodeToFlag(""))
        assertEquals("", ProxyVerifyFormatting.countryCodeToFlag("USA"))
        assertEquals("", ProxyVerifyFormatting.countryCodeToFlag("12"))
    }

    @Test
    fun locationTitlePrefersCountryAndCityWithCleanFallback() {
        val full = DetectedProxyExit(
            ip = "203.0.113.10",
            country = "United States",
            countryCode = "US",
            city = "Buffalo",
            timezone = "America/New_York",
            latitude = 42.8864,
            longitude = -78.8784
        )
        assertEquals("United States · Buffalo", ProxyVerifyFormatting.locationTitle(full))
        assertEquals("Salida verificada", ProxyVerifyFormatting.locationTitle(null))
    }

    @Test
    fun extractLatencySuffixParsesMsBadge() {
        assertEquals("178 ms", ProxyVerifyFormatting.extractLatencySuffix("Proxy HTTP conectado OK (178 ms)."))
        assertEquals("", ProxyVerifyFormatting.extractLatencySuffix("Proxy OK"))
    }

    @Test
    fun buildPreviewAppliesIpBasedGeoAndKeepsCustomGeoUnchanged() {
        val detected = DetectedProxyExit(
            ip = "203.0.113.10",
            country = "United States",
            countryCode = "US",
            city = "Buffalo",
            timezone = "America/New_York",
            latitude = 42.8864,
            longitude = -78.8784
        )
        val ipPreview = ProxyVerifyFormatting.buildPreview(
            currentTimezoneOverride = "",
            currentLocale = ProfileLocale.ES_ES,
            geoSource = GeolocationSource.IP_BASED,
            detected = detected
        )
        assertEquals("America/New_York", ipPreview.timezoneLabel)
        assertEquals("en-US", ipPreview.localeLabel)
        assertEquals("Buffalo, US", ipPreview.geoLabel)
        assertTrue(ipPreview.appliesGeo)

        val customPreview = ProxyVerifyFormatting.buildPreview(
            currentTimezoneOverride = "Europe/Madrid",
            currentLocale = ProfileLocale.ES_ES,
            geoSource = GeolocationSource.CUSTOM,
            detected = detected
        )
        assertFalse(customPreview.appliesGeo)
        assertEquals("Personalizada (sin cambios)", customPreview.geoLabel)
    }

    @Test
    fun buildPreviewKeepsAmbiguousLocaleAndMissingTimezoneUnchanged() {
        val detected = DetectedProxyExit(
            ip = "198.51.100.5",
            country = "Switzerland",
            countryCode = "CH",
            city = "Zurich",
            timezone = "",
            latitude = null,
            longitude = null
        )
        val preview = ProxyVerifyFormatting.buildPreview(
            currentTimezoneOverride = "Europe/Berlin",
            currentLocale = ProfileLocale.DE_DE,
            geoSource = GeolocationSource.IP_BASED,
            detected = detected
        )
        assertEquals("Europe/Berlin (sin cambios)", preview.timezoneLabel)
        assertEquals("de-DE (sin cambios)", preview.localeLabel)
        assertEquals("Sin coordenadas en la salida", preview.geoLabel)
        assertFalse(preview.appliesGeo)
    }
}
