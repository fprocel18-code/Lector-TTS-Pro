package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.PlaybackState
import com.example.ui.components.AudioVisualizer
import com.example.ui.components.EpubChapterSection
import com.example.ui.components.TextReplaceDrawer
import com.example.ui.theme.LocalStudioColors
import com.example.viewmodel.MultiTtsUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorTab(
    state: MultiTtsUiState,
    onPickDocument: () -> Unit,
    onCloseDocument: () -> Unit,
    onToggleMultiSelect: (Boolean) -> Unit,
    onToggleSchemeOpen: () -> Unit,
    onChapterSearchFilterChange: (String) -> Unit,
    onSelectChapter: (Int) -> Unit,
    onSelectAllChapters: () -> Unit,
    onDeselectAllChapters: () -> Unit,
    onToggleIncludeHeaders: (Boolean) -> Unit,
    onApplyRange: (Int, Int) -> Unit,
    onLoadMultiChapters: () -> Unit,
    onTextChange: (String) -> Unit,
    onClearText: () -> Unit,
    onCopyText: () -> Unit,
    onToggleReplaceTool: () -> Unit,
    onReplaceAll: (String, String, Boolean) -> Unit,
    onDeleteAll: (String, Boolean) -> Unit,
    onUndoReplace: () -> Unit,
    onCleanSsml: () -> Unit,
    onCleanParentheses: () -> Unit,
    onCleanImages: () -> Unit,
    onCleanSpaces: () -> Unit,
    onOpenDialogueModal: () -> Unit,
    onToggleOmitSymbols: (Boolean) -> Unit,
    onStartOrToggleReading: () -> Unit,
    onRateChange: (Float) -> Unit,
    onPitchChange: (Int) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier
) {
    val studio = LocalStudioColors.current
    var copiedJustNow by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        EpubChapterSection(
            doc = state.loadedDoc,
            isLoading = state.isDocLoading,
            loadingStatus = state.docLoadingStatus,
            error = state.docError,
            selectedChapterIndex = state.selectedChapterIndex,
            selectedIndices = state.selectedIndices,
            isMultiSelectMode = state.isMultiSelectMode,
            isSchemeOpen = state.isSchemeOpen,
            includeChapterHeaders = state.includeChapterHeaders,
            searchFilter = state.chapterSearchFilter,
            onPickDocument = onPickDocument,
            onCloseDocument = onCloseDocument,
            onToggleMultiSelect = onToggleMultiSelect,
            onToggleSchemeOpen = onToggleSchemeOpen,
            onSearchFilterChange = onChapterSearchFilterChange,
            onSelectChapter = onSelectChapter,
            onSelectAll = onSelectAllChapters,
            onDeselectAll = onDeselectAllChapters,
            onToggleIncludeHeaders = onToggleIncludeHeaders,
            onApplyRange = onApplyRange,
            onLoadMultiChapters = onLoadMultiChapters
        )

        AnimatedVisibility(visible = state.showReplaceTool) {
            TextReplaceDrawer(
                hasText = state.text.isNotBlank(),
                undoCount = state.replaceUndoStack.size,
                feedbackMessage = state.replaceFeedback,
                onReplaceAll = onReplaceAll,
                onDeleteAll = onDeleteAll,
                onUndo = onUndoReplace,
                onCleanSsml = onCleanSsml,
                onCleanParentheses = onCleanParentheses,
                onCleanImages = onCleanImages,
                onCleanSpaces = onCleanSpaces
            )
        }

        // Main Editor Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, studio.cardBorder),
            tonalElevation = 2.dp
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Editor de Texto / Diálogo", style = MaterialTheme.typography.titleMedium)

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "${state.wordCount} pal • ${state.charCount} car",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onToggleReplaceTool,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("toggle_replace_tool_button")
                        ) {
                            Icon(Icons.Default.FindReplace, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Buscar", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                AnimatedVisibility(visible = state.cleanNotice != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = studio.successContainer,
                        border = BorderStroke(1.dp, studio.success.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = studio.success, modifier = Modifier.size(16.dp))
                            Text(state.cleanNotice.orEmpty(), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                OutlinedTextField(
                    value = state.text,
                    onValueChange = onTextChange,
                    placeholder = {
                        Text("Pega o escribe un libro, artículo, o guion con {{@dlg1}} / {{@dlg2}} o Jorge: / Gerardo:...")
                    },
                    minLines = 7,
                    maxLines = 14,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_text_input")
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onCopyText()
                            copiedJustNow = true
                        },
                        enabled = state.text.isNotBlank(),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("editor_copy_button")
                    ) {
                        Icon(
                            if (copiedJustNow) Icons.Default.Check else Icons.Default.ContentCopy,
                            contentDescription = "Copiar texto",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (copiedJustNow) "Copiado" else "Copiar")
                    }

                    OutlinedButton(
                        onClick = {
                            copiedJustNow = false
                            onClearText()
                        },
                        enabled = state.text.isNotBlank(),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("editor_clear_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Limpiar texto", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Limpiar")
                    }

                    OutlinedButton(
                        onClick = onOpenDialogueModal,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("open_dialogue_voices_button")
                    ) {
                        Icon(Icons.Default.Group, contentDescription = null, tint = studio.dialoguePurple, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Voces Diálogo")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleOmitSymbols(!state.omitParenthesesAndSymbols) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = state.omitParenthesesAndSymbols,
                        onCheckedChange = onToggleOmitSymbols,
                        modifier = Modifier.testTag("omit_symbols_checkbox")
                    )
                    Text(
                        "Omitir paréntesis (...), símbolos especiales y emojis al leer",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                }

                val isPlayingReader = state.playbackState == PlaybackState.PLAYING
                Button(
                    onClick = onStartOrToggleReading,
                    enabled = state.text.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("listen_realtime_button")
                ) {
                    Icon(
                        if (isPlayingReader) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (isPlayingReader) "Pausar Lectura Activa" else "Escuchar en Tiempo Real",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        // Prosody Controls Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, studio.cardBorder),
            tonalElevation = 2.dp
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text("Ajustes de Voz y Prosodia", style = MaterialTheme.typography.titleMedium)
                }

                // Rate Slider
                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Velocidad Neural", style = MaterialTheme.typography.bodySmall)
                        Text("${"%.2f".format(state.rate)}x", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(
                        value = state.rate,
                        onValueChange = { onRateChange((it * 20f).roundToInt() / 20f) },
                        valueRange = 0.5f..2.0f,
                        modifier = Modifier.testTag("tts_rate_slider")
                    )
                }

                // Pitch Slider
                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Tono (Pitch)", style = MaterialTheme.typography.bodySmall)
                        val pitchLabel = if (state.pitch >= 0) "+${state.pitch}Hz" else "${state.pitch}Hz"
                        Text(pitchLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    }
                    Slider(
                        value = state.pitch.toFloat(),
                        onValueChange = { onPitchChange(it.roundToInt()) },
                        valueRange = -15f..15f,
                        modifier = Modifier.testTag("tts_pitch_slider")
                    )
                }

                // Volume Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onToggleMute, modifier = Modifier.testTag("mute_button")) {
                        Icon(
                            if (state.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (state.isMuted) "Activar sonido" else "Silenciar"
                        )
                    }
                    Slider(
                        value = if (state.isMuted) 0f else state.volume,
                        onValueChange = onVolumeChange,
                        valueRange = 0f..1f,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("volume_slider")
                    )
                    Text(
                        text = "${((if (state.isMuted) 0f else state.volume) * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        AudioVisualizer(isPlaying = state.playbackState == PlaybackState.PLAYING)
        Spacer(Modifier.heightIn(min = 12.dp))
    }
}
