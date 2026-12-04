package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ChunkLoadStatus
import com.example.model.ContentFormatType
import com.example.model.PlaybackState
import com.example.ui.theme.LocalStudioColors
import com.example.ui.theme.MonoFontFamily
import com.example.viewmodel.MultiTtsUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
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
    modifier: Modifier = Modifier
) {
    val studio = LocalStudioColors.current
    val listState = rememberLazyListState()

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
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Synthesis Status + Progress
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, studio.cardBorder)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Radio, contentDescription = null, tint = studio.success, modifier = Modifier.size(16.dp))
                        Text("Lectura Continua Multivoz", style = MaterialTheme.typography.titleSmall)
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (state.isAllSynthesized) studio.successContainer else MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = if (state.isAllSynthesized) {
                                "100% (${state.readerChunks.size}/${state.readerChunks.size})"
                            } else {
                                "Sintetizado ${state.synthesizedChunksCount}/${state.readerChunks.size} (${state.synthesisProgressPct}%)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.isAllSynthesized) studio.success else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { state.synthesisProgressPct / 100f },
                    modifier = Modifier.fillMaxWidth()
                )

                // Title + Smart Title Builder
                OutlinedTextField(
                    value = state.readerTitleInput,
                    onValueChange = onTitleInputChange,
                    label = { Text("Título / Nombre MP3") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reader_title_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = onGenerateAiTitle,
                        enabled = !state.isGeneratingTitle,
                        modifier = Modifier.testTag("generate_ai_title_button")
                    ) {
                        if (state.isGeneratingTitle) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                        }
                        Text("Generar Título con IA")
                    }

                    FilterChip(
                        selected = state.formatMode == ContentFormatType.DEBATE,
                        onClick = { onApplyFormat(ContentFormatType.DEBATE) },
                        label = { Text("Debate - ...") },
                        modifier = Modifier.testTag("format_debate_chip")
                    )
                    FilterChip(
                        selected = state.formatMode == ContentFormatType.PODCAST,
                        onClick = { onApplyFormat(ContentFormatType.PODCAST) },
                        label = { Text("Podcast - ...") },
                        modifier = Modifier.testTag("format_podcast_chip")
                    )
                    OutlinedButton(
                        onClick = onOpenDialogueModal,
                        modifier = Modifier.testTag("reader_dialogue_voices_button")
                    ) {
                        Icon(Icons.Default.Group, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Voces")
                    }
                }

                AnimatedVisibility(visible = state.titleBadgeMessage != null) {
                    Text(
                        text = state.titleBadgeMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                AnimatedVisibility(visible = state.showFirebaseTitleNotice) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = studio.pauseContainer,
                        border = BorderStroke(1.dp, studio.pauseAmber.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Info, contentDescription = null, tint = studio.pauseAmber, modifier = Modifier.size(16.dp))
                            Text(
                                "Modo local activo: la IA de Gemini en la nube requiere habilitar Firebase.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                // Batch chunk size slider & omit symbols
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Checkbox(checked = state.omitParenthesesAndSymbols, onCheckedChange = onToggleOmitSymbols)
                        Text("Omitir (...)", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Text("Lote ${state.sentencesPerChunk}", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = state.sentencesPerChunk.toFloat(),
                            onValueChange = { onSetSentencesPerChunk(it.roundToInt()) },
                            valueRange = 1f..5f,
                            steps = 3,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Teleprompter Chunk List
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(state.readerChunks, key = { idx, _ -> idx }) { idx, chunk ->
                val audioState = state.chunkAudios[idx]
                val isActive = idx == state.currentChunkIndex
                val borderColor = if (isActive) MaterialTheme.colorScheme.primary else studio.cardBorder
                val bgColor = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f) else MaterialTheme.colorScheme.surface

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = bgColor,
                    border = BorderStroke(if (isActive) 1.5.dp else 1.dp, borderColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayChunk(idx) }
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "#${idx + 1} • ${chunk.voice.name}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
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
                                ChunkLoadStatus.READY -> Icon(Icons.Default.CheckCircle, contentDescription = "Listo", tint = studio.success, modifier = Modifier.size(16.dp))
                                ChunkLoadStatus.LOADING -> CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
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

        // Playback & Export Transport Bar
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, studio.cardBorder),
            tonalElevation = 4.dp
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val progress = if (state.readerDurationMs > 0) {
                    (state.readerPositionMs.toFloat() / state.readerDurationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalIconButton(
                            onClick = { if (state.currentChunkIndex > 0) onPlayChunk(state.currentChunkIndex - 1) },
                            enabled = state.currentChunkIndex > 0,
                            modifier = Modifier.testTag("reader_prev_button")
                        ) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "Anterior")
                        }

                        Button(
                            onClick = onTogglePlayPause,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("reader_play_pause_button")
                        ) {
                            if (state.isLoadingActiveChunk) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    if (state.playbackState == PlaybackState.PLAYING) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (state.playbackState == PlaybackState.PLAYING) "Pausar" else "Reproducir"
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Text(if (state.playbackState == PlaybackState.PLAYING) "Pausar" else "Leer")
                        }

                        FilledTonalIconButton(
                            onClick = {
                                if (state.currentChunkIndex < state.readerChunks.lastIndex) {
                                    onPlayChunk(state.currentChunkIndex + 1)
                                }
                            },
                            enabled = state.currentChunkIndex < state.readerChunks.lastIndex,
                            modifier = Modifier.testTag("reader_next_button")
                        ) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Siguiente")
                        }

                        IconButton(
                            onClick = onStop,
                            enabled = state.playbackState != PlaybackState.IDLE,
                            modifier = Modifier.testTag("reader_stop_button")
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = "Detener", tint = studio.danger)
                        }
                    }

                    OutlinedButton(
                        onClick = onExportMp3,
                        enabled = state.downloadProgress == null,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("reader_export_mp3_button")
                    ) {
                        if (state.downloadProgress != null) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(4.dp))
                            Text("${state.downloadProgress.current}/${state.downloadProgress.total}")
                        } else {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("MP3", maxLines = 1, overflow = TextOverflow.Clip)
                        }
                    }
                }

                // Client playback speed 0.5x - 3.0x
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Text("Velocidad Reprod.", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = state.playbackRate,
                        onValueChange = { onSetPlaybackRate((it * 10f).roundToInt() / 10f) },
                        valueRange = 0.5f..3.0f,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reader_playback_rate_slider")
                    )
                    Text("${"%.1f".format(state.playbackRate)}x", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
