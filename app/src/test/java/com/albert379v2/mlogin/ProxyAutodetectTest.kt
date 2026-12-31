package com.albert379v2.mlogin

import com.albert379v2.mlogin.browser.DetectedProxyExit
import com.albert379v2.mlogin.browser.ProxyAutodetectRules
import com.albert379v2.mlogin.data.ProfileLocale
import com.albert379v2.mlogin.data.ProxyConfig
import com.albert379v2.mlogin.data.ProxyType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyAutodetectTest {

    @Test
    fun localeMappingForClearCountries() {
        assertEquals(ProfileLocale.EN_US, ProxyAutodetectRules.localeForCountry("US"))
        assertEquals(ProfileLocale.EN_GB, ProxyAutodetectRules.localeForCountry("GB"))
        assertEquals(ProfileLocale.ES_MX, ProxyAutodetectRules.localeForCountry("MX"))
        assertEquals(ProfileLocale.ES_ES, ProxyAutodetectRules.localeForCountry("es"))
        assertEquals(ProfileLocale.ES_CO, ProxyAutodetectRules.localeForCountry("CO"))
        assertEquals(ProfileLocale.PT_BR, ProxyAutodetectRules.localeForCountry("BR"))
        assertEquals(ProfileLocale.FR_FR, ProxyAutodetectRules.localeForCountry("FR"))
        assertEquals(ProfileLocale.DE_DE, ProxyAutodetectRules.localeForCountry("DE"))
        assertEquals(ProfileLocale.IT_IT, ProxyAutodetectRules.localeForCountry("IT"))
        assertEquals(ProfileLocale.JA_JP, ProxyAutodetectRules.localeForCountry("JP"))
    }

    @Test
    fun localeMappingLeavesAmbiguousCountriesAlone() {
        assertEquals(ProfileLocale.EN_CA, ProxyAutodetectRules.localeForCountry("CA"))
        assertNull(ProxyAutodetectRules.localeForCountry("CH"))
        assertNull(ProxyAutodetectRules.localeForCountry(""))
        assertNull(ProxyAutodetectRules.localeForCountry("ZZ"))
    }

    @Test
    fun resolveLocalePrefersExactApiLanguageMatchThenCountryFallback() {
        assertEquals(
            ProfileLocale.FR_CA,
            ProxyAutodetectRules.resolveLocale(
                DetectedProxyExit(
                    ip = "198.51.100.1",
                    country = "Canada",
                    countryCode = "CA",
                    city = "Quebec City",
                    timezone = "America/Toronto",
                    languages = "fr-CA,en-CA"
                )
            )
        )
        assertEquals(
            ProfileLocale.EN_CA,
            ProxyAutodetectRules.resolveLocale(
                DetectedProxyExit(
                    ip = "198.51.100.2",
                    country = "Canada",
                    countryCode = "CA",
                    city = "Montreal",
                    timezone = "America/Toronto",
                    languages = "en-CA,fr-CA,iu"
                )
            )
        )
        assertEquals(
            ProfileLocale.EN_CA,
            ProxyAutodetectRules.resolveLocale(
                DetectedProxyExit(
                    ip = "198.51.100.3",
                    country = "Canada",
                    countryCode = "CA",
                    city = "Montreal",
                    timezone = "America/Toronto",
                    languages = ""
                )
            )
        )
        assertNull(
            ProxyAutodetectRules.resolveLocale(
                DetectedProxyExit(
                    ip = "198.51.100.4",
                    country = "Switzerland",
                    countryCode = "CH",
                    city = "Zurich",
                    timezone = "Europe/Zurich",
                    languages = "de-CH,fr-CH,it-CH,rm"
                )
            )
        )
    }

    @Test
    fun applyFillsTimezoneAndSuggestedLocale() {
        val update = ProxyAutodetectRules.applyToForm(
            currentTimezoneOverride = "",
            currentLocale = ProfileLocale.ES_MX,
            detected = DetectedProxyExit(
                ip = "203.0.113.10",
                country = "United States",
                countryCode = "US",
                city = "Los Angeles",
                timezone = "America/Los_Angeles"
            )
        )
        assertEquals("America/Los_Angeles", update.timezoneOverride)
        assertEquals(ProfileLocale.EN_US, update.locale)
        assertTrue(update.localeSuggested)
        assertTrue(update.message.contains("Los Angeles"))
        assertTrue(update.message.contains("America/Los_Angeles"))
    }

    @Test
    fun applyKeepsFieldsWhenExitHasNoTimezoneOrClearLocale() {
        val update = ProxyAutodetectRules.applyToForm(
            currentTimezoneOverride = "America/Mexico_City",
            currentLocale = ProfileLocale.ES_ES,
            detected = DetectedProxyExit(
                ip = "203.0.113.20",
                country = "Switzerland",
                countryCode = "CH",
                city = "Zurich",
                timezone = ""
            )
        )
        assertEquals("America/Mexico_City", update.timezoneOverride)
        assertEquals(ProfileLocale.ES_ES, update.locale)
        assertFalse(update.localeSuggested)
        assertTrue(update.message.contains("quedó como estaba"))
    }

    @Test
    fun autodetectRequiresCompleteProxy() {
        assertFalse(
            ProxyAutodetectRules.canAutodetect(ProxyConfig(type = ProxyType.DIRECT))
        )
        assertFalse(
            ProxyAutodetectRules.canAutodetect(
                ProxyConfig(type = ProxyType.SOCKS5, host = "", port = 0)
            )
        )
        assertFalse(
            ProxyAutodetectRules.canAutodetect(
                ProxyConfig(type = ProxyType.HTTP, host = "proxy.example", port = 0)
            )
        )
        assertTrue(
            ProxyAutodetectRules.canAutodetect(
                ProxyConfig(type = ProxyType.SOCKS5, host = "proxy.example", port = 1080)
            )
        )
    }

    @Test
    fun applyPropagatesValidCoordinatesAndRejectsInvalidOnes() {
        val valid = ProxyAutodetectRules.applyToForm(
            currentTimezoneOverride = "",
            currentLocale = ProfileLocale.ES_MX,
            detected = DetectedProxyExit(
                ip = "203.0.113.30",
                country = "United States",
                countryCode = "US",
                city = "New York",
                timezone = "America/New_York",
                latitude = 40.7128,
                longitude = -74.0060
            )
        )
        assertEquals(40.7128, valid.latitude!!, 0.0001)
        assertEquals(-74.0060, valid.longitude!!, 0.0001)
        assertEquals("New York, US", valid.cityName)
        assertTrue(valid.message.contains("Coordenadas"))

        val invalid = ProxyAutodetectRules.applyToForm(
            currentTimezoneOverride = "",
            currentLocale = ProfileLocale.ES_MX,
            detected = DetectedProxyExit(
                ip = "203.0.113.31",
                country = "United States",
                countryCode = "US",
                city = "Nowhere",
                timezone = "America/New_York",
                latitude = 120.0,
                longitude = -74.0060
            )
        )
        assertNull(invalid.latitude)
        assertNull(invalid.longitude)
        assertFalse(invalid.message.contains("Coordenadas"))
    }

    @Test
    fun geolocationRulesValidateAndFormat() {
        val parsed = com.albert379v2.mlogin.ui.components.GeolocationRules.parseCoordinates("40,7128", "-74.0060")
        assertTrue(parsed.isSuccess)
        assertEquals(40.7128, parsed.getOrThrow().first, 0.0001)
        assertEquals(-74.0060, parsed.getOrThrow().second, 0.0001)

        assertTrue(com.albert379v2.mlogin.ui.components.GeolocationRules.parseCoordinates("95", "0").isFailure)
        assertTrue(com.albert379v2.mlogin.ui.components.GeolocationRules.parseCoordinates("10", "181").isFailure)
        assertTrue(com.albert379v2.mlogin.ui.components.GeolocationRules.parseCoordinates("abc", "0").isFailure)

        assertEquals(
            "Bloqueada",
            com.albert379v2.mlogin.ui.components.GeolocationRules.formatSummary(
                com.albert379v2.mlogin.data.GeolocationMode.BLOCK, 40.7128, -74.0060, hasProxy = true
            )
        )
        assertTrue(
            com.albert379v2.mlogin.ui.components.GeolocationRules.formatSummary(
                com.albert379v2.mlogin.data.GeolocationMode.ALLOW, null, null, hasProxy = true
            ).contains("GPS real")
        )

        assertTrue(
            com.albert379v2.mlogin.ui.components.GeolocationRules.formatSummary(
                com.albert379v2.mlogin.data.GeolocationMode.PROMPT,
                null,
                null,
                hasProxy = true,
                source = com.albert379v2.mlogin.data.GeolocationSource.IP_BASED
            ).contains("basada en IP")
        )
        assertEquals(
            "Permitir · Madrid, ES",
            com.albert379v2.mlogin.ui.components.GeolocationRules.formatSummary(
                com.albert379v2.mlogin.data.GeolocationMode.ALLOW,
                40.4168,
                -3.7038,
                hasProxy = true,
                source = com.albert379v2.mlogin.data.GeolocationSource.LOCATION,
                cityName = "Madrid, ES"
            )
        )
    }
}
