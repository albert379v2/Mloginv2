package com.albert379v2.mlogin.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * DAO de pestañas (Paso 1 del rediseño). Las pestañas son pestañas
 * normales dentro de un perfil: comparten su `contextId`, proxy, huella
 * y cookies. La navegación (URL/título) vive aquí, no en el perfil.
 */
@Dao
interface TabDao {
    @Query("SELECT * FROM tabs WHERE profileId = :profileId ORDER BY sortOrder ASC")
    suspend fun getTabsForProfile(profileId: String): List<TabEntity>

    @Query(
        "SELECT * FROM tabs WHERE profileId = :profileId " +
            "ORDER BY sortOrder ASC"
    )
    fun observeTabsForProfile(profileId: String): Flow<List<TabEntity>>

    @Query(
        "SELECT * FROM tabs WHERE profileId = :profileId AND isActive = 1 " +
            "ORDER BY sortOrder ASC LIMIT 1"
    )
    suspend fun getActiveTabForProfile(profileId: String): TabEntity?

    @Query("SELECT * FROM tabs WHERE id = :id LIMIT 1")
    suspend fun getTabById(id: String): TabEntity?

    @Query("SELECT COUNT(*) FROM tabs WHERE profileId = :profileId")
    suspend fun countTabsForProfile(profileId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(tab: TabEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tabs: List<TabEntity>)

    /**
     * Navegación de una pestaña: solo sus columnas, atómicamente.
     * Null [url]/[title] keeps the stored value. También actualiza su
     * `lastAccessedAt`; el `lastAccessedAt` del perfil lo actualiza el
     * repositorio aparte (ProfileDao.updateLastAccessedAt).
     */
    @Query(
        "UPDATE tabs SET " +
            "url = COALESCE(:url, url), " +
            "title = COALESCE(:title, title), " +
            "lastAccessedAt = :lastAccessedAt " +
            "WHERE id = :id"
    )
    suspend fun updateNavigationState(
        id: String,
        url: String?,
        title: String?,
        lastAccessedAt: Long
    ): Int

    /** Marca una sola pestaña como activa dentro de su perfil. */
    @Query(
        "UPDATE tabs SET isActive = CASE WHEN id = :tabId THEN 1 ELSE 0 END " +
            "WHERE profileId = :profileId"
    )
    suspend fun setActiveTab(profileId: String, tabId: String): Int

    @Query("UPDATE tabs SET desktopMode = :desktopMode WHERE id = :id")
    suspend fun updateDesktopMode(id: String, desktopMode: Boolean): Int

    @Query("DELETE FROM tabs WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM tabs WHERE profileId = :profileId")
    suspend fun deleteTabsForProfile(profileId: String)
}
