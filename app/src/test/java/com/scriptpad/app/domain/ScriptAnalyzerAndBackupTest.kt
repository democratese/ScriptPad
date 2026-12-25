package com.scriptpad.app.domain

import com.scriptpad.app.data.backup.ScreenplayBackupSerializer
import com.scriptpad.app.data.local.ScreenplayEntity
import com.scriptpad.app.data.local.ScriptElementEntity
import com.scriptpad.app.data.model.ElementType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptAnalyzerAndBackupTest {

    private fun sampleElements() = listOf(
        ScriptElementEntity(1, 1, 0, ElementType.SCENE_HEADING, "INT. CAFE - DAY"),
        ScriptElementEntity(2, 1, 1, ElementType.ACTION, "Steam rises from an espresso cup."),
        ScriptElementEntity(3, 1, 2, ElementType.CHARACTER, "MAYA"),
        ScriptElementEntity(4, 1, 3, ElementType.DIALOGUE, "You're late."),
        ScriptElementEntity(5, 1, 4, ElementType.SCENE_HEADING, "EXT. ALLEY - NIGHT"),
        ScriptElementEntity(6, 1, 5, ElementType.CHARACTER, "MAYA (O.S.)"),
        ScriptElementEntity(7, 1, 6, ElementType.DIALOGUE, "Over here!"),
        ScriptElementEntity(8, 1, 7, ElementType.CHARACTER, "DEV"),
        ScriptElementEntity(9, 1, 8, ElementType.DIALOGUE, "Coming!")
    )

    @Test
    fun `analyze extracts scenes characters and locations accurately`() {
        val breakdown = ScriptAnalyzer.analyze(sampleElements())

        assertEquals(2, breakdown.scenes.size)
        assertEquals(1, breakdown.interiorSceneCount)
        assertEquals(1, breakdown.exteriorSceneCount)

        assertEquals("CAFE", breakdown.scenes[0].location)
        assertEquals("DAY", breakdown.scenes[0].timeOfDay)
        assertEquals("ALLEY", breakdown.scenes[1].location)
        assertEquals("NIGHT", breakdown.scenes[1].timeOfDay)

        // MAYA and MAYA (O.S.) should normalize into one character with 2 cues across scenes 1 and 2
        val maya = breakdown.characters.first { it.name == "MAYA" }
        assertEquals(2, maya.dialogueCount)
        assertEquals(listOf(1, 2), maya.sceneNumbers)

        assertEquals(2, breakdown.locations.size)
    }

    @Test
    fun `reorderScene moves entire scene block with its children`() {
        val original = sampleElements()
        val reordered = ScriptAnalyzer.reorderScene(original, fromSceneIndex = 1, toSceneIndex = 0)

        assertEquals("EXT. ALLEY - NIGHT", reordered[0].text)
        assertEquals("MAYA (O.S.)", reordered[1].text)
        assertEquals("Coming!", reordered[4].text)
        assertEquals("INT. CAFE - DAY", reordered[5].text)
        assertEquals("You're late.", reordered[8].text)
    }

    @Test
    fun `autocomplete suggests existing characters and scene locations`() {
        val elements = sampleElements()
        val charSuggestions = ScriptAnalyzer.autocompleteSuggestions(
            activeType = ElementType.CHARACTER,
            currentText = "MA",
            allElements = elements
        )
        assertTrue(charSuggestions.contains("MAYA"))

        val locSuggestions = ScriptAnalyzer.autocompleteSuggestions(
            activeType = ElementType.SCENE_HEADING,
            currentText = "INT. CA",
            allElements = elements
        )
        assertTrue(locSuggestions.any { it.contains("CAFE") })
    }

    @Test
    fun `json backup round-trips screenplay and elements faithfully`() {
        val screenplay = ScreenplayEntity(
            id = 42,
            title = "NIGHT SHIFT",
            author = "Jordan",
            draftDate = "Draft 2",
            synopsis = "A radio thriller."
        )
        val elements = sampleElements()

        val json = ScreenplayBackupSerializer.toJson(screenplay, elements)
        val restored = ScreenplayBackupSerializer.fromJson(json)

        assertEquals("NIGHT SHIFT", restored.title)
        assertEquals("Jordan", restored.author)
        assertEquals(elements.size, restored.elements.size)
        assertEquals(ElementType.SCENE_HEADING, restored.elements[0].type)
        assertEquals("INT. CAFE - DAY", restored.elements[0].text)
    }
}
