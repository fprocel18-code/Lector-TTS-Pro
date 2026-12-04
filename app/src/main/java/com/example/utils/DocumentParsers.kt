package com.example.utils

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.DocumentChapter
import com.example.model.DocumentType
import com.example.model.LoadedDocument
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import kotlin.math.max
import kotlin.math.min

object DocumentParsers {

    suspend fun parseUri(context: Context, uri: Uri): LoadedDocument = withContext(Dispatchers.IO) {
        val fileName = queryDisplayName(context, uri) ?: "documento"
        val lower = fileName.lowercase()
        val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()

        when {
            lower.endsWith(".epub") || mime.contains("epub") -> parseEpubUri(context, uri, fileName)
            lower.endsWith(".pdf") || mime.contains("pdf") -> parsePdfUri(context, uri, fileName)
            else -> throw IllegalArgumentException("Formato no soportado. Selecciona un archivo .epub o .pdf")
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseEpubUri(context: Context, uri: Uri, fileName: String): LoadedDocument {
        val entries = mutableMapOf<String, ByteArray>()
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ZipInputStream(stream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val buffer = ByteArray(8192)
                        val out = ByteArrayOutputStream()
                        var read = zis.read(buffer)
                        while (read != -1) {
                            out.write(buffer, 0, read)
                            read = zis.read(buffer)
                        }
                        entries[entry.name] = out.toByteArray()
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } ?: throw IllegalStateException("No se pudo abrir el archivo EPUB.")

        val containerBytes = entries["META-INF/container.xml"]
            ?: throw IllegalStateException("El archivo EPUB es inválido (no se encontró META-INF/container.xml).")

        val containerDoc = Jsoup.parse(containerBytes.toString(Charsets.UTF_8), "", Parser.xmlParser())
        val opfPath = containerDoc.selectFirst("rootfile")?.attr("full-path")?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: throw IllegalStateException("No se pudo localizar la ruta del archivo OPF en el paquete EPUB.")

        val opfBytes = entries[opfPath]
            ?: throw IllegalStateException("No se encontró el archivo OPF en la ruta: $opfPath")

        val opfDir = if (opfPath.contains("/")) opfPath.substring(0, opfPath.lastIndexOf("/") + 1) else ""
        val opfDoc = Jsoup.parse(opfBytes.toString(Charsets.UTF_8), "", Parser.xmlParser())

        val bookTitle = opfDoc.select("title").firstOrNull()?.text()?.trim()?.takeIf { it.isNotEmpty() }
            ?: fileName.replace(Regex("\\.epub$", RegexOption.IGNORE_CASE), "")
        val bookAuthor = opfDoc.select("creator").firstOrNull()?.text()?.trim()?.takeIf { it.isNotEmpty() }
            ?: "Autor desconocido"

        data class ManifestItem(val href: String, val mediaType: String)
        val manifestMap = mutableMapOf<String, ManifestItem>()
        for (item in opfDoc.select("manifest > item, item")) {
            val id = item.attr("id")
            val href = item.attr("href")
            val mediaType = item.attr("media-type")
            if (id.isNotBlank() && href.isNotBlank()) {
                manifestMap[id] = ManifestItem(href, mediaType)
            }
        }

        val spineIds = opfDoc.select("spine > itemref, itemref")
            .mapNotNull { it.attr("idref").takeIf { id -> id.isNotBlank() } }

        var ncxHref: String? = null
        val ncxId = opfDoc.selectFirst("spine")?.attr("toc")
        if (!ncxId.isNullOrBlank() && manifestMap.containsKey(ncxId)) {
            ncxHref = manifestMap[ncxId]?.href
        } else {
            ncxHref = manifestMap.values.firstOrNull { it.mediaType == "application/x-dtbncx+xml" }?.href
        }

        data class TocEntry(val title: String, val href: String)
        val tocEntries = mutableListOf<TocEntry>()
        if (!ncxHref.isNullOrBlank()) {
            val fullNcxPath = resolveZipPath(opfDir, ncxHref)
            entries[fullNcxPath]?.let { ncxBytes ->
                val ncxDoc = Jsoup.parse(ncxBytes.toString(Charsets.UTF_8), "", Parser.xmlParser())
                for (np in ncxDoc.select("navPoint")) {
                    val t = np.selectFirst("navLabel > text, text")?.text()?.trim()
                    val src = np.selectFirst("content")?.attr("src")?.trim()
                    if (!t.isNullOrBlank() && !src.isNullOrBlank()) {
                        tocEntries.add(TocEntry(t, src))
                    }
                }
            }
        }

        val chapters = mutableListOf<DocumentChapter>()
        var chapterIndex = 0
        for (spineId in spineIds) {
            val item = manifestMap[spineId] ?: continue
            val fullPath = resolveZipPath(opfDir, item.href)
            val htmlBytes = entries[fullPath] ?: continue
            val (inlineTitle, cleanText) = extractTextFromHtml(htmlBytes.toString(Charsets.UTF_8))
            if (cleanText.trim().length < 5) continue

            val cleanItemHref = item.href.substringBefore("#")
            val matchingToc = tocEntries.firstOrNull { entry ->
                val cleanEntryHref = entry.href.substringBefore("#")
                cleanEntryHref.contains(cleanItemHref) || cleanItemHref.contains(cleanEntryHref)
            }
            val title = matchingToc?.title
                ?: inlineTitle.takeIf { it.isNotBlank() }
                ?: "Capítulo ${chapterIndex + 1}"

            chapters.add(
                DocumentChapter(
                    id = "epub-chap-$chapterIndex-$spineId",
                    title = title,
                    text = cleanText,
                    index = chapterIndex
                )
            )
            chapterIndex++
        }

        if (chapters.isEmpty()) {
            throw IllegalStateException("No se pudo extraer contenido de texto legible del archivo EPUB.")
        }

        return LoadedDocument(
            type = DocumentType.EPUB,
            title = bookTitle,
            author = bookAuthor,
            chapters = chapters,
            fileName = fileName
        )
    }

    private fun resolveZipPath(baseDir: String, relativePath: String): String {
        val cleanPath = relativePath.substringBefore("#").substringBefore("?")
        val combined = baseDir + cleanPath
        val stack = ArrayDeque<String>()
        for (part in combined.split("/")) {
            when (part) {
                "", "." -> Unit
                ".." -> if (stack.isNotEmpty()) stack.removeLast()
                else -> stack.addLast(part)
            }
        }
        return stack.joinToString("/")
    }

    private fun extractTextFromHtml(html: String): Pair<String, String> {
        val doc = Jsoup.parse(html)
        doc.select("script, style, head, svg, noscript").remove()
        val inlineTitle = doc.select("h1, h2, h3, title").firstOrNull()?.text()?.trim().orEmpty()

        val blockTags = listOf("p", "div", "h1", "h2", "h3", "h4", "h5", "h6", "li", "section", "article", "blockquote", "br")
        for (tag in blockTags) {
            for (el in doc.select(tag)) {
                el.prependText("\n\n")
                el.appendText("\n\n")
            }
        }

        val rawText = doc.body()?.wholeText() ?: doc.wholeText()
        val cleanLines = rawText
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        return inlineTitle to cleanLines.joinToString("\n\n")
    }

    private fun parsePdfUri(context: Context, uri: Uri, fileName: String): LoadedDocument {
        PDFBoxResourceLoader.init(context.applicationContext)

        context.contentResolver.openInputStream(uri)?.use { stream ->
            PDDocument.load(stream).use { doc ->
                val numPages = doc.numberOfPages
                if (numPages <= 0) {
                    throw IllegalStateException("El archivo PDF no contiene páginas legibles.")
                }

                val info = doc.documentInformation
                val bookTitle = info?.title?.trim()?.takeIf { it.length > 1 }
                    ?: fileName.replace(Regex("\\.pdf$", RegexOption.IGNORE_CASE), "")
                val bookAuthor = info?.author?.trim()?.takeIf { it.length > 1 }
                    ?: "Autor desconocido"

                val stripper = PDFTextStripper()
                val pageTexts = ArrayList<Pair<Int, String>>(numPages)
                for (p in 1..numPages) {
                    stripper.startPage = p
                    stripper.endPage = p
                    val raw = runCatching { stripper.getText(doc) }.getOrDefault("")
                    val clean = raw
                        .split("\n")
                        .joinToString("\n") { it.trim() }
                        .replace(Regex("\\n{3,}"), "\n\n")
                        .trim()
                    pageTexts.add(p to clean)
                }

                data class OutlineEntry(val title: String, val pageNum: Int, val level: Int)
                val flattenedOutline = mutableListOf<OutlineEntry>()
                var hasOutline = false

                try {
                    val rootOutline = doc.documentCatalog?.documentOutline
                    if (rootOutline != null) {
                        fun traverse(item: PDOutlineItem?, level: Int) {
                            var current = item
                            while (current != null) {
                                val title = current.title?.trim().orEmpty()
                                val destPage = runCatching { current.findDestinationPage(doc) }.getOrNull()
                                if (title.isNotEmpty() && destPage != null) {
                                    val idx = doc.pages.indexOf(destPage)
                                    if (idx >= 0) {
                                        flattenedOutline.add(OutlineEntry(title, idx + 1, level))
                                    }
                                }
                                traverse(current.firstChild, level + 1)
                                current = current.nextSibling
                            }
                        }
                        traverse(rootOutline.firstChild, 0)
                        hasOutline = flattenedOutline.isNotEmpty()
                    }
                } catch (_: Exception) {
                    hasOutline = false
                }

                val chapters = mutableListOf<DocumentChapter>()
                if (flattenedOutline.isNotEmpty()) {
                    flattenedOutline.sortBy { it.pageNum }
                    val distinct = mutableListOf<OutlineEntry>()
                    for (entry in flattenedOutline) {
                        if (distinct.none { it.pageNum == entry.pageNum && it.title == entry.title }) {
                            distinct.add(entry)
                        }
                    }

                    for (i in distinct.indices) {
                        val curr = distinct[i]
                        val startPage = curr.pageNum
                        val endPage = if (i < distinct.lastIndex) {
                            max(startPage, distinct[i + 1].pageNum - 1)
                        } else numPages

                        val text = pageTexts
                            .filter { it.first in startPage..endPage }
                            .joinToString("\n\n") { "[Página ${it.first}]\n${it.second}" }
                            .trim()

                        chapters.add(
                            DocumentChapter(
                                id = "pdf-chap-${i + 1}",
                                title = curr.title.ifBlank { "Capítulo ${i + 1}" },
                                text = text.ifBlank { "(Sin texto reconocible en páginas $startPage-$endPage)" },
                                index = i,
                                startPage = startPage,
                                endPage = endPage,
                                level = curr.level
                            )
                        )
                    }
                }

                if (chapters.isEmpty()) {
                    val headingRegex = Regex(
                        "^(?:cap[ií]tulo|cap\\.|tema|secci[oó]n|parte|unidad|lecci[oó]n|m[oó]dulo)\\s+([0-9ivxlcdm]+[\\s:.-]*[^\\n]{0,80})",
                        RegexOption.IGNORE_CASE
                    )
                    val detectedHeadings = mutableListOf<Pair<Int, String>>()
                    for ((pageNum, txt) in pageTexts) {
                        val firstLines = txt.split("\n").take(4)
                        for (line in firstLines) {
                            val trimmed = line.trim()
                            if (headingRegex.containsMatchIn(trimmed)) {
                                val title = if (trimmed.length > 80) "${trimmed.take(80)}..." else trimmed
                                detectedHeadings.add(pageNum to title)
                                break
                            }
                        }
                    }

                    if (detectedHeadings.size > 1) {
                        for (i in detectedHeadings.indices) {
                            val (startPage, title) = detectedHeadings[i]
                            val endPage = if (i < detectedHeadings.lastIndex) {
                                max(startPage, detectedHeadings[i + 1].first - 1)
                            } else numPages
                            val chapterText = pageTexts
                                .filter { it.first in startPage..endPage }
                                .joinToString("\n\n") { "[Página ${it.first}]\n${it.second}" }
                            chapters.add(
                                DocumentChapter(
                                    id = "pdf-detected-${i + 1}",
                                    title = title,
                                    text = chapterText,
                                    index = i,
                                    startPage = startPage,
                                    endPage = endPage
                                )
                            )
                        }
                    } else {
                        val groupSize = when {
                            numPages <= 10 -> 1
                            numPages <= 30 -> 3
                            else -> 5
                        }
                        var chapIndex = 0
                        var start = 1
                        while (start <= numPages) {
                            val end = min(start + groupSize - 1, numPages)
                            val chunkPages = pageTexts.filter { it.first in start..end }
                            val chapterText = chunkPages.joinToString("\n\n") { "[Página ${it.first}]\n${it.second}" }
                            val pageLabel = if (start == end) "Página $start" else "Páginas $start a $end"
                            val snippet = chunkPages.firstOrNull()?.second?.lineSequence()?.firstOrNull()?.take(45)?.trim().orEmpty()
                            val fullTitle = if (snippet.isNotEmpty()) "$pageLabel — $snippet" else pageLabel
                            chapters.add(
                                DocumentChapter(
                                    id = "pdf-group-${chapIndex + 1}",
                                    title = fullTitle,
                                    text = chapterText,
                                    index = chapIndex,
                                    startPage = start,
                                    endPage = end
                                )
                            )
                            chapIndex++
                            start += groupSize
                        }
                    }
                }

                return LoadedDocument(
                    type = DocumentType.PDF,
                    title = bookTitle,
                    author = bookAuthor,
                    totalPages = numPages,
                    chapters = chapters,
                    hasEmbeddedOutline = hasOutline,
                    fileName = fileName
                )
            }
        } ?: throw IllegalStateException("No se pudo abrir el archivo PDF.")
    }
}
