package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Input
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ContentFormatType
import com.example.model.HistoryItem
import com.example.model.Voice
import com.example.tts.SpanishVoicesCatalog
import com.example.ui.theme.LocalStudioColors
import com.example.utils.DialogueParser
import com.example.utils.TitleUtils
import com.example.viewmodel.MultiTtsUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VoicesAndHistoryTab(
    state: MultiTtsUiState,
    onSelectVoice: (Voice) -> Unit,
    onAuditionVoice: (Voice) -> Unit,
    onPlayPauseHistory: (HistoryItem) -> Unit,
    onLoadHistoryToEditor: (String) -> Unit,
    onCopyHistoryText: (String) -> Unit,
    onExportHistoryMp3: (HistoryItem) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSection by remember { mutableIntStateOf(0) } // 0 = Voices, 1 = History

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        if (maxWidth >= 840.dp) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                VoicesDirectoryPane(
                    state = state,
                    onSelectVoice = onSelectVoice,
                    onAuditionVoice = onAuditionVoice,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                HistoryDirectoryPane(
                    state = state,
                    onPlayPauseHistory = onPlayPauseHistory,
                    onLoadHistoryToEditor = onLoadHistoryToEditor,
                    onCopyHistoryText = onCopyHistoryText,
                    onExportHistoryMp3 = onExportHistoryMp3,
                    onDeleteHistory = onDeleteHistory,
                    onClearHistory = onClearHistory,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedSection == 0,
                        onClick = { selectedSection = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("segment_voices_tab")
                    ) {
                        Text("Voces (${state.voices.size})")
                    }
                    SegmentedButton(
                        selected = selectedSection == 1,
                        onClick = { selectedSection = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("segment_history_tab")
                    ) {
                        Text("Historial (${state.history.size})")
                    }
                }

                if (selectedSection == 0) {
                    VoicesDirectoryPane(
                        state = state,
                        onSelectVoice = onSelectVoice,
                        onAuditionVoice = onAuditionVoice,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    HistoryDirectoryPane(
                        state = state,
                        onPlayPauseHistory = onPlayPauseHistory,
                        onLoadHistoryToEditor = onLoadHistoryToEditor,
                        onCopyHistoryText = onCopyHistoryText,
                        onExportHistoryMp3 = onExportHistoryMp3,
                        onDeleteHistory = onDeleteHistory,
                        onClearHistory = onClearHistory,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun VoicesDirectoryPane(
    state: MultiTtsUiState,
    onSelectVoice: (Voice) -> Unit,
    onAuditionVoice: (Voice) -> Unit,
    modifier: Modifier = Modifier
) {
    val studio = LocalStudioColors.current
    var search by remember { mutableStateOf("") }
    var genderFilter by remember { mutableStateOf("all") } // all | female | male
    var countryFilter by remember { mutableStateOf("Todos") }
    var showCountryMenu by remember { mutableStateOf(false) }

    val countries = remember(state.voices) {
        listOf("Todos") + state.voices.map { it.country }.distinct().sorted()
    }
    val voiceToTagMap = remember(state.voices, state.customTagMap) {
        DialogueParser.buildVoiceToTagMap(state.voices, state.customTagMap)
    }

    val filteredVoices = remember(state.voices, search, genderFilter, countryFilter) {
        val q = search.trim().lowercase()
        state.voices.filter { v ->
            val matchGender = genderFilter == "all" || v.gender == genderFilter
            val matchCountry = countryFilter == "Todos" || v.country == countryFilter
            val matchSearch = q.isEmpty() ||
                v.name.lowercase().contains(q) ||
                v.country.lowercase().contains(q) ||
                v.code.lowercase().contains(q)
            matchGender && matchCountry && matchSearch
        }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Buscar por nombre, país o código...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("voices_search_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = genderFilter == "all",
                onClick = { genderFilter = "all" },
                label = { Text("Todas") },
                modifier = Modifier.testTag("voices_filter_all")
            )
            FilterChip(
                selected = genderFilter == "female",
                onClick = { genderFilter = "female" },
                label = { Text("Femeninas") },
                modifier = Modifier.testTag("voices_filter_female")
            )
            FilterChip(
                selected = genderFilter == "male",
                onClick = { genderFilter = "male" },
                label = { Text("Masculinas") },
                modifier = Modifier.testTag("voices_filter_male")
            )

            Spacer(Modifier.weight(1f))

            Box {
                OutlinedButton(
                    onClick = { showCountryMenu = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("voices_country_dropdown")
                ) {
                    Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(countryFilter, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                }
                DropdownMenu(
                    expanded = showCountryMenu,
                    onDismissRequest = { showCountryMenu = false }
                ) {
                    countries.forEach { country ->
                        DropdownMenuItem(
                            text = {
                                val flag = if (country == "Todos") "" else "${SpanishVoicesCatalog.flagFor(country)} "
                                Text("$flag$country")
                            },
                            onClick = {
                                countryFilter = country
                                showCountryMenu = false
                            }
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filteredVoices, key = { it.code }) { voice ->
                val isSelected = state.selectedVoice.code == voice.code
                val isPlaying = state.auditionPlayingVoiceCode == voice.code
                val isLoading = state.auditionLoadingVoiceCode == voice.code
                val assignedTag = voiceToTagMap[voice.code]

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) MaterialTheme.colorScheme.primary else studio.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectVoice(voice) }
                        .testTag("voice_card_${voice.code}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(SpanishVoicesCatalog.flagFor(voice.country), style = MaterialTheme.typography.titleLarge)

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(voice.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (isSelected) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = "Seleccionada", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                }
                                assignedTag?.let { tag ->
                                    Surface(shape = RoundedCornerShape(6.dp), color = studio.dialogueContainer) {
                                        Text(
                                            tag,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = studio.dialoguePurple,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                "${voice.country} • ${if (voice.gender == "female") "Femenina" else "Masculina"} • ${voice.locale}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = { onAuditionVoice(voice) },
                            modifier = Modifier.testTag("audition_voice_${voice.code}")
                        ) {
                            when {
                                isLoading -> CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                isPlaying -> Icon(Icons.Default.Stop, contentDescription = "Detener muestra", tint = studio.danger)
                                else -> Icon(Icons.Default.PlayArrow, contentDescription = "Escuchar muestra de ${voice.name}")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryDirectoryPane(
    state: MultiTtsUiState,
    onPlayPauseHistory: (HistoryItem) -> Unit,
    onLoadHistoryToEditor: (String) -> Unit,
    onCopyHistoryText: (String) -> Unit,
    onExportHistoryMp3: (HistoryItem) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val studio = LocalStudioColors.current
    val dateFormatter = remember { SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text("Historial Reciente (${state.history.size})", style = MaterialTheme.typography.titleMedium)
            }
            if (state.history.isNotEmpty()) {
                TextButton(onClick = onClearHistory, modifier = Modifier.testTag("history_clear_all_button")) {
                    Text("Limpiar todo", color = studio.danger)
                }
            }
        }

        if (state.history.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f), modifier = Modifier.size(48.dp))
                Spacer(Modifier.size(8.dp))
                Text("Sin grabaciones en el historial", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Los audios exportados o sintetizados por lotes aparecerán aquí.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(state.history, key = { it.id }) { item ->
                val isPlaying = state.currentlyPlayingHistoryId == item.id
                val detectedFormat = TitleUtils.detectContentType(item.title ?: item.text)
                val badgeText = when (detectedFormat) {
                    ContentFormatType.DEBATE -> "DEBATE"
                    ContentFormatType.PODCAST -> "PODCAST"
                    ContentFormatType.GENERAL -> "AUDIO"
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, studio.cardBorder),
                    tonalElevation = 1.dp
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (detectedFormat == ContentFormatType.DEBATE) studio.dialogueContainer else MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        badgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (detectedFormat == ContentFormatType.DEBATE) studio.dialoguePurple else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = item.title?.ifBlank { null } ?: item.voiceName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = dateFormatter.format(Date(item.timestamp)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = item.text,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text(
                            text = "${SpanishVoicesCatalog.flagFor(item.country)} ${item.voiceName} • ${"%.2f".format(item.rate)}x • ${if (item.pitch >= 0) "+${item.pitch}Hz" else "${item.pitch}Hz"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onPlayPauseHistory(item) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(
                                    if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (isPlaying) "Pausar" else "Escuchar")
                            }

                            OutlinedButton(
                                onClick = { onLoadHistoryToEditor(item.text) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Input, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Al Editor")
                            }

                            IconButton(
                                onClick = { onCopyHistoryText(item.text) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copiar texto", modifier = Modifier.size(18.dp))
                            }

                            IconButton(
                                onClick = { onExportHistoryMp3(item) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = "Guardar MP3", modifier = Modifier.size(18.dp))
                            }

                            IconButton(
                                onClick = { onDeleteHistory(item.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Eliminar del historial", tint = studio.danger, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
