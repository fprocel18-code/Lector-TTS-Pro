package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ContentFormatType
import com.example.model.PlaybackState
import com.example.model.ReaderFontSize
import com.example.ui.theme.LocalStudioColors
import com.example.viewmodel.MultiTtsUiState
import kotlin.math.roundToInt

/**
 * Compact collapsible top accordion header for Real-Time Reader.
 * Keeps synthesis/title/batch settings collapsed by default so the text takes center stage.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReaderTopAccordionBar(
    state: MultiTtsUiState,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onTitleInputChange: (String) -> Unit,
    onApplyFormat: (ContentFormatType) -> Unit,
    onGenerateAiTitle: () -> Unit,
    onOpenDialogueModal: () -> Unit,
    onToggleOmitSymbols: (Boolean) -> Unit,
    onSetSentencesPerChunk: (Int) -> Unit,
    onSelectFontSize: (ReaderFontSize) -> Unit,
    modifier: Modifier = Modifier
) {
    val studio = LocalStudioColors.current

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, studio.cardBorder),
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            // Sleek 1-row summary header (always visible)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpanded() }
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Default.Radio,
                    contentDescription = null,
                    tint = if (state.isAllSynthesized) studio.success else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.readerTitleInput.ifBlank { "Lectura Continua Multivoz" },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Párrafo ${state.currentChunkIndex + 1}/${state.readerChunks.size} • Audio ${state.synthesisProgressPct}% (${state.synthesizedChunksCount}/${state.readerChunks.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Accordion expand/collapse button
                IconButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier.testTag("reader_settings_accordion_toggle")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (isExpanded) "Ocultar opciones" else "Mostrar opciones",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Enter Full-Screen Reader button
                IconButton(
                    onClick = onToggleFullscreen,
                    modifier = Modifier.testTag("reader_fullscreen_button")
                ) {
                    Icon(
                        Icons.Default.Fullscreen,
                        contentDescription = "Pantalla completa de lectura",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            LinearProgressIndicator(
                progress = { state.synthesisProgressPct / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
            )

            // Expandable Accordion Content
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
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
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("generate_ai_title_button")
                        ) {
                            if (state.isGeneratingTitle) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                            } else {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                            }
                            Text("Título con IA")
                        }

                        FilterChip(
                            selected = state.formatMode == ContentFormatType.DEBATE,
                            onClick = { onApplyFormat(ContentFormatType.DEBATE) },
                            label = { Text("Debate") },
                            modifier = Modifier.testTag("format_debate_chip")
                        )
                        FilterChip(
                            selected = state.formatMode == ContentFormatType.PODCAST,
                            onClick = { onApplyFormat(ContentFormatType.PODCAST) },
                            label = { Text("Podcast") },
                            modifier = Modifier.testTag("format_podcast_chip")
                        )
                        OutlinedButton(
                            onClick = onOpenDialogueModal,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("reader_dialogue_voices_button")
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

                    HorizontalDivider(color = studio.cardBorder.copy(alpha = 0.6f))

                    // Font size selector inside accordion
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.FormatSize, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Texto:", style = MaterialTheme.typography.labelMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            ReaderFontSize.entries.forEach { size ->
                                FilterChip(
                                    selected = state.fontSize == size,
                                    onClick = { onSelectFontSize(size) },
                                    label = { Text(size.label) },
                                    modifier = Modifier.testTag("reader_font_${size.label}")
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onToggleOmitSymbols(!state.omitParenthesesAndSymbols) }
                        ) {
                            Checkbox(
                                checked = state.omitParenthesesAndSymbols,
                                onCheckedChange = onToggleOmitSymbols
                            )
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
        }
    }
}

/**
 * Minimal distraction-free top capsule shown when Full-Screen Reader Mode is active.
 */
@Composable
fun ReaderFullscreenOverlayBar(
    state: MultiTtsUiState,
    onCycleFontSize: () -> Unit,
    onExitFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val studio = LocalStudioColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, studio.cardBorder),
        tonalElevation = 4.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "${state.currentChunkIndex + 1}/${state.readerChunks.size}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = state.readerTitleInput.ifBlank { "Modo Lectura" },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onCycleFontSize,
                    modifier = Modifier.testTag("fullscreen_font_size_button")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.FormatSize, contentDescription = "Cambiar tamaño de letra", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text(state.fontSize.label, style = MaterialTheme.typography.labelSmall)
                    }
                }

                IconButton(
                    onClick = onExitFullscreen,
                    modifier = Modifier.testTag("reader_exit_fullscreen_button")
                ) {
                    Icon(
                        Icons.Default.FullscreenExit,
                        contentDescription = "Salir de pantalla completa",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

/**
 * Slim bottom transport dock with a collapsible Speed slider accordion.
 */
@Composable
fun ReaderTransportDock(
    state: MultiTtsUiState,
    isSpeedExpanded: Boolean,
    onToggleSpeedExpanded: () -> Unit,
    onPlayPrev: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPlayNext: () -> Unit,
    onStop: () -> Unit,
    onSetPlaybackRate: (Float) -> Unit,
    onExportMp3: () -> Unit,
    modifier: Modifier = Modifier
) {
    val studio = LocalStudioColors.current

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, studio.cardBorder),
        tonalElevation = 4.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val progress = if (state.readerDurationMs > 0) {
                (state.readerPositionMs.toFloat() / state.readerDurationMs.toFloat()).coerceIn(0f, 1f)
            } else 0f
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
            )

            // Collapsible Speed Accordion
            AnimatedVisibility(
                visible = isSpeedExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Text("Velocidad", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = state.playbackRate,
                        onValueChange = { onSetPlaybackRate((it * 10f).roundToInt() / 10f) },
                        valueRange = 0.5f..3.0f,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reader_playback_rate_slider")
                    )
                    Text("${"%.1f".format(state.playbackRate)}x", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilledTonalIconButton(
                        onClick = onPlayPrev,
                        enabled = state.currentChunkIndex > 0,
                        modifier = Modifier.testTag("reader_prev_button")
                    ) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Anterior")
                    }

                    Button(
                        onClick = onTogglePlayPause,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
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
                        onClick = onPlayNext,
                        enabled = state.currentChunkIndex < state.readerChunks.lastIndex,
                        modifier = Modifier.testTag("reader_next_button")
                    ) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Siguiente")
                    }

                    if (!state.isReaderFullscreen) {
                        IconButton(
                            onClick = onStop,
                            enabled = state.playbackState != PlaybackState.IDLE,
                            modifier = Modifier.testTag("reader_stop_button")
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = "Detener", tint = studio.danger)
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Speed pill toggling speed slider accordion
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSpeedExpanded) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable { onToggleSpeedExpanded() }
                            .testTag("reader_speed_accordion_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Speed, contentDescription = "Ajustar velocidad", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(
                                "${"%.1f".format(state.playbackRate)}x",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (!state.isReaderFullscreen) {
                        OutlinedButton(
                            onClick = onExportMp3,
                            enabled = state.downloadProgress == null,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("reader_export_mp3_button")
                        ) {
                            if (state.downloadProgress != null) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(4.dp))
                                Text("${state.downloadProgress.current}/${state.downloadProgress.total}")
                            } else {
                                Icon(Icons.Default.Download, contentDescription = "Exportar MP3", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("MP3", maxLines = 1, overflow = TextOverflow.Clip)
                            }
                        }
                    }
                }
            }
        }
    }
}
