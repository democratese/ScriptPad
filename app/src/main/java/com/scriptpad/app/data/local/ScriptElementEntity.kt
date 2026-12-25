package com.scriptpad.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.scriptpad.app.data.model.ElementType

@Entity(
    tableName = "script_elements",
    foreignKeys = [
        ForeignKey(
            entity = ScreenplayEntity::class,
            parentColumns = ["id"],
            childColumns = ["screenplayId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["screenplayId", "position"])
    ]
)
data class ScriptElementEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val screenplayId: Long,
    val position: Int,
    val type: ElementType,
    val text: String = "",
    /** Optional color accent (ARGB hex) used on Index Cards for SCENE_HEADING elements. */
    val sceneColorHex: Long? = null,
    /** Optional beat/synopsis note attached to SCENE_HEADING elements for Index Cards. */
    val sceneSummary: String = ""
)
