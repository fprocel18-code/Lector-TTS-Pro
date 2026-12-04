package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.Voice
import com.example.tts.SpanishVoicesCatalog
import com.example.ui.theme.LocalStudioColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DialogueVoiceManagerDialog(
    voices: List<Voice>,
    customTagMap: Map<String, String>,
    characterNames: Map<String, String>,
    managedTags: List<String>,
    auditionPlayingVoiceCode: String?,
    auditionLoadingVoiceCode: String?,
    onUpdateVoice: (tag: String, voiceCode: String) -> Unit,
    onUpdateCharacterName: (tag: String, name: String) -> Unit,
    onAddCharacter: () -> Unit,
    onRemoveCharacter: (tag: String) -> Unit,
    onResetDefaults: () -> Unit,
    onAuditionVoice: (voice: Voice, sampleText: String) -> Unit,
    onCopyTag: (tag: String) -> Unit,
    onInsertExampleDialogue: () -> Unit,
    onClose: () -> Unit
) {
    val studio = LocalStudioColors.current
    var copiedTag by remember { mutableStateOf<String?>(null) }

    fun assignedVoiceFor(tag: String): Voice {
        val code = customTagMap[tag]
        if (code != null) {
            voices.find { it.code == code }?.let { return it }
        }
        return when (tag) {
            "narrator" -> voices.find { it.code == "es-MX-JorgeNeural" } ?: voices.first()
            "{{@dlg1}}" -> voices.find { it.code == "es-MX-JorgeNeural" } ?: voices.first()
            "{{@dlg2}}" -> voices.find { it.code == "es-ES-AlvaroNeural" } ?: voices[1]
            "{{@dlg3}}" -> voices.find { it.code == "es-MX-DaliaNeural" } ?: voices[2]
            "{{@dlg4}}" -> voices.find { it.code == "es-CO-GonzaloNeural" } ?: voices[3]
            "{{@dlg5}}" -> voices.find { it.code == "es-PE-CamilaNeural" } ?: voices[4]
            else -> {
                val num = tag.replace(Regex("\\D"), "").toIntOrNull() ?: 1
                voices[num % voices.size]
            }
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 720.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, studio.cardBorder),
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Surface(
                    color = studio.dialogueContainer,
                    border = BorderStroke(1.dp, studio.dialoguePurple.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.Group, contentDescription = null, tint = studio.dialoguePurple)
                            Column {
                                Text("Asignador de Voces de Diálogo", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Configura qué voz lee cada personaje y los títulos",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = onClose, modifier = Modifier.testTag("close_dialogue_modal_button")) {
                            Icon(Icons.Default.Close, contentDescription = "Cerrar")
                        }
                    }
                }

                // Info banner
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Text(
                        "Usa {{@dlg1}}, {{@dlg2}}, {{@Jorge}}, o inicia líneas con \"Gerardo:\" para alternar voces automáticamente.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider(color = studio.cardBorder)

                LazyColumn(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Narrator / Titles special card
                    item(key = "narrator_card") {
                        val narratorVoice = assignedVoiceFor("narrator")
                        val narratorName = characterNames["narrator"] ?: "Narrador / Títulos"
                        DialogueCharacterCard(
                            tagLabel = "[Sin etiqueta / Títulos]",
                            isNarrator = true,
                            characterName = narratorName,
                            assignedVoice = narratorVoice,
                            voices = voices,
                            isCopied = false,
                            canRemove = false,
                            isPlaying = auditionPlayingVoiceCode == narratorVoice.code,
                            isLoading = auditionLoadingVoiceCode == narratorVoice.code,
                            onCopyTag = null,
                            onNameChange = { onUpdateCharacterName("narrator", it) },
                            onVoiceChange = { onUpdateVoice("narrator", it) },
                            onAudition = {
                                onAuditionVoice(
                                    narratorVoice,
                                    "Hola, soy $narratorName. Esta es una muestra de mi voz para títulos y narración."
                                )
                            },
                            onRemove = {}
                        )
                    }

                    items(managedTags, key = { it }) { tag ->
                        val voice = assignedVoiceFor(tag)
                        val name = characterNames[tag]
                            ?: SpanishVoicesCatalog.defaultCharacterNames[tag]
                            ?: "Personaje ${tag.replace(Regex("\\D"), "")}"
                        DialogueCharacterCard(
                            tagLabel = tag,
                            isNarrator = false,
                            characterName = name,
                            assignedVoice = voice,
                            voices = voices,
                            isCopied = copiedTag == tag,
                            canRemove = managedTags.size > 2,
                            isPlaying = auditionPlayingVoiceCode == voice.code,
                            isLoading = auditionLoadingVoiceCode == voice.code,
                            onCopyTag = {
                                onCopyTag(tag)
                                copiedTag = tag
                            },
                            onNameChange = { onUpdateCharacterName(tag, it) },
                            onVoiceChange = { onUpdateVoice(tag, it) },
                            onAudition = {
                                onAuditionVoice(
                                    voice,
                                    "Hola, soy $name. Esta es una muestra de mi voz para los diálogos."
                                )
                            },
                            onRemove = { onRemoveCharacter(tag) }
                        )
                    }
                }

                HorizontalDivider(color = studio.cardBorder)

                // Footer actions
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onAddCharacter,
                        modifier = Modifier.testTag("add_dialogue_character_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" Añadir (dlg${managedTags.size + 1})")
                    }
                    TextButton(
                        onClick = onResetDefaults,
                        modifier = Modifier.testTag("reset_dialogue_defaults_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" Restablecer")
                    }
                    OutlinedButton(
                        onClick = onInsertExampleDialogue,
                        modifier = Modifier.testTag("insert_example_dialogue_button")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" Diálogo de Prueba")
                    }
                    Button(
                        onClick = onClose,
                        colors = ButtonDefaults.buttonColors(containerColor = studio.dialoguePurple),
                        modifier = Modifier.testTag("save_close_dialogue_button")
                    ) {
                        Text("Guardar y Cerrar")
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogueCharacterCard(
    tagLabel: String,
    isNarrator: Boolean,
    characterName: String,
    assignedVoice: Voice,
    voices: List<Voice>,
    isCopied: Boolean,
    canRemove: Boolean,
    isPlaying: Boolean,
    isLoading: Boolean,
    onCopyTag: (() -> Unit)?,
    onNameChange: (String) -> Unit,
    onVoiceChange: (String) -> Unit,
    onAudition: () -> Unit,
    onRemove: () -> Unit
) {
    val studio = LocalStudioColors.current
    var dropdownExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isNarrator) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f) else studio.subtleSurface,
        border = BorderStroke(
            1.dp,
            if (isNarrator) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else studio.cardBorder
        )
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (onCopyTag != null) {
                    OutlinedButton(onClick = onCopyTag) {
                        Icon(
                            if (isCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                            contentDescription = "Copiar etiqueta",
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(tagLabel, style = MaterialTheme.typography.labelMedium)
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            tagLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(
                        onClick = onAudition,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else if (isPlaying) {
                            Icon(Icons.Default.Stop, contentDescription = "Detener", tint = studio.danger, modifier = Modifier.size(16.dp))
                            Text(" Detener")
                        } else {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Escuchar", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Text(" Escuchar")
                        }
                    }

                    if (canRemove) {
                        IconButton(onClick = onRemove) {
                            Icon(Icons.Default.Delete, contentDescription = "Eliminar personaje", tint = studio.danger)
                        }
                    }
                }
            }

            OutlinedTextField(
                value = characterName,
                onValueChange = onNameChange,
                label = { Text("Nombre") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { dropdownExpanded = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    val flag = SpanishVoicesCatalog.flagFor(assignedVoice.country)
                    Text(
                        text = "$flag ${assignedVoice.country} - ${assignedVoice.name} (${if (assignedVoice.gender == "male") "Hombre" else "Mujer"})",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Default.ExpandMore, contentDescription = "Cambiar voz")
                }

                DropdownMenu(
                    expanded = dropdownExpanded,
                    onDismissRequest = { dropdownExpanded = false },
                    modifier = Modifier.heightIn(max = 320.dp)
                ) {
                    voices.forEach { v ->
                        val vFlag = SpanishVoicesCatalog.flagFor(v.country)
                        DropdownMenuItem(
                            text = {
                                Text("$vFlag ${v.country} - ${v.name} (${if (v.gender == "male") "H" else "M"})")
                            },
                            onClick = {
                                onVoiceChange(v.code)
                                dropdownExpanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}
