package com.albert379v2.mlogin.data

import androidx.room.Embedded
import androidx.room.Relation

/**
 * Perfil con sus pestañas, para leer el modelo nuevo en una sola consulta
 * (Paso 1 del rediseño). El repositorio lo convierte al modelo de dominio
 * transitorio [TabProfileEntity] (perfil + su pestaña activa).
 */
data class ProfileWithTabs(
    @Embedded val profile: ProfileEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "profileId",
        entity = TabEntity::class
    )
    val tabs: List<TabEntity>
) {
    /** La pestaña activa del perfil, o la primera si ninguna lo está. */
    fun activeTab(): TabEntity? =
        tabs.firstOrNull { it.isActive } ?: tabs.firstOrNull()
}
