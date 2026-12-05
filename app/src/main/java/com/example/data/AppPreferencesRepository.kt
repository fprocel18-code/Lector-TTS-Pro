package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppThemeMode
import com.example.model.BatchFragment
import com.example.model.BatchFragmentStatus
import com.example.model.HistoryItem
import com.example.model.ReaderFontSize
import com.example.tts.SpanishVoicesCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

private val Context.multiTtsDataStore: DataStore<Preferences> by preferencesDataStore(name = "multitts_prefs")

class AppPreferencesRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val FONT_SIZE = stringPreferencesKey("reader_font_size")
        val SELECTED_VOICE_CODE = stringPreferencesKey("selected_voice_code")
        val CUSTOM_TAG_MAP = stringPreferencesKey("dialogue_custom_mappings")
        val CHARACTER_NAMES = stringPreferencesKey("character_names")
        val BATCH_FRAGMENTS = stringPreferencesKey("batch_fragments")
        val MASTER_TEXT = stringPreferencesKey("batch_master_text")
        val REPLACE_WITH_SPEAKER = booleanPreferencesKey("batch_replace_speaker")
        val BATCH_OUTPUT_TREE_URI = stringPreferencesKey("batch_output_tree_uri")
        val BATCH_OUTPUT_FOLDER_NAME = stringPreferencesKey("batch_output_folder_name")
        val BATCH_AUTO_DOWNLOAD = booleanPreferencesKey("batch_auto_download")
        val HISTORY_ITEMS = stringPreferencesKey("tts_history_items")
    }

    data class PersistedSnapshot(
        val theme: AppThemeMode,
        val fontSize: ReaderFontSize,
        val selectedVoiceCode: String,
        val customTagMap: Map<String, String>,
        val characterNames: Map<String, String>,
        val batchFragments: List<BatchFragment>,
        val masterText: String,
        val replaceWithSpeaker: Boolean,
        val batchOutputFolderUri: String?,
        val batchOutputFolderName: String?,
        val batchAutoDownloadEnabled: Boolean,
        val history: List<HistoryItem>
    )

    suspend fun loadSnapshot(): PersistedSnapshot = withContext(Dispatchers.IO) {
        val prefs = context.multiTtsDataStore.data.first()

        val theme = prefs[Keys.THEME]?.let { raw ->
            runCatching { AppThemeMode.valueOf(raw) }.getOrNull()
        } ?: AppThemeMode.DARK

        val fontSize = prefs[Keys.FONT_SIZE]?.let { raw ->
            runCatching { ReaderFontSize.valueOf(raw) }.getOrNull()
        } ?: ReaderFontSize.LG

        val selectedVoiceCode = prefs[Keys.SELECTED_VOICE_CODE] ?: "es-MX-JorgeNeural"

        val customTagMap: Map<String, String> = prefs[Keys.CUSTOM_TAG_MAP]?.let { raw ->
            runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrNull()
        } ?: emptyMap()

        val characterNames: Map<String, String> = prefs[Keys.CHARACTER_NAMES]?.let { raw ->
            runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrNull()
        } ?: SpanishVoicesCatalog.defaultCharacterNames

        val batchFragments: List<BatchFragment> = prefs[Keys.BATCH_FRAGMENTS]?.let { raw ->
            runCatching { json.decodeFromString<List<BatchFragment>>(raw) }.getOrNull()
        }?.mapIndexed { idx, frag ->
            frag.copy(
                label = com.example.utils.DialogueParser.getFragmentLabel(idx),
                status = if (frag.status == BatchFragmentStatus.SYNTHESIZING) BatchFragmentStatus.IDLE else frag.status
            )
        }?.takeIf { it.isNotEmpty() } ?: listOf(
            BatchFragment(id = "frag-${System.currentTimeMillis()}-0", label = "A", text = ""),
            BatchFragment(id = "frag-${System.currentTimeMillis()}-1", label = "B", text = "")
        )

        val masterText = prefs[Keys.MASTER_TEXT] ?: ""
        val replaceWithSpeaker = prefs[Keys.REPLACE_WITH_SPEAKER] ?: false
        val savedFolderUri = prefs[Keys.BATCH_OUTPUT_TREE_URI]
        val hasPersistedGrant = savedFolderUri != null && context.contentResolver.persistedUriPermissions.any {
            it.uri.toString() == savedFolderUri && it.isWritePermission
        }
        val batchOutputFolderUri = if (hasPersistedGrant) savedFolderUri else null
        val batchOutputFolderName = if (hasPersistedGrant) prefs[Keys.BATCH_OUTPUT_FOLDER_NAME] else null
        val batchAutoDownloadEnabled = prefs[Keys.BATCH_AUTO_DOWNLOAD] ?: true

        val history: List<HistoryItem> = prefs[Keys.HISTORY_ITEMS]?.let { raw ->
            runCatching { json.decodeFromString<List<HistoryItem>>(raw) }.getOrNull()
        } ?: emptyList()

        PersistedSnapshot(
            theme = theme,
            fontSize = fontSize,
            selectedVoiceCode = selectedVoiceCode,
            customTagMap = customTagMap,
            characterNames = characterNames,
            batchFragments = batchFragments,
            masterText = masterText,
            replaceWithSpeaker = replaceWithSpeaker,
            batchOutputFolderUri = batchOutputFolderUri,
            batchOutputFolderName = batchOutputFolderName,
            batchAutoDownloadEnabled = batchAutoDownloadEnabled,
            history = history
        )
    }

    suspend fun saveTheme(theme: AppThemeMode) {
        context.multiTtsDataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun saveFontSize(fontSize: ReaderFontSize) {
        context.multiTtsDataStore.edit { it[Keys.FONT_SIZE] = fontSize.name }
    }

    suspend fun saveSelectedVoice(code: String) {
        context.multiTtsDataStore.edit { it[Keys.SELECTED_VOICE_CODE] = code }
    }

    suspend fun saveCustomTagMap(map: Map<String, String>) {
        context.multiTtsDataStore.edit { it[Keys.CUSTOM_TAG_MAP] = json.encodeToString(map) }
    }

    suspend fun saveCharacterNames(names: Map<String, String>) {
        context.multiTtsDataStore.edit { it[Keys.CHARACTER_NAMES] = json.encodeToString(names) }
    }

    suspend fun saveBatchFragments(fragments: List<BatchFragment>) {
        val compact = fragments.map {
            BatchFragment(
                id = it.id,
                label = it.label,
                text = it.text,
                status = if (it.status == BatchFragmentStatus.COMPLETED && it.audioFilePath != null) {
                    BatchFragmentStatus.COMPLETED
                } else BatchFragmentStatus.IDLE,
                progressText = it.progressText,
                audioFilePath = it.audioFilePath
            )
        }
        context.multiTtsDataStore.edit { it[Keys.BATCH_FRAGMENTS] = json.encodeToString(compact) }
    }

    suspend fun saveMasterText(text: String) {
        context.multiTtsDataStore.edit { it[Keys.MASTER_TEXT] = text }
    }

    suspend fun saveReplaceWithSpeaker(enabled: Boolean) {
        context.multiTtsDataStore.edit { it[Keys.REPLACE_WITH_SPEAKER] = enabled }
    }

    suspend fun saveBatchOutputFolder(uriString: String?, folderName: String?) {
        context.multiTtsDataStore.edit { prefs ->
            if (uriString.isNullOrBlank()) {
                prefs.remove(Keys.BATCH_OUTPUT_TREE_URI)
                prefs.remove(Keys.BATCH_OUTPUT_FOLDER_NAME)
            } else {
                prefs[Keys.BATCH_OUTPUT_TREE_URI] = uriString
                prefs[Keys.BATCH_OUTPUT_FOLDER_NAME] = folderName ?: "Carpeta seleccionada"
            }
        }
    }

    suspend fun saveBatchAutoDownload(enabled: Boolean) {
        context.multiTtsDataStore.edit { it[Keys.BATCH_AUTO_DOWNLOAD] = enabled }
    }

    suspend fun saveHistory(history: List<HistoryItem>) {
        context.multiTtsDataStore.edit { it[Keys.HISTORY_ITEMS] = json.encodeToString(history.take(50)) }
    }

    fun getTtsCacheDir(): File {
        val dir = File(context.cacheDir, "tts_audio")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    suspend fun writeTempAudioFile(fileName: String, bytes: ByteArray): String = withContext(Dispatchers.IO) {
        val file = File(getTtsCacheDir(), fileName)
        FileOutputStream(file).use { it.write(bytes) }
        file.absolutePath
    }

    suspend fun mergeAudioFiles(sourcePaths: List<String>, outputFileName: String): String = withContext(Dispatchers.IO) {
        val outFile = File(getTtsCacheDir(), outputFileName)
        FileOutputStream(outFile).use { fos ->
            for (path in sourcePaths) {
                val src = File(path)
                if (src.exists()) {
                    src.inputStream().use { it.copyTo(fos) }
                }
            }
        }
        outFile.absolutePath
    }

    suspend fun exportFileToUri(sourceFilePath: String, destinationUri: Uri): Boolean = withContext(Dispatchers.IO) {
        val src = File(sourceFilePath)
        if (!src.exists()) return@withContext false
        context.contentResolver.openOutputStream(destinationUri)?.use { out ->
            src.inputStream().use { input ->
                input.copyTo(out)
            }
            true
        } ?: false
    }

    suspend fun resolveTreeFolderDisplayName(treeUri: Uri): String = withContext(Dispatchers.IO) {
        runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
                } else null
            }
        }.getOrNull()
            ?: treeUri.lastPathSegment?.substringAfterLast(':')?.ifBlank { null }
            ?: "Carpeta seleccionada"
    }

    suspend fun saveFileToTreeFolder(
        treeUriString: String,
        sourceFilePath: String,
        targetDisplayName: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val src = File(sourceFilePath)
            require(src.exists()) { "El archivo de audio temporal no existe." }

            val treeUri = Uri.parse(treeUriString)
            val resolver = context.contentResolver
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)

            var existingDocUri: Uri? = null
            runCatching {
                resolver.query(
                    childrenUri,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    while (cursor.moveToNext()) {
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                        if (name == targetDisplayName && idIdx >= 0) {
                            val docId = cursor.getString(idIdx)
                            existingDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            break
                        }
                    }
                }
            }

            // Delete existing file with same name if present so SAF won't append " (1)"
            existingDocUri?.let { oldUri ->
                runCatching { DocumentsContract.deleteDocument(resolver, oldUri) }
            }

            val destUri = DocumentsContract.createDocument(
                resolver,
                parentDocUri,
                "audio/mpeg",
                targetDisplayName
            ) ?: error("No se pudo crear $targetDisplayName en la carpeta seleccionada.")

            resolver.openOutputStream(destUri)?.use { out ->
                src.inputStream().use { input ->
                    input.copyTo(out)
                }
            } ?: error("No se pudo escribir en $targetDisplayName.")

            targetDisplayName
        }
    }

    fun clearCachedAudioFiles() {
        getTtsCacheDir().listFiles()?.forEach { it.delete() }
    }
}
