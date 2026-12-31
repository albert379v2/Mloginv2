package com.albert379v2.mlogin.browser

import com.albert379v2.mlogin.data.CanvasMode
import com.albert379v2.mlogin.data.DevicePreset
import com.albert379v2.mlogin.data.HardwareRules
import com.albert379v2.mlogin.data.SignalMode
import com.albert379v2.mlogin.data.TabProfileEntity
import com.albert379v2.mlogin.data.WebglMetaMode
import org.junit.Assert.assertEquals
import org.junit.Test

class HardwareConfigTest {

    @Test
    fun formatFirefoxRendererAppendsOrSimilarOnce() {
        assertEquals("", HardwareRules.formatFirefoxRenderer("   "))
        assertEquals(
            "Adreno (TM) 650, or similar",
            HardwareRules.formatFirefoxRenderer("Adreno (TM) 650")
        )
        assertEquals(
            "Adreno (TM) 650, or similar",
            HardwareRules.formatFirefoxRenderer("Adreno (TM) 650, or similar")
        )
        assertEquals(
            "Mali-G78, or similar",
            HardwareRules.formatFirefoxRenderer("  Mali-G78  ")
        )
    }

    @Test
    fun tabSpoofSpecAppliesOverridesAndFirefoxRenderer() {
        val profile = TabProfileEntity(
            id = "tab-hw",
            slotNumber = 1,
            label = "HW",
            currentUrl = "https://example.com",
            pageTitle = "Example",
            contextId = "ctx-hw",
            profileDirName = "tab-hw",
            devicePreset = DevicePreset.POCO_F3.name,
            cpuCoresOverride = 6,
            customWebglVendor = "ARM",
            customWebglRenderer = "Mali-G78",
            screenWidthOverride = 360,
            screenHeightOverride = 800,
            pixelRatioOverride = 3.0f,
            canvasMode = CanvasMode.REAL.name,
            webglImageMode = SignalMode.REAL.name,
            webglMetaMode = WebglMetaMode.MASK.name,
            audioMode = SignalMode.REAL.name
        )
        val spec = TabSpoofSpec.fromProfile(profile)
        assertEquals(6, spec.hardwareConcurrency)
        assertEquals("ARM", spec.webglVendor)
        assertEquals("Mali-G78, or similar", spec.webglRenderer)
        assertEquals(360, spec.screenWidth)
        assertEquals(800, spec.screenHeight)
        assertEquals(3.0f, spec.pixelRatio, 0.0001f)
        assertEquals("REAL", spec.canvasMode)
        assertEquals("REAL", spec.webglImageMode)
        assertEquals("MASK", spec.webglMetaMode)
        assertEquals("REAL", spec.audioMode)
    }

    @Test
    fun tabSpoofSpecClearsWebglStringsWhenMetaModeIsReal() {
        val profile = TabProfileEntity(
            id = "tab-real-gpu",
            slotNumber = 2,
            label = "Real GPU",
            currentUrl = "https://example.com",
            pageTitle = "Example",
            contextId = "ctx-real-gpu",
            profileDirName = "tab-real-gpu",
            devicePreset = DevicePreset.POCO_F3.name,
            webglMetaMode = WebglMetaMode.REAL.name
        )
        val spec = TabSpoofSpec.fromProfile(profile)
        assertEquals("", spec.webglVendor)
        assertEquals("", spec.webglRenderer)
        assertEquals("REAL", spec.webglMetaMode)
    }

    @Test
    fun realScreenSentinelPreservedByNormalizationAndDisablesSpoof() {
        val real = HardwareRules.SCREEN_OPTIONS.first { it.id == "real" }
        assertEquals(HardwareRules.SCREEN_REAL_SENTINEL, HardwareRules.normalizeScreenWidth(real.width))
        assertEquals(HardwareRules.SCREEN_REAL_SENTINEL, HardwareRules.normalizeScreenHeight(real.height))
        assertEquals(-1f, HardwareRules.normalizePixelRatio(real.pixelRatio), 0.0001f)
        assertEquals("real", HardwareRules.selectedScreenOptionId(real.width, real.height, real.pixelRatio))
        assertEquals("preset", HardwareRules.selectedScreenOptionId(0, 0, 0f))
        assertEquals(0, HardwareRules.normalizeScreenWidth(-5))
        assertEquals(0, HardwareRules.normalizeScreenHeight(-5))
        assertEquals(0f, HardwareRules.normalizePixelRatio(Float.NaN), 0.0001f)

        val profile = TabProfileEntity(
            id = "tab-real-screen",
            slotNumber = 3,
            label = "Real Screen",
            currentUrl = "https://example.com",
            pageTitle = "Example",
            contextId = "ctx-real-screen",
            profileDirName = "tab-real-screen",
            devicePreset = DevicePreset.POCO_F3.name,
            screenWidthOverride = real.width,
            screenHeightOverride = real.height,
            pixelRatioOverride = real.pixelRatio
        )
        val spec = TabSpoofSpec.fromProfile(profile)
        assertEquals(0, spec.screenWidth)
        assertEquals(0, spec.screenHeight)
        assertEquals(0f, spec.pixelRatio, 0.0001f)
    }
}
