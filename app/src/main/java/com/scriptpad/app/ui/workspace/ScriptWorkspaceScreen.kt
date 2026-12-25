package com.scriptpad.app.ui.workspace

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scriptpad.app.pdf.ScreenplayPdfExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScriptWorkspaceScreen(
    viewModel: WorkspaceViewModel,
    onNavigateBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showSceneNavigator by remember { mutableStateOf(false) }
    var showTitlePageDialog by remember { mutableStateOf(false) }
    var overflowExpanded by remember { mutableStateOf(false) }

    // Flush any debounced changes when leaving the workspace
    DisposableEffect(Unit) {
        onDispose {
            viewModel.flushPendingSave()
        }
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        val screenplay = state.screenplay
        if (uri != null && screenplay != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            ScreenplayPdfExporter.exportToStream(
                                screenplay = screenplay,
                                elements = state.elements,
                                outputStream = out,
                                includeTitlePage = true
                            )
                        } ?: error("Unable to open output stream")
                    }
                }.onSuccess { pages ->
                    viewModel.showStatusMessage("PDF exported ($pages script page${if (pages == 1) "" else "s"})")
                }.onFailure { err ->
                    viewModel.showStatusMessage("PDF export failed: ${err.localizedMessage ?: "Error"}")
                }
            }
        }
    }

    val saveBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.exportBackupJson()
                if (json != null) {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                            it.write(json)
                        }
                    }
                    viewModel.showStatusMessage("Local JSON backup saved")
                }
            }
        }
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = {
                        viewModel.flushPendingSave()
                        onNavigateBack()
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to projects"
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = state.screenplay?.title ?: "Loading...",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val saveSuffix = if (state.hasUnsavedChanges) " • Saving..." else " • Saved offline"
                        Text(
                            text = "~${state.estimatedPages} pg • ${state.breakdown.scenes.size} scenes$saveSuffix",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showSceneNavigator = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.List,
                            contentDescription = "Scene navigator"
                        )
                    }

                    IconButton(
                        onClick = {
                            val title = state.screenplay?.title ?: "Screenplay"
                            val safe = ScreenplayPdfExporter.sanitizeFilename(title)
                            savePdfLauncher.launch("$safe.pdf")
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.PictureAsPdf,
                            contentDescription = "Export PDF"
                        )
                    }

                    Box {
                        IconButton(onClick = { overflowExpanded = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(
                            expanded = overflowExpanded,
                            onDismissRequest = { overflowExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Share / Open PDF") },
                                onClick = {
                                    overflowExpanded = false
                                    val screenplay = state.screenplay ?: return@DropdownMenuItem
                                    scope.launch {
                                        runCatching {
                                            withContext(Dispatchers.IO) {
                                                ScreenplayPdfExporter.exportToShareableUri(
                                                    context = context,
                                                    screenplay = screenplay,
                                                    elements = state.elements,
                                                    includeTitlePage = true
                                                )
                                            }
                                        }.onSuccess { (uri, _) ->
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "application/pdf"
                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                putExtra(Intent.EXTRA_SUBJECT, screenplay.title)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(
                                                Intent.createChooser(shareIntent, "Share Screenplay PDF")
                                            )
                                        }.onFailure { err ->
                                            viewModel.showStatusMessage("Share failed: ${err.localizedMessage}")
                                        }
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Edit Title Page") },
                                onClick = {
                                    overflowExpanded = false
                                    showTitlePageDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Save Local Backup (.json)") },
                                onClick = {
                                    overflowExpanded = false
                                    val safe = ScreenplayPdfExporter.sanitizeFilename(
                                        state.screenplay?.title ?: "Screenplay"
                                    )
                                    saveBackupLauncher.launch("${safe}_backup.json")
                                }
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = state.activeTab == WorkspaceTab.SCRIPT,
                    onClick = { viewModel.selectTab(WorkspaceTab.SCRIPT) },
                    icon = { Icon(Icons.Default.Description, contentDescription = null) },
                    label = { Text(WorkspaceTab.SCRIPT.label) }
                )
                NavigationBarItem(
                    selected = state.activeTab == WorkspaceTab.CARDS,
                    onClick = { viewModel.selectTab(WorkspaceTab.CARDS) },
                    icon = { Icon(Icons.Default.ViewAgenda, contentDescription = null) },
                    label = { Text(WorkspaceTab.CARDS.label) }
                )
                NavigationBarItem(
                    selected = state.activeTab == WorkspaceTab.BREAKDOWN,
                    onClick = { viewModel.selectTab(WorkspaceTab.BREAKDOWN) },
                    icon = { Icon(Icons.Default.Analytics, contentDescription = null) },
                    label = { Text(WorkspaceTab.BREAKDOWN.label) }
                )
            }
        }
    ) { innerPadding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            when (state.activeTab) {
                WorkspaceTab.SCRIPT -> ScriptEditorTab(
                    state = state,
                    onFocusBlock = viewModel::focusBlock,
                    onBlockTextChanged = viewModel::onBlockTextChanged,
                    onChangeBlockType = viewModel::changeBlockType,
                    onCycleType = viewModel::cycleFocusedBlockType,
                    onInsertNextBlock = viewModel::insertNextBlockAfterFocused,
                    onDeleteBlock = viewModel::deleteBlock,
                    onApplySuggestion = viewModel::applyAutocompleteSuggestion,
                    onConsumeScroll = viewModel::consumeScrollRequest,
                    modifier = Modifier.padding(innerPadding)
                )

                WorkspaceTab.CARDS -> IndexCardsTab(
                    scenes = state.breakdown.scenes,
                    onReorderScene = viewModel::reorderScene,
                    onJumpToScene = viewModel::jumpToElementIndex,
                    onUpdateSceneCard = viewModel::updateSceneCardMeta,
                    onAddSceneCard = viewModel::addSceneCard,
                    modifier = Modifier.padding(innerPadding)
                )

                WorkspaceTab.BREAKDOWN -> BreakdownTab(
                    breakdown = state.breakdown,
                    estimatedPages = state.estimatedPages,
                    onJumpToSceneNumber = { sceneNum ->
                        val scene = state.breakdown.scenes.firstOrNull { it.sceneNumber == sceneNum }
                        if (scene != null) {
                            viewModel.jumpToElementIndex(scene.startIndex)
                        }
                    },
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }

    if (showSceneNavigator) {
        SceneNavigatorSheet(
            scenes = state.breakdown.scenes,
            onSelectScene = viewModel::jumpToElementIndex,
            onDismiss = { showSceneNavigator = false }
        )
    }

    if (showTitlePageDialog) {
        state.screenplay?.let { screenplay ->
            TitlePageDialog(
                screenplay = screenplay,
                onDismiss = { showTitlePageDialog = false },
                onSave = { title, credit, author, draftDate, contact, synopsis ->
                    viewModel.updateTitlePage(title, credit, author, draftDate, contact, synopsis)
                    showTitlePageDialog = false
                }
            )
        }
    }
}
