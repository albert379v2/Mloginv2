package com.albert379v2.mlogin

import com.albert379v2.mlogin.data.ProfileLocale
import com.albert379v2.mlogin.ui.components.CityLocationCatalog
import com.albert379v2.mlogin.ui.components.LanguageRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CityLocationCatalogTest {

    @Test
    fun catalogHasUniqueIdsAndValidCoordinates() {
        val ids = CityLocationCatalog.all.map { it.id }
        assertEquals("City IDs must be unique", ids.size, ids.toSet().size)
        CityLocationCatalog.all.forEach { city ->
            assertTrue("Valid lat for ${city.id}", city.latitude in -90.0..90.0)
            assertTrue("Valid lon for ${city.id}", city.longitude in -180.0..180.0)
            assertTrue("Non-blank timezone for ${city.id}", city.timezoneId.contains('/'))
        }
    }

    @Test
    fun cityFilterMatchesCityCountryAndCode() {
        val madrid = CityLocationCatalog.filter("madrid")
        assertEquals(1, madrid.size)
        assertEquals("ES", madrid.first().countryCode)

        val germany = CityLocationCatalog.filter("germany")
        assertTrue(germany.any { it.city == "Berlin" })

        val byCode = CityLocationCatalog.filter("de")
        assertTrue(byCode.any { it.countryCode == "DE" })

        val allBack = CityLocationCatalog.filter("   ")
        assertEquals(CityLocationCatalog.all.size, allBack.size)
    }

    @Test
    fun languageRulesFilterAndFormatSummary() {
        val german = LanguageRules.filter("de-DE")
        assertEquals(listOf(ProfileLocale.DE_DE), german)

        val spanish = LanguageRules.filter("español")
        assertTrue(spanish.size >= 3)

        assertEquals(
            "Basado en IP · de-DE",
            LanguageRules.formatSummary(ProfileLocale.DE_DE, fromIp = true)
        )
        assertEquals(
            "Deutsch (DE) (de-DE)",
            LanguageRules.formatSummary(ProfileLocale.DE_DE, fromIp = false)
        )
    }
}
