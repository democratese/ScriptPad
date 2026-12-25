package com.scriptpad.app.domain

import com.scriptpad.app.data.local.ScriptElementEntity
import com.scriptpad.app.data.model.ElementType
import kotlin.math.max

data class SceneBlock(
    val sceneNumber: Int,
    val headingElement: ScriptElementEntity,
    val startIndex: Int,
    val endIndexExclusive: Int,
    val intExt: String,
    val location: String,
    val timeOfDay: String,
    val characters: List<String>,
    /** Estimated length in eighths of a page (e.g., 4 = 4/8 page, 10 = 1 2/8 pages). */
    val estimatedEighths: Int
) {
    val headingText: String
        get() = headingElement.text.ifBlank { "UNTITLED SCENE $sceneNumber" }

    fun formattedLength(): String {
        val whole = estimatedEighths / 8
        val rem = estimatedEighths % 8
        return when {
            whole == 0 -> "${max(1, rem)}/8 pg"
            rem == 0 -> "$whole pg"
            else -> "$whole $rem/8 pg"
        }
    }
}

data class CharacterBreakdown(
    val name: String,
    val dialogueCount: Int,
    val sceneNumbers: List<Int>
)

data class LocationBreakdown(
    val location: String,
    val intExtTags: Set<String>,
    val sceneNumbers: List<Int>
)

data class ScriptBreakdown(
    val scenes: List<SceneBlock>,
    val characters: List<CharacterBreakdown>,
    val locations: List<LocationBreakdown>,
    val interiorSceneCount: Int,
    val exteriorSceneCount: Int
)

object ScriptAnalyzer {

    private val SCENE_PREFIXES = listOf("INT./EXT. ", "EXT./INT. ", "I/E. ", "INT. ", "EXT. ")
    private val TIME_OF_DAY_SUFFIXES = listOf(
        " - DAY",
        " - NIGHT",
        " - CONTINUOUS",
        " - LATER",
        " - MOMENTS LATER",
        " - DAWN",
        " - DUSK",
        " - MORNING",
        " - EVENING"
    )
    private val CHARACTER_EXTENSIONS = listOf(" (V.O.)", " (O.S.)", " (CONT'D)", " (O.C.)")
    private val COMMON_TRANSITIONS = listOf(
        "CUT TO:",
        "SMASH CUT TO:",
        "MATCH CUT TO:",
        "DISSOLVE TO:",
        "FADE IN:",
        "FADE OUT.",
        "FADE TO BLACK.",
        "INTERCUT:"
    )

    data class ParsedHeading(
        val intExt: String,
        val location: String,
        val timeOfDay: String
    )

    fun parseSceneHeading(raw: String): ParsedHeading {
        val upper = raw.trim().uppercase()
        if (upper.isEmpty()) return ParsedHeading("", "", "")

        val matchedPrefix = SCENE_PREFIXES.firstOrNull { upper.startsWith(it.trim()) }
        val intExt = matchedPrefix?.trim()?.removeSuffix(".") ?: ""
        val afterPrefix = if (matchedPrefix != null) {
            upper.removePrefix(matchedPrefix.trim()).trimStart('.', ' ')
        } else {
            upper
        }

        val dashIndex = afterPrefix.lastIndexOf(" - ")
        return if (dashIndex >= 0) {
            ParsedHeading(
                intExt = intExt,
                location = afterPrefix.substring(0, dashIndex).trim(),
                timeOfDay = afterPrefix.substring(dashIndex + 3).trim()
            )
        } else {
            ParsedHeading(
                intExt = intExt,
                location = afterPrefix.trim(),
                timeOfDay = ""
            )
        }
    }

    /**
     * Strips parenthetical extensions like `(V.O.)`, `(O.S.)`, `(CONT'D)` from a character cue.
     */
    fun normalizeCharacterName(raw: String): String {
        val trimmed = raw.trim().uppercase()
        val parenIdx = trimmed.indexOf('(')
        val base = if (parenIdx > 0) trimmed.substring(0, parenIdx) else trimmed
        return base.trim()
    }

