package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.ImageNotSupported
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalStudioColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextReplaceDrawer(
    hasText: Boolean,
    undoCount: Int,
    feedbackMessage: String?,
    onReplaceAll: (search: String, replace: String, caseSensitive: Boolean) -> Unit,
    onDeleteAll: (target: String, wholeWordOnly: Boolean) -> Unit,
    onUndo: () -> Unit,
    onCleanSsml: () -> Unit,
    onCleanParentheses: () -> Unit,
    onCleanImages: () -> Unit,
    onCleanSpaces: () -> Unit,
    modifier: Modifier = Modifier
) {
    val studio = LocalStudioColors.current
    var searchTarget by rememberSaveable { mutableStateOf("") }
    var replaceWith by rememberSaveable { mutableStateOf("") }
    var caseSensitive by rememberSaveable { mutableStateOf(false) }

    var deleteTarget by rememberSaveable { mutableStateOf("") }
    var wholeWordOnly by rememberSaveable { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, studio.cardBorder),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FindReplace,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "BUSCAR, REEMPLAZAR Y LIMPIAR",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (undoCount > 0) {
                    OutlinedButton(
                        onClick = onUndo,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("replace_undo_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Deshacer", modifier = Modifier.size(16.dp))
                        Text(" Deshacer ($undoCount)", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            AnimatedVisibility(visible = feedbackMessage != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = studio.successContainer,
                    border = BorderStroke(1.dp, studio.success.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = studio.success, modifier = Modifier.size(16.dp))
                        Text(feedbackMessage.orEmpty(), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            // Replace section
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = studio.subtleSurface,
                border = BorderStroke(1.dp, studio.cardBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Reemplazar Palabras",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = searchTarget,
                        onValueChange = { searchTarget = it },
                        label = { Text("Buscar palabra o frase") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("replace_search_input")
                    )
                    OutlinedTextField(
                        value = replaceWith,
                        onValueChange = { replaceWith = it },
                        label = { Text("Reemplazar con") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("replace_target_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = caseSensitive, onCheckedChange = { caseSensitive = it })
                            Text("Mayúsculas", style = MaterialTheme.typography.bodySmall)
                        }
                        Button(
                            onClick = { onReplaceAll(searchTarget, replaceWith, caseSensitive) },
                            enabled = hasText && searchTarget.isNotBlank(),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("replace_all_button")
                        ) {
                            Icon(Icons.Default.FindReplace, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(" Reemplazar Todo")
                        }
                    }
                }
            }

            // Delete section
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = studio.subtleSurface,
                border = BorderStroke(1.dp, studio.cardBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Eliminar Palabras o Patrón",
                        style = MaterialTheme.typography.labelLarge,
                        color = studio.danger
                    )
                    OutlinedTextField(
                        value = deleteTarget,
                        onValueChange = { deleteTarget = it },
                        label = { Text("Ej. {{2000}}, (Risas), palabra...") },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_pattern_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = wholeWordOnly, onCheckedChange = { wholeWordOnly = it })
                            Text("Palabra completa", style = MaterialTheme.typography.bodySmall)
                        }
                        Button(
                            onClick = { onDeleteAll(deleteTarget, wholeWordOnly) },
                            enabled = hasText && deleteTarget.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = studio.danger),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("delete_all_button")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(" Eliminar Todo")
                        }
                    }
                }
            }

            HorizontalDivider(color = studio.cardBorder)

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Text("Filtros Rápidos de Limpieza", style = MaterialTheme.typography.labelMedium)
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = false,
                    onClick = onCleanSsml,
                    enabled = hasText,
                    label = { Text("Limpiar Pausas SSML") },
                    modifier = Modifier.testTag("clean_ssml_chip")
                )
                FilterChip(
                    selected = false,
                    onClick = onCleanParentheses,
                    enabled = hasText,
                    label = { Text("Limpiar (...)") },
                    modifier = Modifier.testTag("clean_parens_chip")
                )
                FilterChip(
                    selected = false,
                    onClick = onCleanImages,
                    enabled = hasText,
                    leadingIcon = { Icon(Icons.Default.ImageNotSupported, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    label = { Text("Borrar [IMAGEN: ...]") },
                    modifier = Modifier.testTag("clean_images_chip")
                )
                FilterChip(
                    selected = false,
                    onClick = onCleanSpaces,
                    enabled = hasText,
                    label = { Text("Normalizar Espacios") },
                    modifier = Modifier.testTag("clean_spaces_chip")
                )
            }
        }
    }
}
