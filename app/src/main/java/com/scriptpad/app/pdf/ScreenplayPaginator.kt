package com.scriptpad.app.pdf

import com.scriptpad.app.data.local.ScreenplayEntity
import com.scriptpad.app.data.local.ScriptElementEntity
import com.scriptpad.app.data.model.ElementType

/**
 * Pure-Kotlin Hollywood / WGA standard screenplay pagination engine.
 *
 * Measurements (US Letter, 72 pt = 1 inch, 12pt Courier = 10 chars/in, 6 lines/in):
 * - Page size: 612 x 792 pt (8.5" x 11")
 * - Top/Bottom margins: 1.0" (72 pt) -> 54 lines per page
 * - Scene Heading / Action / Shot: left 1.5" (108 pt), width 6.0" (60 chars)
 * - Character: left 3.7" (266.4 pt), width 3.8" (38 chars)
 * - Parenthetical: left 3.1" (223.2 pt), width 2.5" (25 chars)
 * - Dialogue: left 2.5" (180 pt), width 3.5" (35 chars)
 * - Transition: right-aligned to 7.5" (540 pt)
 */
object ScreenplayPaginator {
    const val PAGE_WIDTH_PT = 612
    const val PAGE_HEIGHT_PT = 792
    const val MARGIN_TOP_PT = 72f
    const val MARGIN_BOTTOM_PT = 72f
    const val LINE_HEIGHT_PT = 12f
    const val FONT_SIZE_PT = 12f
    const val LINES_PER_PAGE = 54

    const val PAGE_NUMBER_RIGHT_X = 540f   // 7.5"
    const val PAGE_NUMBER_Y = 36f          // 0.5"

    const val LEFT_ACTION_X = 108f         // 1.5"
    const val RIGHT_EDGE_X = 540f          // 7.5"
    const val LEFT_DIALOGUE_X = 180f       // 2.5"
    const val LEFT_PAREN_X = 223.2f        // 3.1"
    const val LEFT_CHARACTER_X = 266.4f    // 3.7"

    const val MAX_CHARS_ACTION = 60
    const val MAX_CHARS_CHARACTER = 38
    const val MAX_CHARS_PAREN = 25
    const val MAX_CHARS_DIALOGUE = 35
    const val MAX_CHARS_TRANSITION = 24

    enum class LineAlignment {
        LEFT,
        RIGHT,
        CENTER
    }

    data class RenderedLine(
        val text: String,
        val lineIndex: Int, // 0..53 within body area
        val xPt: Float,
        val alignment: LineAlignment = LineAlignment.LEFT,
        val isBold: Boolean = false
    )

    data class ScriptPage(
        val pageNumber: Int, // 1-based script page number (page 1 hides number in header)
        val lines: List<RenderedLine>
    )

    data class TitlePageData(
        val title: String,
        val credit: String,
        val author: String,
        val draftDate: String,
        val contactInfo: String
    )

    data class PaginatedScreenplay(
        val titlePage: TitlePageData?,
        val pages: List<ScriptPage>
    )

