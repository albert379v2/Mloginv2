package com.albert379v2.mlogin.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Pestaña normal dentro de un perfil (Paso 1 del rediseño, REDISENO.md §2.1).
 *
 * Todas las pestañas de un perfil comparten su `contextId`, su proxy, su
 * huella y sus cookies. Borrar el perfil borra sus pestañas (CASCADE).
 *
 * Solo una pestaña es activa por perfil (lo garantiza el código, no un
 * constraint). `sessionStatePath` es la ruta opcional al estado serializado
 * de la pestaña (ver REDISENO.md §3.4); vacío en v1 = restaurar solo por URL.
 */
@Entity(
    tableName = "tabs",
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["profileId"]),
        Index(value = ["profileId", "isActive"])
    ]
)
data class TabEntity(
    @PrimaryKey val id: String,
    val profileId: String,
    val url: String,
    val title: String,
    val sortOrder: Int = 0,
    val isActive: Boolean = false,
    // Hoy vive en SuspendedTab.desktopMode (solo memoria); en Room
    // sobrevive al cierre del perfil.
    val desktopMode: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val lastAccessedAt: Long = System.currentTimeMillis(),
    val sessionStatePath: String = ""
)