    fun analyze(elements: List<ScriptElementEntity>): ScriptBreakdown {
        val scenes = mutableListOf<SceneBlock>()
        val headingIndices = elements.mapIndexedNotNull { idx, el ->
            if (el.type == ElementType.SCENE_HEADING) idx else null
        }

        headingIndices.forEachIndexed { sceneIdx, startIdx ->
            val endIdx = headingIndices.getOrElse(sceneIdx + 1) { elements.size }
            val headingEl = elements[startIdx]
            val parsed = parseSceneHeading(headingEl.text)
            val slice = elements.subList(startIdx, endIdx)

            val charsInScene = linkedSetOf<String>()
            var lineEstimate = 0
            for (el in slice) {
                if (el.type == ElementType.CHARACTER && el.text.isNotBlank()) {
                    charsInScene.add(normalizeCharacterName(el.text))
                }
                lineEstimate += estimateElementLines(el)
            }
            // 54 lines per page -> ~6.75 lines per 1/8th page
            val eighths = max(1, ((lineEstimate / 54.0) * 8.0).toInt().coerceAtLeast(1))

            scenes.add(
                SceneBlock(
                    sceneNumber = sceneIdx + 1,
                    headingElement = headingEl,
                    startIndex = startIdx,
                    endIndexExclusive = endIdx,
                    intExt = parsed.intExt,
                    location = parsed.location,
                    timeOfDay = parsed.timeOfDay,
                    characters = charsInScene.toList(),
                    estimatedEighths = eighths
                )
            )
        }

        // Character breakdown across entire script
        val charDialogues = mutableMapOf<String, Int>()
        val charScenes = mutableMapOf<String, MutableSet<Int>>()
        var currentSceneNum = 0
        for (el in elements) {
            if (el.type == ElementType.SCENE_HEADING) {
                currentSceneNum++
            } else if (el.type == ElementType.CHARACTER && el.text.isNotBlank()) {
                val name = normalizeCharacterName(el.text)
                if (name.isNotEmpty()) {
                    charDialogues[name] = (charDialogues[name] ?: 0) + 1
                    if (currentSceneNum > 0) {
                        charScenes.getOrPut(name) { linkedSetOf() }.add(currentSceneNum)
                    }
                }
            }
        }
        val characters = charDialogues.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { (name, count) ->
                CharacterBreakdown(
                    name = name,
                    dialogueCount = count,
                    sceneNumbers = charScenes[name]?.toList().orEmpty()
                )
            }

        // Location breakdown
        val locTags = mutableMapOf<String, MutableSet<String>>()
        val locScenes = mutableMapOf<String, MutableList<Int>>()
        var intCount = 0
        var extCount = 0
        for (scene in scenes) {
            if (scene.intExt.contains("INT")) intCount++
            if (scene.intExt.contains("EXT")) extCount++
            if (scene.location.isNotBlank()) {
                if (scene.intExt.isNotBlank()) {
                    locTags.getOrPut(scene.location) { linkedSetOf() }.add(scene.intExt)
                }
                locScenes.getOrPut(scene.location) { mutableListOf() }.add(scene.sceneNumber)
            }
        }
        val locations = locScenes.entries
            .sortedWith(compareByDescending<Map.Entry<String, MutableList<Int>>> { it.value.size }.thenBy { it.key })
            .map { (loc, sceneNums) ->
                LocationBreakdown(
                    location = loc,
                    intExtTags = locTags[loc].orEmpty(),
                    sceneNumbers = sceneNums
                )
            }

        return ScriptBreakdown(
            scenes = scenes,
            characters = characters,
            locations = locations,
            interiorSceneCount = intCount,
            exteriorSceneCount = extCount
        )
    }

    /**
     * Reorders a scene block (its SCENE_HEADING and all elements belonging to it)
     * from [fromSceneIndex] to [toSceneIndex], keeping any preamble elements before
     * the first scene intact.
     */
    fun reorderScene(
        elements: List<ScriptElementEntity>,
        fromSceneIndex: Int,
        toSceneIndex: Int
    ): List<ScriptElementEntity> {
        val scenes = analyze(elements).scenes
        if (fromSceneIndex !in scenes.indices || toSceneIndex !in scenes.indices || fromSceneIndex == toSceneIndex) {
            return elements
        }
        val preamble = if (scenes.first().startIndex > 0) {
            elements.subList(0, scenes.first().startIndex)
        } else {
            emptyList()
        }
        val sceneSlices = scenes.map { scene ->
            elements.subList(scene.startIndex, scene.endIndexExclusive)
        }.toMutableList()

        val moved = sceneSlices.removeAt(fromSceneIndex)
        sceneSlices.add(toSceneIndex, moved)

        val rebuilt = mutableListOf<ScriptElementEntity>()
        rebuilt.addAll(preamble)
        sceneSlices.forEach { rebuilt.addAll(it) }
        return rebuilt.mapIndexed { idx, el -> el.copy(position = idx) }
    }