    fun paginate(
        screenplay: ScreenplayEntity,
        elements: List<ScriptElementEntity>,
        includeTitlePage: Boolean = true
    ): PaginatedScreenplay {
        val titlePage = if (includeTitlePage && (screenplay.title.isNotBlank() || screenplay.author.isNotBlank())) {
            TitlePageData(
                title = screenplay.title.uppercase(),
                credit = screenplay.credit.ifBlank { "Written by" },
                author = screenplay.author,
                draftDate = screenplay.draftDate,
                contactInfo = screenplay.contactInfo
            )
        } else null

        val nonEmpty = elements.filter { it.text.isNotBlank() }
        if (nonEmpty.isEmpty()) {
            return PaginatedScreenplay(
                titlePage = titlePage,
                pages = listOf(ScriptPage(pageNumber = 1, lines = emptyList()))
            )
        }

        val pages = mutableListOf<ScriptPage>()
        var currentLines = mutableListOf<RenderedLine>()
        var cursorLine = 0
        var lastCharacterCue: String? = null

        fun finishCurrentPage() {
            pages.add(ScriptPage(pageNumber = pages.size + 1, lines = currentLines))
            currentLines = mutableListOf()
            cursorLine = 0
        }

        var idx = 0
        while (idx < nonEmpty.size) {
            val el = nonEmpty[idx]
            val preparedText = prepareElementText(el)
            val wrapped = wrapText(preparedText, maxCharsFor(el.type))
            val blankBefore = if (cursorLine == 0) 0 else blankLinesBefore(el.type)

            when (el.type) {
                ElementType.SCENE_HEADING -> {
                    // Prevent orphaned Scene Heading: ensure heading + at least 2 lines of next element fit
                    val nextPeekLines = nonEmpty.getOrNull(idx + 1)?.let { nextEl ->
                        val nextWrapped = wrapText(prepareElementText(nextEl), maxCharsFor(nextEl.type))
                        blankLinesBefore(nextEl.type) + nextWrapped.size.coerceAtMost(2)
                    } ?: 0

                    val needed = blankBefore + wrapped.size + nextPeekLines
                    if (cursorLine > 0 && cursorLine + needed > LINES_PER_PAGE) {
                        finishCurrentPage()
                    }
                    val actualBlank = if (cursorLine == 0) 0 else blankLinesBefore(el.type)
                    cursorLine += actualBlank
                    for (line in wrapped) {
                        if (cursorLine >= LINES_PER_PAGE) finishCurrentPage()
                        currentLines.add(
                            RenderedLine(
                                text = line,
                                lineIndex = cursorLine++,
                                xPt = LEFT_ACTION_X,
                                isBold = true
                            )
                        )
                    }
                    lastCharacterCue = null
                }

                ElementType.CHARACTER -> {
                    // Prevent orphaned Character cue: keep with following parenthetical/dialogue
                    val lookaheadLines = calculateCharacterBlockMinLines(nonEmpty, idx)
                    val needed = blankBefore + wrapped.size + lookaheadLines
                    if (cursorLine > 0 && cursorLine + needed > LINES_PER_PAGE) {
                        finishCurrentPage()
                    }
                    val actualBlank = if (cursorLine == 0) 0 else blankLinesBefore(el.type)
                    cursorLine += actualBlank
                    for (line in wrapped) {
                        if (cursorLine >= LINES_PER_PAGE) finishCurrentPage()
                        currentLines.add(
                            RenderedLine(
                                text = line,
                                lineIndex = cursorLine++,
                                xPt = LEFT_CHARACTER_X
                            )
                        )
                    }
                    lastCharacterCue = baseCharacterCue(preparedText)
                }

                ElementType.PARENTHETICAL -> {
                    val nextDialogueExists = nonEmpty.getOrNull(idx + 1)?.type == ElementType.DIALOGUE
                    val needed = wrapped.size + if (nextDialogueExists) 1 else 0
                    if (cursorLine > 0 && cursorLine + needed > LINES_PER_PAGE) {
                        // Emit (MORE) / (CONT'D) if we're mid-dialogue
                        if (lastCharacterCue != null && cursorLine < LINES_PER_PAGE) {
                            currentLines.add(
                                RenderedLine(
                                    text = "(MORE)",
                                    lineIndex = cursorLine,
                                    xPt = LEFT_CHARACTER_X
                                )
                            )
                        }
                        finishCurrentPage()
                        if (lastCharacterCue != null) {
                            currentLines.add(
                                RenderedLine(
                                    text = "$lastCharacterCue (CONT'D)",
                                    lineIndex = cursorLine++,
                                    xPt = LEFT_CHARACTER_X
                                )
                            )
                        }
                    }
                    for (line in wrapped) {
                        if (cursorLine >= LINES_PER_PAGE) finishCurrentPage()
                        currentLines.add(
                            RenderedLine(
                                text = line,
                                lineIndex = cursorLine++,
                                xPt = LEFT_PAREN_X
                            )
                        )
                    }
                }

                ElementType.DIALOGUE -> {
                    var lineIdx = 0
                    while (lineIdx < wrapped.size) {
                        val remaining = wrapped.size - lineIdx
                        val spaceLeft = LINES_PER_PAGE - cursorLine
                        if (remaining <= spaceLeft) {
                            // Fits completely on current page
                            while (lineIdx < wrapped.size) {
                                currentLines.add(
                                    RenderedLine(
                                        text = wrapped[lineIdx++],
                                        lineIndex = cursorLine++,
                                        xPt = LEFT_DIALOGUE_X
                                    )
                                )
                            }
                        } else {
                            // Need to split dialogue across page break with (MORE) and (CONT'D)
                            // Reserve 1 line at bottom for (MORE) if we can put at least 1 dialogue line here
                            if (spaceLeft >= 2) {
                                val linesToFit = spaceLeft - 1
                                repeat(linesToFit) {
                                    currentLines.add(
                                        RenderedLine(
                                            text = wrapped[lineIdx++],
                                            lineIndex = cursorLine++,
                                            xPt = LEFT_DIALOGUE_X
                                        )
                                    )
                                }
                                currentLines.add(
                                    RenderedLine(
                                        text = "(MORE)",
                                        lineIndex = cursorLine,
                                        xPt = LEFT_CHARACTER_X
                                    )
                                )
                                finishCurrentPage()
                                if (lastCharacterCue != null) {
                                    currentLines.add(
                                        RenderedLine(
                                            text = "$lastCharacterCue (CONT'D)",
                                            lineIndex = cursorLine++,
                                            xPt = LEFT_CHARACTER_X
                                        )
                                    )
                                }
                            } else {
                                finishCurrentPage()
                                if (lastCharacterCue != null) {
                                    currentLines.add(
                                        RenderedLine(
                                            text = "$lastCharacterCue (CONT'D)",
                                            lineIndex = cursorLine++,
                                            xPt = LEFT_CHARACTER_X
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                ElementType.TRANSITION -> {
                    val needed = blankBefore + wrapped.size
                    if (cursorLine > 0 && cursorLine + needed > LINES_PER_PAGE) {
                        finishCurrentPage()
                    }
                    val actualBlank = if (cursorLine == 0) 0 else blankLinesBefore(el.type)
                    cursorLine += actualBlank
                    for (line in wrapped) {
                        if (cursorLine >= LINES_PER_PAGE) finishCurrentPage()
                        currentLines.add(
                            RenderedLine(
                                text = line,
                                lineIndex = cursorLine++,
                                xPt = RIGHT_EDGE_X,
                                alignment = LineAlignment.RIGHT
                            )
                        )
                    }
                    lastCharacterCue = null
                }

                ElementType.ACTION, ElementType.SHOT -> {
                    val isBold = el.type == ElementType.SHOT
                    if (cursorLine > 0 && cursorLine + blankBefore + 1 > LINES_PER_PAGE) {
                        finishCurrentPage()
                    }
                    val actualBlank = if (cursorLine == 0) 0 else blankLinesBefore(el.type)
                    cursorLine += actualBlank
                    for (line in wrapped) {
                        if (cursorLine >= LINES_PER_PAGE) {
                            finishCurrentPage()
                        }
                        currentLines.add(
                            RenderedLine(
                                text = line,
                                lineIndex = cursorLine++,
                                xPt = LEFT_ACTION_X,
                                isBold = isBold
                            )
                        )
                    }
                    lastCharacterCue = null
                }
            }
            idx++
        }

        if (currentLines.isNotEmpty() || pages.isEmpty()) {
            finishCurrentPage()
        }

        return PaginatedScreenplay(
            titlePage = titlePage,
            pages = pages
        )
    }

    private fun calculateCharacterBlockMinLines(
        elements: List<ScriptElementEntity>,
        charIndex: Int
    ): Int {
        var extra = 0
        val next = elements.getOrNull(charIndex + 1) ?: return 0
        if (next.type == ElementType.PARENTHETICAL) {
            extra += wrapText(prepareElementText(next), MAX_CHARS_PAREN).size
            val afterParen = elements.getOrNull(charIndex + 2)
            if (afterParen?.type == ElementType.DIALOGUE) {
                extra += 1
            }
        } else if (next.type == ElementType.DIALOGUE) {
            extra += 1
        }
        return extra
    }

    private fun prepareElementText(el: ScriptElementEntity): String {
        val trimmed = el.text.trim()
        return when (el.type) {
            ElementType.SCENE_HEADING,
            ElementType.CHARACTER,
            ElementType.TRANSITION,
            ElementType.SHOT -> trimmed.uppercase()

            ElementType.PARENTHETICAL -> {
                val withOpen = if (trimmed.startsWith("(")) trimmed else "($trimmed"
                if (withOpen.endsWith(")")) withOpen else "$withOpen)"
            }

            ElementType.ACTION, ElementType.DIALOGUE -> trimmed
        }
    }

    private fun baseCharacterCue(upperCue: String): String {
        return upperCue
            .replace(Regex("\\s*\\(CONT'?D\\)\\s*$"), "")
            .trim()
    }

    private fun maxCharsFor(type: ElementType): Int = when (type) {
        ElementType.SCENE_HEADING, ElementType.ACTION, ElementType.SHOT -> MAX_CHARS_ACTION
        ElementType.CHARACTER -> MAX_CHARS_CHARACTER
        ElementType.PARENTHETICAL -> MAX_CHARS_PAREN
        ElementType.DIALOGUE -> MAX_CHARS_DIALOGUE
        ElementType.TRANSITION -> MAX_CHARS_TRANSITION
    }

    private fun blankLinesBefore(type: ElementType): Int = when (type) {
        ElementType.SCENE_HEADING -> 2
        ElementType.DIALOGUE, ElementType.PARENTHETICAL -> 0
        else -> 1
    }

    /**
     * Word-wraps text cleanly to [maxChars] columns (Courier 12pt monospace).
     */
    fun wrapText(text: String, maxChars: Int): List<String> {
        if (text.isEmpty()) return listOf("")
        val result = mutableListOf<String>()
        val paragraphs = text.split('\n')
        for (paragraph in paragraphs) {
            if (paragraph.isBlank()) {
                result.add("")
                continue
            }
            val words = paragraph.trim().split(Regex("\\s+"))
            var current = StringBuilder()
            for (word in words) {
                if (word.length > maxChars) {
                    if (current.isNotEmpty()) {
                        result.add(current.toString())
                        current = StringBuilder()
                    }
                    var start = 0
                    while (start < word.length) {
                        val end = (start + maxChars).coerceAtMost(word.length)
                        result.add(word.substring(start, end))
                        start = end
                    }
                    continue
                }
                if (current.isEmpty()) {
                    current.append(word)
                } else if (current.length + 1 + word.length <= maxChars) {
                    current.append(' ').append(word)
                } else {
                    result.add(current.toString())
                    current = StringBuilder(word)
                }
            }
            if (current.isNotEmpty()) {
                result.add(current.toString())
            }
        }
        return result.ifEmpty { listOf("") }
    }
}
