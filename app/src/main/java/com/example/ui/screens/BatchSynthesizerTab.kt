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
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.BatchFragment
import com.example.model.BatchFragmentStatus
import com.example.ui.components.BatchOutputFolderCard
import com.example.ui.theme.LocalStudioColors
import com.example.viewmodel.MultiTtsUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatchSynthesizerTab(
    state: MultiTtsUiState,
    onMasterTextChange: (String) -> Unit,
    onToggleStripParteLine: (Boolean) -> Unit,
    onDistributeMasterText: () -> Unit,
    onToggleReplaceTagsWithSpeaker: (Boolean) -> Unit,
    onUndoSpeakerReplace: () -> Unit,
    onSetCopyIntervalMs: (Int) -> Unit,
    onStartStaggeredCopy: () -> Unit,
    onCancelStaggeredCopy: () -> Unit,
    onStartStepByStepCopy: () -> Unit,
    onCopyNextStep: () -> Unit,
    onCancelStepMode: () -> Unit,
    onUpdateFragmentText: (Int, String) -> Unit,
    onSynthesizeSingle: (Int) -> Unit,
    onTogglePlayFragment: (BatchFragment) -> Unit,
    onExportFragmentMp3: (BatchFragment) -> Unit,
    onClearFragment: (Int) -> Unit,
    onRemoveFragment: (Int) -> Unit,
    onAddFragment: () -> Unit,
    onClearAll: () -> Unit,
    onUndoClearAll: () -> Unit,
    onStartFullBatch: () -> Unit,
    onCancelBatch: () -> Unit,
    onPickOutputFolder: () -> Unit,
    onClearOutputFolder: () -> Unit,
    onToggleAutoDownload: (Boolean) -> Unit,
    onSaveCompletedToFolder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val studio = LocalStudioColors.current
    val parteCount = remember(state.masterText) {
        if (state.masterText.isBlank()) 0 else Regex("\\bPARTE\\b").findAll(state.masterText).count()
    }
    val filledCount = remember(state.batchFragments) {
        state.batchFragments.count { it.text.isNotBlank() }
    }
    val completedCount = remember(state.batchFragments) {
        state.batchFragments.count { it.status == BatchFragmentStatus.COMPLETED && it.audioFilePath != null }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        BatchOutputFolderCard(
            folderUri = state.batchOutputFolderUri,
            folderName = state.batchOutputFolderName,
            autoDownloadEnabled = state.batchAutoDownloadEnabled,
            autoSaveNotice = state.batchAutoSaveNotice,
            completedCount = completedCount,
            isBusy = state.isBatchRunning || state.isCopyingStaggered,
            onPickFolder = onPickOutputFolder,
            onClearFolder = onClearOutputFolder,
            onToggleAutoDownload = onToggleAutoDownload,
            onSaveCompletedNow = onSaveCompletedToFolder
        )

        // 1. Master Paste & Split Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, studio.cardBorder),
            tonalElevation = 2.dp
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Splitscreen, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text("Divisor Automático por PARTE", style = MaterialTheme.typography.titleMedium)
                    }
                    if (parteCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = studio.successContainer
                        ) {
                            Text(
                                text = "$parteCount PARTE(S)",
                                style = MaterialTheme.typography.labelSmall,
                                color = studio.success,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = state.masterText,
                    onValueChange = onMasterTextChange,
                    placeholder = {
                        Text("Pega aquí el texto completo con marcadores en MAYÚSCULAS (ej. PARTE 1, PARTE 2...) para dividirlo en A, B, C...")
                    },
                    minLines = 4,
                    maxLines = 8,
                    enabled = !state.isBatchRunning && !state.isCopyingStaggered,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("batch_master_text_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !state.isBatchRunning) { onToggleStripParteLine(!state.stripParteLine) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = state.stripParteLine,
                        onCheckedChange = onToggleStripParteLine,
                        enabled = !state.isBatchRunning,
                        modifier = Modifier.testTag("batch_strip_parte_checkbox")
                    )
                    Text(
                        "Quitar la línea/encabezado \"PARTE\" de cada fragmento resultante",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                }

                Button(
                    onClick = onDistributeMasterText,
                    enabled = state.masterText.isNotBlank() && !state.isBatchRunning && !state.isCopyingStaggered,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("batch_distribute_button")
                ) {
                    Icon(Icons.Default.Splitscreen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Dividir en Fragmentos A, B, C...")
                }

                AnimatedVisibility(visible = state.splitNotice != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = studio.successContainer,
                        border = BorderStroke(1.dp, studio.success.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = studio.success, modifier = Modifier.size(16.dp))
                            Text(state.splitNotice.orEmpty(), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        // 2. Speaker Tag Conversion & Reverse Clipboard Card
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = studio.dialoguePurple, modifier = Modifier.size(18.dp))
                        Column {
                            Text("Convertir {{@dlgN}} -> Speaker N:", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Útil al pegar fragmentos hacia apps externas",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = state.replaceTagsWithSpeaker,
                        onCheckedChange = onToggleReplaceTagsWithSpeaker,
                        enabled = !state.isBatchRunning && !state.isCopyingStaggered,
                        modifier = Modifier.testTag("batch_speaker_convert_switch")
                    )
                }

                AnimatedVisibility(visible = state.speakerReplaceNotice != null || state.canUndoSpeakerReplace) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = studio.dialogueContainer,
                        border = BorderStroke(1.dp, studio.dialoguePurple.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = state.speakerReplaceNotice.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            if (state.canUndoSpeakerReplace) {
                                OutlinedButton(
                                    onClick = onUndoSpeakerReplace,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("batch_undo_speaker_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Deshacer", modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Deshacer")
                                }
                            }
                        }
                    }
                }

                // Reverse Staggered Clipboard Section
                Text("Copia Inversa al Portapapeles (Z... -> B -> A)", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(250, 350, 600, 1000).forEach { ms ->
                        FilterChip(
                            selected = state.copyIntervalMs == ms,
                            onClick = { onSetCopyIntervalMs(ms) },
                            enabled = !state.isCopyingStaggered,
                            label = { Text("${ms}ms") },
                            modifier = Modifier.testTag("copy_delay_${ms}_chip")
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!state.isCopyingStaggered) {
                        Button(
                            onClick = onStartStaggeredCopy,
                            enabled = filledCount > 0 && !state.isBatchRunning,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("batch_staggered_copy_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copiar Orden Inverso")
                        }
                    } else {
                        Button(
                            onClick = onCancelStaggeredCopy,
                            colors = ButtonDefaults.buttonColors(containerColor = studio.danger),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("batch_cancel_copy_button")
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cancelar Copia")
                        }
                    }

                    OutlinedButton(
                        onClick = onStartStepByStepCopy,
                        enabled = filledCount > 0 && !state.isBatchRunning && !state.isCopyingStaggered,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("batch_step_copy_button")
                    ) {
                        Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Modo Paso a Paso")
                    }
                }

                state.copyProgress?.let { prog ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Copiando Fragmento ${prog.currentLabel} (${prog.current}/${prog.total}) • ${prog.effectiveDelayMs}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        LinearProgressIndicator(
                            progress = { prog.current.toFloat() / prog.total.coerceAtLeast(1) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                AnimatedVisibility(visible = state.isKeyStepMode) {
                    val currentTargetLabel = state.keyStepQueueIds.getOrNull(state.keyStepIndex)?.let { id ->
                        state.batchFragments.find { it.id == id }?.label
                    } ?: "?"
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Siguiente: Fragmento $currentTargetLabel (${state.keyStepIndex + 1}/${state.keyStepQueueIds.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Toca para copiar al historial del teclado",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    onClick = onCopyNextStep,
                                    modifier = Modifier.testTag("batch_copy_next_step_button")
                                ) {
                                    Text("Copiar $currentTargetLabel")
                                }
                                IconButton(onClick = onCancelStepMode, modifier = Modifier.testTag("batch_cancel_step_button")) {
                                    Icon(Icons.Default.Close, contentDescription = "Salir paso a paso")
                                }
                            }
                        }
                    }
                }

                state.copyNotice?.let { (isOk, msg) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isOk) studio.successContainer else studio.pauseContainer
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // 3. Batch Action Header + Undo Clear All
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Fragmentos (${state.batchFragments.size})", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.canUndoClearBatch) {
                    OutlinedButton(
                        onClick = onUndoClearAll,
                        modifier = Modifier.testTag("batch_undo_clear_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Deshacer")
                    }
                }
                OutlinedButton(
                    onClick = onClearAll,
                    enabled = !state.isBatchRunning && !state.isCopyingStaggered,
                    modifier = Modifier.testTag("batch_clear_all_button")
                ) {
                    Icon(Icons.Default.ClearAll, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Limpiar Todo")
                }
            }
        }

        // 4. Dynamic Fragment Cards A, B, C...
        state.batchFragments.forEachIndexed { index, fragment ->
            BatchFragmentCard(
                fragment = fragment,
                isCopied = fragment.id in state.copiedFragmentIds,
                isCopyingNow = state.activeCopyingFragId == fragment.id,
                isPlaying = state.activeBatchPlayingId == fragment.id,
                isBatchRunning = state.isBatchRunning,
                canDelete = state.batchFragments.size > 2 && !state.isBatchRunning,
                onTextChange = { onUpdateFragmentText(index, it) },
                onSynthesize = { onSynthesizeSingle(index) },
                onTogglePlay = { onTogglePlayFragment(fragment) },
                onExportMp3 = { onExportFragmentMp3(fragment) },
                onClear = { onClearFragment(index) },
                onDelete = { onRemoveFragment(index) }
            )
        }

        OutlinedButton(
            onClick = onAddFragment,
            enabled = !state.isBatchRunning,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("batch_add_fragment_button")
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Añadir Fragmento")
        }

        // 5. Full Batch Synthesis Action & Overall Progress
        state.batchOverallProgress?.let { (cur, tot) ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Procesando fragmento $cur de $tot en paralelo (4 hilos)...",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                LinearProgressIndicator(
                    progress = { cur.toFloat() / tot.coerceAtLeast(1) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (state.isBatchRunning) {
            Button(
                onClick = onCancelBatch,
                colors = ButtonDefaults.buttonColors(containerColor = studio.danger),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("batch_cancel_synthesis_button")
            ) {
                Icon(Icons.Default.Stop, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Detener Síntesis en Lotes")
            }
        } else {
            Button(
                onClick = onStartFullBatch,
                enabled = filledCount > 0,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("batch_start_all_button")
            ) {
                Icon(Icons.Default.Bolt, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Sintetizar Todos los Fragmentos ($filledCount)")
            }
        }

        Spacer(Modifier.size(16.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BatchFragmentCard(
    fragment: BatchFragment,
    isCopied: Boolean,
    isCopyingNow: Boolean,
    isPlaying: Boolean,
    isBatchRunning: Boolean,
    canDelete: Boolean,
    onTextChange: (String) -> Unit,
    onSynthesize: () -> Unit,
    onTogglePlay: () -> Unit,
    onExportMp3: () -> Unit,
    onClear: () -> Unit,
    onDelete: () -> Unit
) {
    val studio = LocalStudioColors.current
    val borderColor = when {
        isCopyingNow -> MaterialTheme.colorScheme.primary
        fragment.status == BatchFragmentStatus.COMPLETED -> studio.success.copy(alpha = 0.6f)
        fragment.status == BatchFragmentStatus.ERROR -> studio.danger.copy(alpha = 0.7f)
        else -> studio.cardBorder
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (isCopyingNow) 1.5.dp else 1.dp, borderColor),
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "Fragmento ${fragment.label}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (isCopied) {
                        Surface(shape = RoundedCornerShape(6.dp), color = studio.successContainer) {
                            Text(
                                "Copiado",
                                style = MaterialTheme.typography.labelSmall,
                                color = studio.success,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    fragment.progressText?.let { prog ->
                        Text(
                            text = prog,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (fragment.status == BatchFragmentStatus.COMPLETED) studio.success else MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Row {
                    if (fragment.text.isNotBlank() && !isBatchRunning) {
                        IconButton(onClick = onClear, modifier = Modifier.testTag("clear_fragment_${fragment.label}")) {
                            Icon(Icons.Default.Close, contentDescription = "Limpiar fragmento ${fragment.label}", modifier = Modifier.size(18.dp))
                        }
                    }
                    if (canDelete) {
                        IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_fragment_${fragment.label}")) {
                            Icon(Icons.Default.Delete, contentDescription = "Eliminar fragmento ${fragment.label}", tint = studio.danger, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            fragment.cleanNotice?.let { notice ->
                Text(notice, style = MaterialTheme.typography.labelSmall, color = studio.success)
            }

            fragment.errorMessage?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = studio.danger)
            }

            OutlinedTextField(
                value = fragment.text,
                onValueChange = onTextChange,
                placeholder = { Text("Texto del fragmento ${fragment.label}...") },
                minLines = 3,
                maxLines = 7,
                enabled = !isBatchRunning,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("fragment_input_${fragment.label}")
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onSynthesize,
                    enabled = fragment.text.isNotBlank() && !isBatchRunning,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("synth_fragment_${fragment.label}")
                ) {
                    if (fragment.status == BatchFragmentStatus.SYNTHESIZING) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Text("Sintetizar")
                }

                if (fragment.audioFilePath != null) {
                    OutlinedButton(
                        onClick = onTogglePlay,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("play_fragment_${fragment.label}")
                    ) {
                        Icon(
                            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (isPlaying) "Pausar" else "Escuchar")
                    }

                    Button(
                        onClick = onExportMp3,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("export_fragment_${fragment.label}")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Guardar ${fragment.label}.mp3")
                    }
                }
            }
        }
    }
}
