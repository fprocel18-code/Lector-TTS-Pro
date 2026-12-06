package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.model.AppTab
import com.example.model.AppThemeMode
import com.example.model.ReaderFontSize
import com.example.tts.SpanishVoicesCatalog
import com.example.ui.components.DialogueVoiceManagerDialog
import com.example.ui.screens.BatchSynthesizerTab
import com.example.ui.screens.EditorTab
import com.example.ui.screens.RealTimeReaderTab
import com.example.ui.screens.VoicesAndHistoryTab
import com.example.ui.theme.LectorTtsTheme
import com.example.ui.theme.LocalStudioColors
import com.example.viewmodel.MultiTtsViewModel
import kotlinx.serialization.Serializable

@Serializable
data object EditorRoute

@Serializable
data object ReaderRoute

@Serializable
data object BatchRoute

@Serializable
data object VoicesRoute

private data class NavDestinationItem(
    val tab: AppTab,
    val route: Any,
    val icon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MultiTtsApp()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiTtsApp(
    viewModel: MultiTtsViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.loadDocumentUri(uri)
        }
    }

    val createMp3Launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/mpeg")
    ) { uri ->
        viewModel.completePendingExport(uri)
    }

    val openBatchFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.setBatchOutputFolder(uri)
        }
    }

    val context = LocalContext.current
    var askedNotifPermission by rememberSaveable { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Playback works with or without visual notification permission granted.
    }

    val requestNotificationPermissionIfNeeded = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedNotifPermission) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                askedNotifPermission = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val navItems = listOf(
        NavDestinationItem(AppTab.EDITOR, EditorRoute, Icons.Default.EditNote, "nav_tab_editor"),
        NavDestinationItem(AppTab.READER, ReaderRoute, Icons.Default.Book, "nav_tab_reader"),
        NavDestinationItem(AppTab.BATCH, BatchRoute, Icons.Default.Bolt, "nav_tab_batch"),
        NavDestinationItem(AppTab.VOICES, VoicesRoute, Icons.Default.RecordVoiceOver, "nav_tab_voices")
    )

    val navigateToTab: (AppTab) -> Unit = { tab ->
        val route: Any = when (tab) {
            AppTab.EDITOR -> EditorRoute
            AppTab.READER -> ReaderRoute
            AppTab.BATCH -> BatchRoute
            AppTab.VOICES -> VoicesRoute
        }
        if (tab == AppTab.READER) {
            viewModel.openReaderTab()
        } else {
            viewModel.selectTab(tab)
        }
        navController.navigate(route) {
            launchSingleTop = true
            restoreState = true
            popUpTo(EditorRoute) {
                saveState = true
            }
        }
    }

    // Keep Navigation Compose synced when ViewModel switches tabs programmatically
    LaunchedEffect(state.activeTab) {
        val currentDest = navController.currentDestination
        val matches = when (state.activeTab) {
            AppTab.EDITOR -> currentDest?.hasRoute<EditorRoute>() == true
            AppTab.READER -> currentDest?.hasRoute<ReaderRoute>() == true
            AppTab.BATCH -> currentDest?.hasRoute<BatchRoute>() == true
            AppTab.VOICES -> currentDest?.hasRoute<VoicesRoute>() == true
        }
        if (!matches) {
            val route: Any = when (state.activeTab) {
                AppTab.EDITOR -> EditorRoute
                AppTab.READER -> ReaderRoute
                AppTab.BATCH -> BatchRoute
                AppTab.VOICES -> VoicesRoute
            }
            navController.navigate(route) {
                launchSingleTop = true
                restoreState = true
                popUpTo(EditorRoute) { saveState = true }
            }
        }
    }

    // Sync activeTab if user navigates back with system Back button
    LaunchedEffect(navBackStackEntry) {
        val dest = navBackStackEntry?.destination ?: return@LaunchedEffect
        val tab = when {
            dest.hasRoute<EditorRoute>() -> AppTab.EDITOR
            dest.hasRoute<ReaderRoute>() -> AppTab.READER
            dest.hasRoute<BatchRoute>() -> AppTab.BATCH
            dest.hasRoute<VoicesRoute>() -> AppTab.VOICES
            else -> null
        }
        if (tab != null && tab != state.activeTab) {
            viewModel.selectTab(tab)
        }
    }

    LectorTtsTheme(darkTheme = state.theme == AppThemeMode.DARK) {
        val studio = LocalStudioColors.current

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isImmersiveReader = state.activeTab == AppTab.READER && state.isReaderFullscreen
            val useNavigationRail = maxWidth >= 840.dp && !isImmersiveReader

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    if (!isImmersiveReader) {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                titleContentColor = MaterialTheme.colorScheme.onSurface
                            ),
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Icon(
                                        Icons.Default.VolumeUp,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(6.dp).size(18.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = stringResource(R.string.app_name),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .clickable { navigateToTab(AppTab.VOICES) }
                                            .testTag("topbar_active_voice_pill")
                                    ) {
                                        Text(
                                            text = "${SpanishVoicesCatalog.flagFor(state.selectedVoice.country)} ${state.selectedVoice.name}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        },
                        actions = {
                            // Font size cycle button for Teleprompter Reader
                            IconButton(
                                onClick = {
                                    val all = ReaderFontSize.entries
                                    val next = all[(all.indexOf(state.fontSize) + 1) % all.size]
                                    viewModel.setFontSize(next)
                                },
                                modifier = Modifier.testTag("cycle_font_size_button")
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.FormatSize, contentDescription = "Tamaño de fuente del lector", modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text(state.fontSize.label, style = MaterialTheme.typography.labelSmall)
                                }
                            }

                            // Theme Toggle
                            IconButton(
                                onClick = { viewModel.toggleTheme() },
                                modifier = Modifier.testTag("theme_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (state.theme == AppThemeMode.DARK) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    contentDescription = if (state.theme == AppThemeMode.DARK) "Cambiar a modo claro" else "Cambiar a modo oscuro"
                                )
                            }
                        }
                    )
                    }
                },
                bottomBar = {
                    if (!useNavigationRail && !isImmersiveReader) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            navItems.forEach { item ->
                                val selected = state.activeTab == item.tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(item.tab) },
                                    icon = { Icon(item.icon, contentDescription = item.tab.title) },
                                    label = { Text(item.tab.title) },
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavigationRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            Spacer(Modifier.size(12.dp))
                            navItems.forEach { item ->
                                val selected = state.activeTab == item.tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(item.tab) },
                                    icon = { Icon(item.icon, contentDescription = item.tab.title) },
                                    label = { Text(item.tab.title) },
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        // Dismissible Error Banner
                        AnimatedVisibility(visible = state.apiError != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = studio.dangerContainer,
                                border = BorderStroke(1.dp, studio.danger.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = studio.danger, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = state.apiError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { viewModel.clearApiError() },
                                        modifier = Modifier.testTag("dismiss_api_error_button")
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Cerrar error", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = EditorRoute,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) {
                            composable<EditorRoute> {
                                EditorTab(
                                    state = state,
                                    onPickDocument = {
                                        openDocLauncher.launch(arrayOf("application/epub+zip", "application/pdf", "*/*"))
                                    },
                                    onCloseDocument = { viewModel.closeDocument() },
                                    onToggleMultiSelect = { viewModel.setMultiSelectMode(it) },
                                    onToggleSchemeOpen = { viewModel.toggleSchemeOpen() },
                                    onChapterSearchFilterChange = { viewModel.setChapterSearchFilter(it) },
                                    onSelectChapter = { viewModel.selectChapter(it) },
                                    onSelectAllChapters = { viewModel.selectAllChapters() },
                                    onDeselectAllChapters = { viewModel.deselectAllChapters() },
                                    onToggleIncludeHeaders = { viewModel.setIncludeChapterHeaders(it) },
                                    onApplyRange = { s, e -> viewModel.applyChapterRange(s, e) },
                                    onLoadMultiChapters = { viewModel.loadSelectedMultiChapters() },
                                    onTextChange = { viewModel.onEditorTextChange(it) },
                                    onClearText = { viewModel.clearEditorText() },
                                    onCopyText = { viewModel.copyTextToSystemClipboard(state.text) },
                                    onToggleReplaceTool = { viewModel.toggleReplaceTool() },
                                    onReplaceAll = { target, repl, cs -> viewModel.replaceAllInEditor(target, repl, cs) },
                                    onDeleteAll = { target, whole -> viewModel.deleteAllInEditor(target, whole) },
                                    onUndoReplace = { viewModel.undoReplaceTool() },
                                    onCleanSsml = { viewModel.cleanSsmlTagsInEditor() },
                                    onCleanParentheses = { viewModel.cleanParenthesesInEditor() },
                                    onCleanImages = { viewModel.cleanImageTagsInEditor() },
                                    onCleanSpaces = { viewModel.cleanSpacesInEditor() },
                                    onOpenDialogueModal = { viewModel.openDialogueVoiceModal() },
                                    onToggleOmitSymbols = { viewModel.setOmitParenthesesAndSymbols(it) },
                                    onStartOrToggleReading = {
                                        requestNotificationPermissionIfNeeded()
                                        if (state.readerChunks.isNotEmpty() && state.playbackState != com.example.model.PlaybackState.IDLE) {
                                            viewModel.readerEngine.togglePlayPause()
                                        } else {
                                            viewModel.startRealtimeReading(autoPlay = true)
                                        }
                                    },
                                    onRateChange = { viewModel.setRate(it) },
                                    onPitchChange = { viewModel.setPitch(it) },
                                    onVolumeChange = { viewModel.setVolume(it) },
                                    onToggleMute = { viewModel.toggleMute() }
                                )
                            }

                            composable<ReaderRoute> {
                                RealTimeReaderTab(
                                    state = state,
                                    onPlayChunk = {
                                        requestNotificationPermissionIfNeeded()
                                        viewModel.readerEngine.playChunk(it)
                                    },
                                    onTogglePlayPause = {
                                        requestNotificationPermissionIfNeeded()
                                        viewModel.readerEngine.togglePlayPause()
                                    },
                                    onStop = { viewModel.readerEngine.stopPlayback() },
                                    onRetryChunk = { viewModel.readerEngine.retryChunk(it) },
                                    onSetSentencesPerChunk = { viewModel.setSentencesPerChunk(it) },
                                    onToggleOmitSymbols = { viewModel.setOmitParenthesesAndSymbols(it) },
                                    onSetPlaybackRate = { viewModel.setReaderPlaybackRate(it) },
                                    onTitleInputChange = { viewModel.setReaderTitleInput(it) },
                                    onApplyFormat = { viewModel.applyFormatToTitle(it) },
                                    onGenerateAiTitle = { viewModel.generateSmartTitle() },
                                    onOpenDialogueModal = { viewModel.openDialogueVoiceModal() },
                                    onExportMp3 = {
                                        viewModel.prepareExportReaderMp3 { fileName ->
                                            createMp3Launcher.launch(fileName)
                                        }
                                    },
                                    onSelectFontSize = { viewModel.setFontSize(it) },
                                    onToggleFullscreen = { viewModel.toggleReaderFullscreen() },
                                    onExitFullscreen = { viewModel.setReaderFullscreen(false) }
                                )
                            }

                            composable<BatchRoute> {
                                BatchSynthesizerTab(
                                    state = state,
                                    onMasterTextChange = { viewModel.batchEngine.updateMasterText(it) },
                                    onToggleStripParteLine = { viewModel.batchEngine.setStripParteLine(it) },
                                    onDistributeMasterText = { viewModel.batchEngine.distributeMasterText() },
                                    onToggleReplaceTagsWithSpeaker = { viewModel.batchEngine.toggleReplaceTagsWithSpeaker(it) },
                                    onUndoSpeakerReplace = { viewModel.batchEngine.undoSpeakerReplacement() },
                                    onSetCopyIntervalMs = { viewModel.batchEngine.setCopyIntervalMs(it) },
                                    onStartStaggeredCopy = { viewModel.batchEngine.startStaggeredReverseCopy() },
                                    onCancelStaggeredCopy = { viewModel.batchEngine.cancelStaggeredCopy() },
                                    onStartStepByStepCopy = { viewModel.batchEngine.startStepByStepCopy() },
                                    onCopyNextStep = { viewModel.batchEngine.copyNextInStepMode() },
                                    onCancelStepMode = { viewModel.batchEngine.cancelStepMode() },
                                    onUpdateFragmentText = { idx, text -> viewModel.batchEngine.updateFragmentText(idx, text) },
                                    onSynthesizeSingle = { idx -> viewModel.batchEngine.synthesizeSingle(idx) },
                                    onTogglePlayFragment = { frag -> viewModel.batchEngine.togglePlayFragment(frag) },
                                    onExportFragmentMp3 = { frag ->
                                        viewModel.prepareExportBatchMp3(frag) { fileName ->
                                            createMp3Launcher.launch(fileName)
                                        }
                                    },
                                    onClearFragment = { idx -> viewModel.batchEngine.clearFragmentText(idx) },
                                    onRemoveFragment = { idx -> viewModel.batchEngine.removeFragment(idx) },
                                    onAddFragment = { viewModel.batchEngine.addFragment() },
                                    onClearAll = { viewModel.batchEngine.clearAllFragments() },
                                    onUndoClearAll = { viewModel.batchEngine.undoClearAll() },
                                    onStartFullBatch = { viewModel.batchEngine.startFullBatchSynthesis() },
                                    onCancelBatch = { viewModel.batchEngine.cancelBatchSynthesis() },
                                    onPickOutputFolder = { openBatchFolderLauncher.launch(null) },
                                    onClearOutputFolder = { viewModel.clearBatchOutputFolder() },
                                    onToggleAutoDownload = { viewModel.setBatchAutoDownload(it) },
                                    onSaveCompletedToFolder = { viewModel.batchEngine.saveAllCompletedToFolder() }
                                )
                            }

                            composable<VoicesRoute> {
                                VoicesAndHistoryTab(
                                    state = state,
                                    onSelectVoice = { viewModel.selectVoice(it) },
                                    onAuditionVoice = { viewModel.auditionVoice(it) },
                                    onPlayPauseHistory = { viewModel.playOrPauseHistory(it) },
                                    onLoadHistoryToEditor = { viewModel.loadHistoryTextToEditor(it) },
                                    onCopyHistoryText = { viewModel.copyTextToSystemClipboard(it) },
                                    onExportHistoryMp3 = { item ->
                                        viewModel.prepareExportHistoryMp3(item) { fileName ->
                                            createMp3Launcher.launch(fileName)
                                        }
                                    },
                                    onDeleteHistory = { viewModel.deleteHistoryItem(it) },
                                    onClearHistory = { viewModel.clearAllHistory() }
                                )
                            }
                        }
                    }
                }
            }

            if (state.showDialogueVoiceModal) {
                DialogueVoiceManagerDialog(
                    voices = state.voices,
                    customTagMap = state.customTagMap,
                    characterNames = state.characterNames,
                    managedTags = state.managedDialogueTags,
                    auditionPlayingVoiceCode = state.auditionPlayingVoiceCode,
                    auditionLoadingVoiceCode = state.auditionLoadingVoiceCode,
                    onUpdateVoice = { tag, code -> viewModel.updateDialogueVoice(tag, code) },
                    onUpdateCharacterName = { tag, name -> viewModel.updateCharacterName(tag, name) },
                    onAddCharacter = { viewModel.addNewCharacter() },
                    onRemoveCharacter = { tag -> viewModel.removeCharacter(tag) },
                    onResetDefaults = { viewModel.resetDialogueDefaults() },
                    onAuditionVoice = { voice, sample -> viewModel.auditionVoice(voice, sample) },
                    onCopyTag = { tag -> viewModel.copyTextToSystemClipboard(tag) },
                    onInsertExampleDialogue = { viewModel.insertExampleDialogue() },
                    onClose = { viewModel.closeDialogueVoiceModal() }
                )
            }
        }
    }
}
