package com.scriptpad.app.data.backup

import com.scriptpad.app.data.local.ScreenplayEntity
import com.scriptpad.app.data.local.ScriptElementEntity
import com.scriptpad.app.data.model.ElementType
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class ScreenplayBackupDto(
    val formatVersion: Int = 1,
    val title: String,
    val credit: String = "Written by",
    val author: String = "",
    val draftDate: String = "",
    val contactInfo: String = "",
    val synopsis: String = "",
    val elements: List<ScriptElementBackupDto> = emptyList()
)

@Serializable
data class ScriptElementBackupDto(
    val type: ElementType,
    val text: String = "",
    val sceneColorHex: Long? = null,
    val sceneSummary: String = ""
)

object ScreenplayBackupSerializer {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun toJson(screenplay: ScreenplayEntity, elements: List<ScriptElementEntity>): String {
        val dto = ScreenplayBackupDto(
            title = screenplay.title,
            credit = screenplay.credit,
            author = screenplay.author,
            draftDate = screenplay.draftDate,
            contactInfo = screenplay.contactInfo,
            synopsis = screenplay.synopsis,
            elements = elements.sortedBy { it.position }.map { el ->
                ScriptElementBackupDto(
                    type = el.type,
                    text = el.text,
                    sceneColorHex = el.sceneColorHex,
                    sceneSummary = el.sceneSummary
                )
            }
        )
        return json.encodeToString(dto)
    }

    fun fromJson(rawJson: String): ScreenplayBackupDto {
        return json.decodeFromString<ScreenplayBackupDto>(rawJson)
    }
}
