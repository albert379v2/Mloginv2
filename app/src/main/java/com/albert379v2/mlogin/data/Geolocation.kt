package com.albert379v2.mlogin.data

/**
 * Geolocalización por perfil.
 *
 * Estos dos enums vivían al inicio de TabProfileEntity.kt. En el Paso 1
 * del rediseño (Room v15→v16) esa clase dejó de ser una entidad Room y
 * pasó a adaptador de dominio; los enums se mueven aquí, a su propio
 * archivo, sin cambiar ni un valor: si se borran, Room/KSP falla con
 * "ProfileEntity references a type that is not present" (CI #11 del
 * intento anterior del Paso 1). No duplicarlos en ningún otro archivo.
 */
enum class GeolocationMode(val displayName: String) {
    PROMPT("Preguntar"),
    ALLOW("Permitir"),
    BLOCK("Bloquear");

    companion object {
        fun fromString(value: String): GeolocationMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: PROMPT
    }
}

enum class GeolocationSource(val displayName: String) {
    IP_BASED("Basada en IP"),
    CUSTOM("Manual"),
    LOCATION("Ubicación");

    companion object {
        fun fromString(value: String): GeolocationSource =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: IP_BASED
    }
}