    /**
     * Produces contextual autocomplete suggestions for the active screenplay element.
     */
    fun autocompleteSuggestions(
        activeType: ElementType,
        currentText: String,
        allElements: List<ScriptElementEntity>
    ): List<String> {
        val upper = currentText.uppercase()
        val trimmedUpper = upper.trim()

        return when (activeType) {
            ElementType.SCENE_HEADING -> {
                val existingLocations = allElements
                    .asSequence()
                    .filter { it.type == ElementType.SCENE_HEADING && it.text.isNotBlank() }
                    .map { parseSceneHeading(it.text).location }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .toList()

                when {
                    trimmedUpper.isEmpty() -> {
                        listOf("INT. ", "EXT. ", "INT./EXT. ")
                    }
                    SCENE_PREFIXES.none { trimmedUpper.startsWith(it.trim()) } -> {
                        SCENE_PREFIXES.filter { it.startsWith(trimmedUpper) }
                            .ifEmpty { listOf("INT. $trimmedUpper", "EXT. $trimmedUpper") }
                    }
                    !upper.contains(" - ") -> {
                        val parsed = parseSceneHeading(upper)
                        val prefix = if (parsed.intExt.isNotEmpty()) "${parsed.intExt}. " else "INT. "
                        val locationMatches = existingLocations
                            .filter { loc ->
                                parsed.location.isEmpty() ||
                                    (loc.startsWith(parsed.location) && loc != parsed.location)
                            }
                            .map { "$prefix$it - " }
                        val timeSuggestions = if (parsed.location.length >= 2) {
                            TIME_OF_DAY_SUFFIXES.take(4).map { "${currentText.trimEnd()}$it" }
                        } else {
                            emptyList()
                        }
                        (locationMatches + timeSuggestions).distinct().take(6)
                    }
                    else -> {
                        val base = upper.substringBeforeLast(" - ")
                        val afterDash = upper.substringAfterLast(" - ")
                        TIME_OF_DAY_SUFFIXES
                            .map { it.removePrefix(" - ") }
                            .filter { it.startsWith(afterDash) && it != afterDash }
                            .map { "$base - $it" }
                            .take(5)
                    }
                }
            }

            ElementType.CHARACTER -> {
                val existingChars = allElements
                    .asSequence()
                    .filter { it.type == ElementType.CHARACTER && it.text.isNotBlank() }
                    .map { normalizeCharacterName(it.text) }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .toList()

                val charMatches = existingChars.filter { name ->
                    trimmedUpper.isEmpty() || (name.startsWith(trimmedUpper) && name != trimmedUpper)
                }
                val extensionMatches = if (trimmedUpper.isNotEmpty() && !trimmedUpper.contains("(")) {
                    CHARACTER_EXTENSIONS.map { "$trimmedUpper$it" }
                } else {
                    emptyList()
                }
                (charMatches + extensionMatches).distinct().take(6)
            }

            ElementType.TRANSITION -> {
                COMMON_TRANSITIONS
                    .filter { trimmedUpper.isEmpty() || (it.startsWith(trimmedUpper) && it != trimmedUpper) }
                    .take(5)
            }

            else -> emptyList()
        }
    }

    private fun estimateElementLines(el: ScriptElementEntity): Int {
        val charsPerLine = when (el.type) {
            ElementType.SCENE_HEADING, ElementType.ACTION, ElementType.SHOT -> 60
            ElementType.DIALOGUE -> 35
            ElementType.PARENTHETICAL -> 25
            ElementType.CHARACTER -> 38
            ElementType.TRANSITION -> 20
        }
        val wrappedLines = max(1, (el.text.length + charsPerLine - 1) / charsPerLine)
        val spacing = when (el.type) {
            ElementType.SCENE_HEADING -> 2
            ElementType.DIALOGUE, ElementType.PARENTHETICAL -> 0
            else -> 1
        }
        return wrappedLines + spacing
    }
}
