package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DocumentType
import com.example.model.LoadedDocument
import com.example.ui.theme.LocalStudioColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EpubChapterSection(
    doc: LoadedDocument?,
    isLoading: Boolean,
    loadingStatus: String,
    error: String?,
    selectedChapterIndex: Int,
    selectedIndices: List<Int>,
    isMultiSelectMode: Boolean,
    isSchemeOpen: Boolean,
    includeChapterHeaders: Boolean,
    searchFilter: String,
    onPickDocument: () -> Unit,
    onCloseDocument: () -> Unit,
    onToggleMultiSelect: (Boolean) -> Unit,
    onToggleSchemeOpen: () -> Unit,
    onSearchFilterChange: (String) -> Unit,
    onSelectChapter: (Int) -> Unit,
    onSelectAll: () -> Unit,
    onDeselectAll: () -> Unit,
    onToggleIncludeHeaders: (Boolean) -> Unit,
    onApplyRange: (Int, Int) -> Unit,
    onLoadMultiChapters: () -> Unit,
    modifier: Modifier = Modifier
) {
    val studio = LocalStudioColors.current
    var rangeStartInput by rememberSaveable(doc?.fileName) { mutableStateOf("1") }
    var rangeEndInput by rememberSaveable(doc?.fileName) {
        mutableStateOf(minOf(3, doc?.chapters?.size ?: 1).coerceAtLeast(1).toString())
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, studio.cardBorder),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header + Upload button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (doc?.type == DocumentType.PDF) studio.dangerContainer else MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Icon(
                            imageVector = if (doc?.type == DocumentType.PDF) Icons.Default.Description else Icons.Default.Book,
                            contentDescription = null,
                            tint = if (doc?.type == DocumentType.PDF) studio.danger else MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(9.dp)
                                .size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Carga de Libros (EPUB / PDF)",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (doc != null) {
                                "${doc.title}${doc.totalPages?.let { " ($it págs)" } ?: ""}"
                            } else {
                                "Extrae automáticamente capítulos e índice"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (doc == null) {
                    Button(
                        onClick = onPickDocument,
                        enabled = !isLoading,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("upload_doc_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("Cargando...")
                        } else {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Subir EPUB/PDF")
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = onPickDocument,
                            enabled = !isLoading,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("change_doc_button")
                        ) {
                            Text("Cambiar", style = MaterialTheme.typography.labelMedium)
                        }
                        IconButton(
                            onClick = onCloseDocument,
                            modifier = Modifier.testTag("close_doc_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Cerrar documento")
                        }
                    }
                }
            }

            if (isLoading && loadingStatus.isNotBlank()) {
                Text(
                    text = loadingStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Multi-chapter mode toggle
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = studio.subtleSurface,
                border = BorderStroke(1.dp, studio.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleMultiSelect(!isMultiSelectMode) }
                    .testTag("multi_chapter_toggle")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = isMultiSelectMode,
                        onCheckedChange = onToggleMultiSelect
                    )
                    Icon(Icons.Default.Layers, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Unir múltiples capítulos en el editor", style = MaterialTheme.typography.labelLarge)
                        Text(
                            if (isMultiSelectMode) "Marca varios capítulos abajo para combinarlos" else "Actívalo para unir varios capítulos seguidos",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (error != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = studio.dangerContainer,
                    border = BorderStroke(1.dp, studio.danger.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = studio.danger,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (doc != null) {
                val activeChapter = doc.chapters.getOrNull(selectedChapterIndex)
                // Active chapter controls bar
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, studio.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isMultiSelectMode) {
                                    "${selectedIndices.size} cap(s) seleccionados"
                                } else {
                                    "Cap. ${selectedChapterIndex + 1}/${doc.chapters.size}: ${activeChapter?.title.orEmpty()}"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onToggleSchemeOpen,
                                modifier = Modifier.testTag("toggle_scheme_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(" Esquema (${doc.chapters.size})", style = MaterialTheme.typography.labelMedium)
                                Icon(
                                    if (isSchemeOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        if (!isMultiSelectMode) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onSelectChapter(selectedChapterIndex - 1) },
                                    enabled = selectedChapterIndex > 0,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("prev_chapter_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null)
                                    Text("Anterior")
                                }
                                Button(
                                    onClick = { onSelectChapter(selectedChapterIndex + 1) },
                                    enabled = selectedChapterIndex < doc.chapters.lastIndex,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("next_chapter_button")
                                ) {
                                    Text("Siguiente")
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = isSchemeOpen) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = searchFilter,
                            onValueChange = onSearchFilterChange,
                            placeholder = { Text("Buscar capítulo o pág...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chapter_search_input")
                        )

                        if (isMultiSelectMode) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedButton(onClick = onSelectAll) { Text("Todos") }
                                        OutlinedButton(onClick = onDeselectAll) { Text("Limpiar") }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(checked = includeChapterHeaders, onCheckedChange = onToggleIncludeHeaders)
                                            Text("Títulos (=== Cap ===)", style = MaterialTheme.typography.bodySmall)
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = rangeStartInput,
                                            onValueChange = { rangeStartInput = it.filter(Char::isDigit) },
                                            label = { Text("Del") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = rangeEndInput,
                                            onValueChange = { rangeEndInput = it.filter(Char::isDigit) },
                                            label = { Text("Al") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            onClick = {
                                                onApplyRange(
                                                    rangeStartInput.toIntOrNull() ?: 1,
                                                    rangeEndInput.toIntOrNull() ?: doc.chapters.size
                                                )
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("Rango")
                                        }
                                    }
                                }
                            }
                        }

                        val query = searchFilter.trim().lowercase()
                        val filtered = doc.chapters.filter { chap ->
                            query.isEmpty() ||
                                chap.title.lowercase().contains(query) ||
                                "cap. ${chap.index + 1}".contains(query) ||
                                "capitulo ${chap.index + 1}".contains(query) ||
                                (chap.startPage != null && "pag ${chap.startPage}".contains(query))
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            filtered.take(60).forEach { chap ->
                                val isMultiSelected = chap.index in selectedIndices
                                val isSingleActive = chap.index == selectedChapterIndex
                                val highlighted = if (isMultiSelectMode) isMultiSelected else isSingleActive
                                val words = chap.text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }

                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (highlighted) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    } else {
                                        studio.subtleSurface
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else studio.cardBorder
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = minOf(chap.level * 10, 24).dp)
                                        .clickable { onSelectChapter(chap.index) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (isMultiSelectMode) {
                                            Icon(
                                                imageVector = if (isMultiSelected) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else {
                                            Surface(
                                                shape = CircleShape,
                                                color = if (isSingleActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                                            ) {
                                                Text(
                                                    text = "${chap.index + 1}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isSingleActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                        }

                                        Text(
                                            text = "Cap. ${chap.index + 1}: ${chap.title}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )

                                        Column(horizontalAlignment = Alignment.End) {
                                            if (chap.startPage != null) {
                                                Text(
                                                    text = if (chap.startPage == chap.endPage) "Pág. ${chap.startPage}" else "Págs. ${chap.startPage}-${chap.endPage}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            Text(
                                                text = "$words pal.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        if (!isMultiSelectMode && isSingleActive) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                            if (filtered.size > 60) {
                                Text(
                                    "Mostrando los primeros 60 capítulos. Usa el buscador para filtrar.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (isMultiSelectMode && selectedIndices.isNotEmpty()) {
                            HorizontalDivider(color = studio.cardBorder)
                            Button(
                                onClick = onLoadMultiChapters,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("load_multi_chapters_button")
                            ) {
                                Text("Cargar ${selectedIndices.size} capítulo(s) al Editor")
                            }
                        }
                    }
                }

                if (!isMultiSelectMode && selectedChapterIndex < doc.chapters.lastIndex) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "Siguiente: ${doc.chapters[selectedChapterIndex + 1].title}",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = { onSelectChapter(selectedChapterIndex + 1) },
                                modifier = Modifier.testTag("quick_next_chapter_button")
                            ) {
                                Text("Cargar siguiente")
                            }
                        }
                    }
                }
            }
        }
    }
}
