package com.scriptpad.app.pdf

import com.scriptpad.app.data.local.ScreenplayEntity
import com.scriptpad.app.data.local.ScriptElementEntity
import com.scriptpad.app.data.model.ElementType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenplayPaginatorTest {

    private fun sampleScreenplay() = ScreenplayEntity(
        id = 1L,
        title = "The Last Signal",
        credit = "Written by",
        author = "Alex Rivera",
        draftDate = "First Draft",
        contactInfo = "alex@example.com"
    )

    @Test
    fun `paginate produces title page and standard Hollywood column coordinates`() {
        val elements = listOf(
            ScriptElementEntity(1, 1, 0, ElementType.SCENE_HEADING, "int. radio tower - night"),
            ScriptElementEntity(2, 1, 1, ElementType.ACTION, "Rain lashes the glass."),
            ScriptElementEntity(3, 1, 2, ElementType.CHARACTER, "maya"),
            ScriptElementEntity(4, 1, 3, ElementType.PARENTHETICAL, "whispering"),
            ScriptElementEntity(5, 1, 4, ElementType.DIALOGUE, "Are you still out there?"),
            ScriptElementEntity(6, 1, 5, ElementType.TRANSITION, "cut to:")
        )

        val result = ScreenplayPaginator.paginate(sampleScreenplay(), elements, includeTitlePage = true)

        assertNotNull(result.titlePage)
        assertEquals("THE LAST SIGNAL", result.titlePage?.title)
        assertEquals(1, result.pages.size)

        val lines = result.pages.first().lines
        val heading = lines.first { it.text == "INT. RADIO TOWER - NIGHT" }
        assertEquals(ScreenplayPaginator.LEFT_ACTION_X, heading.xPt, 0.01f)
        assertTrue(heading.isBold)

        val character = lines.first { it.text == "MAYA" }
        assertEquals(ScreenplayPaginator.LEFT_CHARACTER_X, character.xPt, 0.01f)

        val paren = lines.first { it.text == "(whispering)" }
        assertEquals(ScreenplayPaginator.LEFT_PAREN_X, paren.xPt, 0.01f)

        val dialogue = lines.first { it.text == "Are you still out there?" }
        assertEquals(ScreenplayPaginator.LEFT_DIALOGUE_X, dialogue.xPt, 0.01f)

        val transition = lines.first { it.text == "CUT TO:" }
        assertEquals(ScreenplayPaginator.RIGHT_EDGE_X, transition.xPt, 0.01f)
        assertEquals(ScreenplayPaginator.LineAlignment.RIGHT, transition.alignment)
    }

    @Test
    fun `long dialogue across page break emits MORE and CONT'D`() {
        val elements = mutableListOf<ScriptElementEntity>()
        elements.add(ScriptElementEntity(1, 1, 0, ElementType.SCENE_HEADING, "INT. COURTROOM - DAY"))
        // 20 short single-line actions -> 1 + 20*2 = 41 lines on page 1
        for (i in 1..20) {
            elements.add(
                ScriptElementEntity(
                    id = (i + 1).toLong(),
                    screenplayId = 1,
                    position = i,
                    type = ElementType.ACTION,
                    text = "Action beat $i."
                )
            )
        }
        // Now add a character + long monologue that starts on page 1 and must split to page 2
        elements.add(ScriptElementEntity(100, 1, 21, ElementType.CHARACTER, "ELENA"))
        val longSpeech = (1..18).joinToString(" ") {
            "Sentence $it continues the courtroom argument with clear dramatic pacing."
        }
        elements.add(ScriptElementEntity(101, 1, 22, ElementType.DIALOGUE, longSpeech))

        val result = ScreenplayPaginator.paginate(sampleScreenplay(), elements, includeTitlePage = false)

        assertTrue("Expected at least 2 pages", result.pages.size >= 2)
        val page1Texts = result.pages[0].lines.map { it.text }
        val page2Texts = result.pages[1].lines.map { it.text }

        assertEquals("(MORE)", page1Texts.last())
        assertEquals("ELENA (CONT'D)", page2Texts.first())
    }

    @Test
    fun `scene heading is never orphaned at bottom of page`() {
        val elements = mutableListOf<ScriptElementEntity>()
        elements.add(ScriptElementEntity(1, 1, 0, ElementType.SCENE_HEADING, "INT. LAB - DAY"))
        // Push cursor near line 52
        for (i in 1..25) {
            elements.add(
                ScriptElementEntity(
                    id = (i + 1).toLong(),
                    screenplayId = 1,
                    position = i,
                    type = ElementType.ACTION,
                    text = "Line $i of action."
                )
            )
        }
        elements.add(ScriptElementEntity(200, 1, 26, ElementType.SCENE_HEADING, "EXT. ROOFTOP - NIGHT"))
        elements.add(ScriptElementEntity(201, 1, 27, ElementType.ACTION, "Wind howls across the concrete ledge."))

        val result = ScreenplayPaginator.paginate(sampleScreenplay(), elements, includeTitlePage = false)

        assertTrue(result.pages.size >= 2)
        val page1Last = result.pages[0].lines.last().text
        assertTrue(
            "Scene heading must not be the last line of page 1",
            page1Last != "EXT. ROOFTOP - NIGHT"
        )
        assertEquals("EXT. ROOFTOP - NIGHT", result.pages[1].lines.first().text)
    }

    @Test
    fun `wrapText respects maxChars per line`() {
        val wrapped = ScreenplayPaginator.wrapText(
            "This is a sample dialogue line that should wrap cleanly within thirty five characters.",
            35
        )
        assertTrue(wrapped.all { it.length <= 35 })
        assertTrue(wrapped.size >= 3)
    }
}
