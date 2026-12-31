package com.albert379v2.mlogin.data

enum class CanvasMode(val displayName: String) {
    REAL("Real"),
    NOISE("Ruido"),
    BLOCK("Bloquear");

    companion object {
        fun fromString(value: String): CanvasMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: REAL
    }
}

enum class SignalMode(val displayName: String) {
    REAL("Real"),
    NOISE("Ruido");

    companion object {
        fun fromString(value: String): SignalMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: REAL
    }
}

enum class WebglMetaMode(val displayName: String) {
    REAL("Real"),
    MASK("Preset / manual");

    companion object {
        fun fromString(value: String): WebglMetaMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: MASK
    }
}

data class ScreenOption(
    val id: String,
    val label: String,
    val width: Int,
    val height: Int,
    val pixelRatio: Float
)

object HardwareRules {
    /** Sentinel stored in Room screen override columns to keep the device's real screen & DPR. */
    const val SCREEN_REAL_SENTINEL: Int = -1

    val CPU_OPTIONS: List<Int> = listOf(0, 4, 6, 8, 12)

    val SCREEN_OPTIONS: List<ScreenOption> = listOf(
        ScreenOption("real", "Real (dispositivo)", SCREEN_REAL_SENTINEL, SCREEN_REAL_SENTINEL, -1f),
        ScreenOption("preset", "Preset", 0, 0, 0f),
        ScreenOption("393x873", "393×873 @ 2.75", 393, 873, 2.75f),
        ScreenOption("360x800", "360×800 @ 3.0", 360, 800, 3.0f),
        ScreenOption("412x915", "412×915 @ 2.625", 412, 915, 2.625f),
        ScreenOption("384x854", "384×854 @ 2.8125", 384, 854, 2.8125f)
    )

    val GPU_PRESETS: List<Pair<String, String>> = listOf(
        "Qualcomm" to "Adreno (TM) 650",
        "Qualcomm" to "Adreno (TM) 640",
        "Qualcomm" to "Adreno (TM) 660",
        "ARM" to "Mali-G77",
        "ARM" to "Mali-G78"
    )

    /**
     * Real Firefox for Android appends ", or similar" to both gl.RENDERER and
     * UNMASKED_RENDERER_WEBGL (e.g. "Adreno (TM) 650, or similar").
     */
    fun formatFirefoxRenderer(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.endsWith(", or similar", ignoreCase = true)) {
            trimmed
        } else {
            "$trimmed, or similar"
        }
    }

    fun normalizeCpuCores(cores: Int): Int =
        if (cores in CPU_OPTIONS) cores else cores.coerceIn(0, 32)

    fun normalizeScreenWidth(width: Int): Int =
        if (width == SCREEN_REAL_SENTINEL) SCREEN_REAL_SENTINEL else width.coerceIn(0, 4096)

    fun normalizeScreenHeight(height: Int): Int =
        if (height == SCREEN_REAL_SENTINEL) SCREEN_REAL_SENTINEL else height.coerceIn(0, 8192)

    fun normalizePixelRatio(ratio: Float): Float = when {
        !ratio.isFinite() -> 0f
        ratio < 0f -> -1f
        ratio > 0f -> ratio.coerceIn(0.5f, 6f)
        else -> 0f
    }

    fun isRealScreen(width: Int, height: Int, ratio: Float): Boolean =
        width == SCREEN_REAL_SENTINEL || height == SCREEN_REAL_SENTINEL || ratio < 0f

    fun selectedScreenOptionId(width: Int, height: Int, ratio: Float): String {
        if (isRealScreen(width, height, ratio)) return "real"
        if (width <= 0 || height <= 0 || ratio <= 0f) return "preset"
        return SCREEN_OPTIONS.firstOrNull {
            it.width == width && it.height == height && kotlin.math.abs(it.pixelRatio - ratio) < 0.01f
        }?.id ?: "preset"
    }

    fun formatSummary(
        canvasMode: CanvasMode,
        webglImageMode: SignalMode,
        webglMetaMode: WebglMetaMode,
        audioMode: SignalMode,
        cpuCoresOverride: Int,
        presetCpuCores: Int
    ): String {
        val cpu = if (cpuCoresOverride > 0) cpuCoresOverride else presetCpuCores
        val cpuPart = if (cpu > 0) "$cpu núcleos" else "CPU real"
        val gpuPart = if (webglMetaMode == WebglMetaMode.REAL) "GPU real" else "GPU enmascarada"
        return "$cpuPart · Canvas: ${canvasMode.displayName} · WebGL img: ${webglImageMode.displayName} · $gpuPart · Audio: ${audioMode.displayName}"
    }
}
