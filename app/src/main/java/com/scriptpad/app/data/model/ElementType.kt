package com.scriptpad.app.data.model

import kotlinx.serialization.Serializable

/**
 * Standard screenplay block types modeled after Celtx / Final Draft.
 */
@Serializable
enum class ElementType(
    val displayName: String,
    val shortLabel: String,
    val placeholder: String,
    val isAllCaps: Boolean
) {
    SCENE_HEADING(
        displayName = "Scene Heading",
        shortLabel = "Scene",
        placeholder = "INT. LOCATION - DAY",
        isAllCaps = true
    ),
    ACTION(
        displayName = "Action",
        shortLabel = "Action",
        placeholder = "Describe the action...",
        isAllCaps = false
    ),
    CHARACTER(
        displayName = "Character",
        shortLabel = "Char",
        placeholder = "CHARACTER NAME",
        isAllCaps = true
    ),
    DIALOGUE(
        displayName = "Dialogue",
        shortLabel = "Dial",
        placeholder = "Spoken dialogue...",
        isAllCaps = false
    ),
    PARENTHETICAL(
        displayName = "Parenthetical",
        shortLabel = "Paren",
        placeholder = "(beat)",
        isAllCaps = false
    ),
    TRANSITION(
        displayName = "Transition",
        shortLabel = "Trans",
        placeholder = "CUT TO:",
        isAllCaps = true
    ),
    SHOT(
        displayName = "Shot",
        shortLabel = "Shot",
        placeholder = "CLOSE ON...",
        isAllCaps = true
    );

    /**
     * Standard screenwriting flow when pressing Enter / Next Block.
     */
    fun nextOnEnter(): ElementType = when (this) {
        SCENE_HEADING -> ACTION
        ACTION -> ACTION
        CHARACTER -> DIALOGUE
        PARENTHETICAL -> DIALOGUE
        DIALOGUE -> ACTION
        TRANSITION -> SCENE_HEADING
        SHOT -> ACTION
    }

    /**
     * Standard screenwriting flow when pressing Tab / Cycle Type.
     */
    fun nextOnTab(): ElementType = when (this) {
        SCENE_HEADING -> ACTION
        ACTION -> CHARACTER
        CHARACTER -> PARENTHETICAL
        PARENTHETICAL -> DIALOGUE
        DIALOGUE -> CHARACTER
        TRANSITION -> SCENE_HEADING
        SHOT -> ACTION
    }
}
