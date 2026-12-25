package com.scriptpad.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class ScreenplaySummaryRow(
    val id: Long,
    val title: String,
    val credit: String,
    val author: String,
    val draftDate: String,
    val synopsis: String,
    val updatedAt: Long,
    val sceneCount: Int,
    val elementCount: Int
)

@Dao
interface ScreenplayDao {

    @Query(
        """
        SELECT s.id, s.title, s.credit, s.author, s.draftDate, s.synopsis, s.updatedAt,
               SUM(CASE WHEN e.type = 'SCENE_HEADING' THEN 1 ELSE 0 END) AS sceneCount,
               COUNT(e.id) AS elementCount
        FROM screenplays s
        LEFT JOIN script_elements e ON s.id = e.screenplayId
        GROUP BY s.id
        ORDER BY s.updatedAt DESC
        """
    )
    fun observeScreenplaySummaries(): Flow<List<ScreenplaySummaryRow>>

    @Query("SELECT * FROM screenplays WHERE id = :id")
    fun observeScreenplay(id: Long): Flow<ScreenplayEntity?>

    @Query("SELECT * FROM screenplays WHERE id = :id")
    suspend fun getScreenplay(id: Long): ScreenplayEntity?

    @Query("SELECT COUNT(*) FROM screenplays")
    suspend fun countScreenplays(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScreenplay(screenplay: ScreenplayEntity): Long

    @Update
    suspend fun updateScreenplay(screenplay: ScreenplayEntity)

    @Query("UPDATE screenplays SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touchScreenplay(id: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM screenplays WHERE id = :id")
    suspend fun deleteScreenplay(id: Long)

    @Query("SELECT * FROM script_elements WHERE screenplayId = :screenplayId ORDER BY position ASC, id ASC")
    fun observeElements(screenplayId: Long): Flow<List<ScriptElementEntity>>

    @Query("SELECT * FROM script_elements WHERE screenplayId = :screenplayId ORDER BY position ASC, id ASC")
    suspend fun getElements(screenplayId: Long): List<ScriptElementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertElement(element: ScriptElementEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertElements(elements: List<ScriptElementEntity>): List<Long>

    @Update
    suspend fun updateElement(element: ScriptElementEntity)

    @Update
    suspend fun updateElements(elements: List<ScriptElementEntity>)

    @Query("DELETE FROM script_elements WHERE id = :elementId")
    suspend fun deleteElement(elementId: Long)

    @Query("DELETE FROM script_elements WHERE screenplayId = :screenplayId")
    suspend fun deleteElementsForScreenplay(screenplayId: Long)

    @Transaction
    suspend fun replaceElements(screenplayId: Long, elements: List<ScriptElementEntity>) {
        deleteElementsForScreenplay(screenplayId)
        val reindexed = elements.mapIndexed { index, el ->
            el.copy(id = 0, screenplayId = screenplayId, position = index)
        }
        insertElements(reindexed)
        touchScreenplay(screenplayId)
    }
}
