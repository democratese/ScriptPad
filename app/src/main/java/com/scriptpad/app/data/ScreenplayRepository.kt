package com.scriptpad.app.data

import com.scriptpad.app.data.backup.ScreenplayBackupSerializer
import com.scriptpad.app.data.local.ScreenplayDao
import com.scriptpad.app.data.local.ScreenplayEntity
import com.scriptpad.app.data.local.ScreenplaySummaryRow
import com.scriptpad.app.data.local.ScriptElementEntity
import com.scriptpad.app.data.model.ElementType
import com.scriptpad.app.domain.ScriptAnalyzer
import kotlinx.coroutines.flow.Flow

class ScreenplayRepository(
    private val dao: ScreenplayDao
) {
    fun observeScreenplaySummaries(): Flow<List<ScreenplaySummaryRow>> =
        dao.observeScreenplaySummaries()

    fun observeScreenplay(id: Long): Flow<ScreenplayEntity?> =
        dao.observeScreenplay(id)

    fun observeElements(screenplayId: Long): Flow<List<ScriptElementEntity>> =
        dao.observeElements(screenplayId)

    suspend fun getScreenplay(id: Long): ScreenplayEntity? =
        dao.getScreenplay(id)

    suspend fun getElements(screenplayId: Long): List<ScriptElementEntity> =
        dao.getElements(screenplayId)

    suspend fun createScreenplay(
        title: String,
        author: String = "",
        credit: String = "Written by",
        draftDate: String = "",
        contactInfo: String = "",
        synopsis: String = ""
    ): Long {
        val now = System.currentTimeMillis()
        val id = dao.insertScreenplay(
            ScreenplayEntity(
                title = title.ifBlank { "Untitled Screenplay" },
                credit = credit.ifBlank { "Written by" },
                author = author,
                draftDate = draftDate,
                contactInfo = contactInfo,
                synopsis = synopsis,
                createdAt = now,
                updatedAt = now
            )
        )
        dao.insertElements(
            listOf(
                ScriptElementEntity(
                    screenplayId = id,
                    position = 0,
                    type = ElementType.SCENE_HEADING,
                    text = "INT. ",
                    sceneColorHex = 0xFF4F6D7A
                ),
                ScriptElementEntity(
                    screenplayId = id,
                    position = 1,
                    type = ElementType.ACTION,
                    text = ""
                )
            )
        )
        return id
    }

    suspend fun updateScreenplayMetadata(screenplay: ScreenplayEntity) {
        dao.updateScreenplay(screenplay.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteScreenplay(id: Long) {
        dao.deleteScreenplay(id)
    }

    suspend fun duplicateScreenplay(id: Long): Long? {
        val original = dao.getScreenplay(id) ?: return null
        val elements = dao.getElements(id)
        val now = System.currentTimeMillis()
        val newId = dao.insertScreenplay(
            original.copy(
                id = 0,
                title = "${original.title} (Copy)",
                createdAt = now,
                updatedAt = now
            )
        )
        dao.insertElements(
            elements.mapIndexed { idx, el ->
                el.copy(id = 0, screenplayId = newId, position = idx)
            }
        )
        return newId
    }

    suspend fun saveElements(screenplayId: Long, elements: List<ScriptElementEntity>) {
        dao.replaceElements(screenplayId, elements)
    }

    suspend fun updateSingleElement(element: ScriptElementEntity) {
        dao.updateElement(element)
        dao.touchScreenplay(element.screenplayId)
    }

    suspend fun reorderScene(screenplayId: Long, fromSceneIndex: Int, toSceneIndex: Int) {
        val current = dao.getElements(screenplayId)
        val reordered = ScriptAnalyzer.reorderScene(current, fromSceneIndex, toSceneIndex)
        if (reordered != current) {
            dao.replaceElements(screenplayId, reordered)
        }
    }

    suspend fun appendNewScene(
        screenplayId: Long,
        heading: String,
        summary: String = "",
        colorHex: Long? = 0xFF4F6D7A
    ) {
        val current = dao.getElements(screenplayId)
        val nextPos = current.size
        val newHeading = ScriptElementEntity(
            screenplayId = screenplayId,
            position = nextPos,
            type = ElementType.SCENE_HEADING,
            text = heading.uppercase(),
            sceneColorHex = colorHex,
            sceneSummary = summary
        )
        val newAction = ScriptElementEntity(
            screenplayId = screenplayId,
            position = nextPos + 1,
            type = ElementType.ACTION,
            text = ""
        )
        dao.insertElements(listOf(newHeading, newAction))
        dao.touchScreenplay(screenplayId)
    }

    suspend fun exportBackupJson(screenplayId: Long): String? {
        val screenplay = dao.getScreenplay(screenplayId) ?: return null
        val elements = dao.getElements(screenplayId)
        return ScreenplayBackupSerializer.toJson(screenplay, elements)
    }

    suspend fun importBackupJson(rawJson: String): Long {
        val dto = ScreenplayBackupSerializer.fromJson(rawJson)
        val now = System.currentTimeMillis()
        val id = dao.insertScreenplay(
            ScreenplayEntity(
                title = dto.title.ifBlank { "Imported Screenplay" },
                credit = dto.credit,
                author = dto.author,
                draftDate = dto.draftDate,
                contactInfo = dto.contactInfo,
                synopsis = dto.synopsis,
                createdAt = now,
                updatedAt = now
            )
        )
        val elements = if (dto.elements.isEmpty()) {
            listOf(
                ScriptElementEntity(
                    screenplayId = id,
                    position = 0,
                    type = ElementType.SCENE_HEADING,
                    text = "INT. "
                )
            )
        } else {
            dto.elements.mapIndexed { idx, el ->
                ScriptElementEntity(
                    screenplayId = id,
                    position = idx,
                    type = el.type,
                    text = el.text,
                    sceneColorHex = el.sceneColorHex,
                    sceneSummary = el.sceneSummary
                )
            }
        }
        dao.insertElements(elements)
        return id
    }

    /**
     * Seeds a short sample screenplay on very first launch so users can immediately
     * experience the editor, index cards, breakdown, and PDF export offline.
     */
    suspend fun seedSampleIfEmpty() {
        if (dao.countScreenplays() > 0) return
        val now = System.currentTimeMillis()
        val id = dao.insertScreenplay(
            ScreenplayEntity(
                title = "NIGHT SHIFT AT STATION 4",
                credit = "Written by",
                author = "Your Name",
                draftDate = "First Draft",
                contactInfo = "Offline Studio Draft",
                synopsis = "A lone radio operator intercepts a signal from a decommissioned weather outpost.",
                createdAt = now,
                updatedAt = now
            )
        )
        val sampleElements = listOf(
            ScriptElementEntity(
                screenplayId = id,
                position = 0,
                type = ElementType.SCENE_HEADING,
                text = "INT. RADIO TOWER - NIGHT",
                sceneColorHex = 0xFF3D5A80,
                sceneSummary = "Maya catches an impossible distress ping on frequency 144.8."
            ),
            ScriptElementEntity(
                screenplayId = id,
                position = 1,
                type = ElementType.ACTION,
                text = "Rain lashes against the curved glass. Rows of analog meters glow amber in the dark. MAYA (30s), headset crooked, sips cold coffee."
            ),
            ScriptElementEntity(
                screenplayId = id,
                position = 2,
                type = ElementType.ACTION,
                text = "A sharp BEEP cuts through the static. An old green oscilloscope spikes."
            ),
            ScriptElementEntity(
                screenplayId = id,
                position = 3,
                type = ElementType.CHARACTER,
                text = "MAYA"
            ),
            ScriptElementEntity(
                screenplayId = id,
                position = 4,
                type = ElementType.PARENTHETICAL,
                text = "(leaning into the mic)"
            ),
            ScriptElementEntity(
                screenplayId = id,
                position = 5,
                type = ElementType.DIALOGUE,
                text = "Station Four here. Whoever is on one-four-four point eight, this channel was retired five years ago. Come in."
            ),
            ScriptElementEntity(
                screenplayId = id,
                position = 6,
                type = ElementType.CHARACTER,
                text = "VOICE (O.S.)"
            ),
            ScriptElementEntity(
                screenplayId = id,
                position = 7,
                type = ElementType.DIALOGUE,
                text = "Maya... don't shut the relay down. We're still up here."
            ),
            ScriptElementEntity(
                screenplayId = id,
                position = 8,
                type = ElementType.TRANSITION,
                text = "CUT TO:"
            ),
            ScriptElementEntity(
                screenplayId = id,
                position = 9,
                type = ElementType.SCENE_HEADING,
                text = "EXT. RIDGE ACCESS ROAD - NIGHT",
                sceneColorHex = 0xFF2A9D8F,
                sceneSummary = "Maya drives her utility truck up the flooded mountain road."
            ),
            ScriptElementEntity(
                screenplayId = id,
                position = 10,
                type = ElementType.ACTION,
                text = "Headlights slice through thick fog. A battered pickup splashes through runoff, climbing toward the silhouette of the old radar dome."
            ),
            ScriptElementEntity(
                screenplayId = id,
                position = 11,
                type = ElementType.CHARACTER,
                text = "MAYA"
            ),
            ScriptElementEntity(
                screenplayId = id,
                position = 12,
                type = ElementType.DIALOGUE,
                text = "Hold on. I'm ten minutes out."
            )
        )
        dao.insertElements(sampleElements)
    }
}
