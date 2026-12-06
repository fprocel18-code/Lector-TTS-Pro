package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ChunkLoadStatus
import com.example.model.ContentFormatType
import com.example.model.ReaderFontSize
import com.example.ui.components.ReaderFullscreenOverlayBar
import com.example.ui.components.ReaderTopAccordionBar
import com.example.ui.components.ReaderTransportDock
import com.example.ui.theme.LocalStudioColors
import com.example.ui.theme.MonoFontFamily
import com.example.viewmodel.MultiTtsUiState

@Composable
fun RealTimeReaderTab(
    state: MultiTtsUiState,
    onPlayChunk: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    onRetryChunk: (Int) -> Unit,
    onSetSentencesPerChunk: (Int) -> Unit,
    onToggleOmitSymbols: (Boolean) -> Unit,
    onSetPlaybackRate: (Float) -> Unit,
    onTitleInputChange: (String) -> Unit,
    onApplyFormat: (ContentFormatType) -> Unit,
    onGenerateAiTitle: () -> Unit,
    onOpenDialogueModal: () -> Unit,
    onExportMp3: () -> Unit,
    onSelectFontSize: (ReaderFontSize) -> Unit,
    onToggleFullscreen: () -> Unit,
    onExitFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val studio = LocalStudioColors.current
    val listState = rememberLazyListState()
    var isSettingsExpanded by rememberSaveable { mutableStateOf(false) }
    var isSpeedExpanded by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = state.isReaderFullscreen) {
        onExitFullscreen()
    }

    LaunchedEffect(state.currentChunkIndex, state.readerChunks.size) {
        if (state.currentChunkIndex in state.readerChunks.indices) {
            listState.animateScrollToItem(state.currentChunkIndex)
        }
    }

    if (state.readerChunks.isEmpty()) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Default.Book,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                modifier = Modifier.size(52.dp)
            )
            Spacer(Modifier.size(12.dp))
            Text("El lector en tiempo real está vacío", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.size(4.dp))
            Text(
                "Escribe o carga un capítulo en la pestaña Editor para iniciar la síntesis continua.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(
                horizontal = if (state.isReaderFullscreen) 12.dp else 14.dp,
                vertical = if (state.isReaderFullscreen) 8.dp else 8.dp
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (state.isReaderFullscreen) {
            ReaderFullscreenOverlayBar(
                state = state,
                onCycleFontSize = {
                    val all = ReaderFontSize.entries
                    val next = all[(all.indexOf(state.fontSize) + 1) % all.size]
                    onSelectFontSize(next)
                },
                onExitFullscreen = onExitFullscreen
            )
        } else {
            ReaderTopAccordionBar(
                state = state,
                isExpanded = isSettingsExpanded,
                onToggleExpanded = { isSettingsExpanded = !isSettingsExpanded },
                onToggleFullscreen = {
                    isSettingsExpanded = false
                    onToggleFullscreen()
                },
                onTitleInputChange = onTitleInputChange,
                onApplyFormat = onApplyFormat,
                onGenerateAiTitle = onGenerateAiTitle,
                onOpenDialogueModal = onOpenDialogueModal,
                onToggleOmitSymbols = onToggleOmitSymbols,
                onSetSentencesPerChunk = onSetSentencesPerChunk,
                onSelectFontSize = onSelectFontSize
            )
        }

        // Teleprompter Chunk List (takes maximum vertical space)
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(vertical = 4.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(state.readerChunks, key = { idx, _ -> idx }) { idx, chunk ->
                val audioState = state.chunkAudios[idx]
                val isActive = idx == state.currentChunkIndex
                val borderColor = if (isActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    studio.cardBorder.copy(alpha = if (state.isReaderFullscreen) 0.35f else 0.7f)
                }
                val bgColor = if (isActive) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = if (state.isReaderFullscreen) 0.72f else 1f)
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = bgColor,
                    border = BorderStroke(if (isActive) 1.5.dp else 1.dp, borderColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (isActive || !state.isReaderFullscreen) 1f else 0.76f)
                        .clickable { onPlayChunk(idx) }
                ) {
                    Column(
                        modifier = Modifier.padding(
                            horizontal = if (state.isReaderFullscreen) 16.dp else 14.dp,
                            vertical = if (state.isReaderFullscreen) 14.dp else 12.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "#${idx + 1} • ${chunk.voice.name}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                chunk.tag?.let { tag ->
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = studio.dialogueContainer
                                    ) {
                                        Text(
                                            tag,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = studio.dialoguePurple,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            when (audioState?.status) {
                                ChunkLoadStatus.READY -> Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = "Listo",
                                    tint = studio.success,
                                    modifier = Modifier.size(16.dp)
                                )
                                ChunkLoadStatus.LOADING -> CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp
                                )
                                ChunkLoadStatus.ERROR -> OutlinedButton(onClick = { onRetryChunk(idx) }) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Text(" Reintentar", style = MaterialTheme.typography.labelSmall)
                                }
                                else -> Unit
                            }
                        }

                        val styled = buildAnnotatedString {
                            val regex = Regex("(\\{\\{@~\\d+\\}\\})")
                            var last = 0
                            for (match in regex.findAll(chunk.text)) {
                                if (match.range.first > last) {
                                    append(chunk.text.substring(last, match.range.first))
                                }
                                val ms = match.value.replace(Regex("\\D"), "")
                                withStyle(
                                    SpanStyle(
                                        color = studio.pauseAmber,
                                        background = studio.pauseContainer,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                ) {
                                    append(" ⏱ ${ms}ms ")
                                }
                                last = match.range.last + 1
                            }
                            if (last < chunk.text.length) {
                                append(chunk.text.substring(last))
                            }
                        }

                        Text(
                            text = styled,
                            fontSize = state.fontSize.fontSizeSp.sp,
                            lineHeight = state.fontSize.lineHeightSp.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Slim Playback & Export Transport Bar (with collapsible speed slider accordion)
        ReaderTransportDock(
            state = state,
            isSpeedExpanded = isSpeedExpanded,
            onToggleSpeedExpanded = { isSpeedExpanded = !isSpeedExpanded },
            onPlayPrev = { if (state.currentChunkIndex > 0) onPlayChunk(state.currentChunkIndex - 1) },
            onTogglePlayPause = onTogglePlayPause,
            onPlayNext = {
                if (state.currentChunkIndex < state.readerChunks.lastIndex) {
                    onPlayChunk(state.currentChunkIndex + 1)
                }
            },
            onStop = onStop,
            onSetPlaybackRate = onSetPlaybackRate,
            onExportMp3 = onExportMp3
        )
    }
}
