package com.scriptpad.app.ui.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardTab
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptpad.app.data.local.ScriptElementEntity
import com.scriptpad.app.data.model.ElementType

@Composable
fun ScriptEditorTab(
    state: WorkspaceUiState,
    onFocusBlock: (Int) -> Unit,
    onBlockTextChanged: (Int, String) -> Unit,
    onChangeBlockType: (Int, ElementType) -> Unit,
    onCycleType: () -> Unit,
    onInsertNextBlock: () -> Unit,
    onDeleteBlock: (Int) -> Unit,
    onApplySuggestion: (String) -> Unit,
    onConsumeScroll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()

    LaunchedEffect(state.scrollToIndex) {
        val target = state.scrollToIndex
        if (target != null && target in state.elements.indices) {
            listState.animateScrollToItem(target)
            onConsumeScroll()
        }
    }

    val activeElement = state.elements.getOrNull(state.focusedIndex)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        // Paper-like script canvas
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            itemsIndexed(
                items = state.elements,
                key = { index, item -> if (item.id != 0L) item.id else -(index + 10000L) }
            ) { index, element ->
                val isFocused = index == state.focusedIndex
                val sceneNumber = if (element.type == ElementType.SCENE_HEADING) {
                    state.breakdown.scenes.firstOrNull { it.startIndex == index }?.sceneNumber
                } else null

                ScriptBlockRow(
                    element = element,
                    sceneNumber = sceneNumber,
                    isFocused = isFocused,
                    focusRequestCounter = if (isFocused) state.focusRequestCounter else 0,
                    onFocus = { onFocusBlock(index) },
                    onTextChanged = { onBlockTextChanged(index, it) }
                )
            }

            item {
                Spacer(modifier = Modifier.height(72.dp))
            }
        }

        // Sticky Keyboard Accessory Toolbar (Celtx-style mobile formatting bar)
        ScreenplayAccessoryBar(
            activeType = activeElement?.type ?: ElementType.ACTION,
            suggestions = state.autocompleteSuggestions,
            canDelete = state.elements.size > 1 || (activeElement?.text?.isNotEmpty() == true),
            onSelectType = { newType ->
                if (state.focusedIndex in state.elements.indices) {
                    onChangeBlockType(state.focusedIndex, newType)
                }
            },
            onApplySuggestion = onApplySuggestion,
            onCycleType = onCycleType,
            onInsertNext = onInsertNextBlock,
            onDeleteFocused = {
                if (state.focusedIndex in state.elements.indices) {
                    onDeleteBlock(state.focusedIndex)
                }
            }
        )
    }
}

@Composable
private fun ScriptBlockRow(
    element: ScriptElementEntity,
    sceneNumber: Int?,
    isFocused: Boolean,
    focusRequestCounter: Int,
    onFocus: () -> Unit,
    onTextChanged: (String) -> Unit
) {
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(focusRequestCounter) {
        if (focusRequestCounter > 0 && isFocused) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    // Mobile-adapted proportional screenplay indents (preserve visual hierarchy on narrow screens)
    val (startPad, endPad, topPad) = when (element.type) {
        ElementType.SCENE_HEADING -> Triple(8.dp, 8.dp, 14.dp)
        ElementType.ACTION -> Triple(8.dp, 8.dp, 6.dp)
        ElementType.CHARACTER -> Triple(84.dp, 16.dp, 10.dp)
        ElementType.PARENTHETICAL -> Triple(64.dp, 48.dp, 0.dp)
        ElementType.DIALOGUE -> Triple(44.dp, 36.dp, 0.dp)
        ElementType.TRANSITION -> Triple(96.dp, 8.dp, 10.dp)
        ElementType.SHOT -> Triple(8.dp, 8.dp, 10.dp)
    }

    val textStyle = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = when (element.type) {
            ElementType.SCENE_HEADING -> 14.5.sp
            ElementType.PARENTHETICAL -> 13.5.sp
            else -> 14.sp
        },
        lineHeight = 20.sp,
        fontWeight = when (element.type) {
            ElementType.SCENE_HEADING, ElementType.SHOT -> FontWeight.Bold
            ElementType.CHARACTER, ElementType.TRANSITION -> FontWeight.SemiBold
            else -> FontWeight.Normal
        },
        fontStyle = if (element.type == ElementType.PARENTHETICAL) FontStyle.Italic else FontStyle.Normal,
        textAlign = if (element.type == ElementType.TRANSITION) TextAlign.End else TextAlign.Start,
        color = MaterialTheme.colorScheme.onSurface
    )

    val containerBg = if (isFocused) {
        MaterialTheme.colorScheme.surface
    } else if (element.type == ElementType.SCENE_HEADING) {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.background
    }

    val borderMod = if (isFocused) {
        Modifier.border(
            width = 1.dp,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
            shape = RoundedCornerShape(8.dp)
        )
    } else {
        Modifier
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topPad)
            .clip(RoundedCornerShape(8.dp))
            .background(containerBg)
            .then(borderMod)
            .clickable {
                onFocus()
                runCatching { focusRequester.requestFocus() }
            }
            .padding(start = startPad, end = endPad, top = 6.dp, bottom = 6.dp)
    ) {
        if (isFocused || sceneNumber != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (sceneNumber != null) {
                    Text(
                        text = "SCENE $sceneNumber",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                if (isFocused) {
                    Text(
                        text = element.type.displayName.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }

        Box(modifier = Modifier.fillMaxWidth()) {
            if (element.text.isEmpty()) {
                Text(
                    text = element.type.placeholder,
                    style = textStyle.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            BasicTextField(
                value = element.text,
                onValueChange = onTextChanged,
                textStyle = textStyle,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { focusState ->
                        if (focusState.isFocused) {
                            onFocus()
                        }
                    }
            )
        }
    }
}

@Composable
private fun ScreenplayAccessoryBar(
    activeType: ElementType,
    suggestions: List<String>,
    canDelete: Boolean,
    onSelectType: (ElementType) -> Unit,
    onApplySuggestion: (String) -> Unit,
    onCycleType: () -> Unit,
    onInsertNext: () -> Unit,
    onDeleteFocused: () -> Unit
) {
    Surface(
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Contextual Autocomplete strip (Characters, Scene locations/times, Transitions)
            if (suggestions.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    suggestions.forEach { suggestion ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.clickable { onApplySuggestion(suggestion) }
                        ) {
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = FontFamily.Monospace
                                ),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }

            // Element Type Quick-Switch Bar + Action Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ElementType.entries.forEach { type ->
                        val selected = type == activeType
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            modifier = Modifier.clickable { onSelectType(type) }
                        ) {
                            Text(
                                text = type.shortLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onCycleType,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardTab,
                        contentDescription = "Cycle element type",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                IconButton(
                    onClick = onInsertNext,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Insert next block",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                if (canDelete) {
                    IconButton(
                        onClick = onDeleteFocused,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete block",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}
