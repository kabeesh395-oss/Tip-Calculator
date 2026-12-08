package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.ExtractedResumeData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.zip.Inflater

sealed interface ResumeParseOutcome {
    data class Success(val data: ExtractedResumeData) : ResumeParseOutcome
    data class Failure(val reason: String) : ResumeParseOutcome
}

object PdfResumeParser {
    private val KNOWN_SKILLS = listOf(
        "Kotlin", "Java", "Jetpack Compose", "Android", "Coroutines", "Flow", "Room", "Hilt",
        "Dagger", "Retrofit", "OkHttp", "Gradle", "Firebase", "Firestore", "Material Design",
        "Python", "PyTorch", "TensorFlow", "Scikit-learn", "LLM", "LangChain", "NLP", "RAG",
        "TypeScript", "JavaScript", "React", "Next.js", "Node.js", "Express", "Vue", "Angular",
        "SQL", "PostgreSQL", "MySQL", "MongoDB", "Redis", "GraphQL", "REST", "gRPC",
        "Docker", "Kubernetes", "AWS", "GCP", "Azure", "Terraform", "CI/CD", "Git", "GitHub",
        "Go", "Rust", "C++", "C#", "Swift", "Flutter", "Dart", "Linux", "Microservices"
    )

    private val SECTION_PATTERNS = listOf(
        "Education" to Regex("(?i)\\b(education|academic|university|b\\.s\\.|b\\.tech|m\\.s\\.)\\b"),
        "Experience" to Regex("(?i)\\b(experience|employment|work history|internship)\\b"),
        "Projects" to Regex("(?i)\\b(projects|open source|portfolio)\\b"),
        "Skills" to Regex("(?i)\\b(skills|technologies|technical stack|competencies)\\b"),
        "Certifications" to Regex("(?i)\\b(certifications|awards|honors|publications)\\b")
    )

    private val EMAIL_REGEX = Regex("[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}")
    private val PHONE_REGEX = Regex("(?:\\+?\\d{1,3}[\\s.\\-]?)?(?:\\(?\\d{3}\\)?[\\s.\\-]?)\\d{3}[\\s.\\-]?\\d{4}")
    private val LINK_REGEX = Regex("(?i)(?:https?://)?(?:www\\.)?(?:github\\.com|linkedin\\.com|gitlab\\.com|medium\\.com|dev\\.to)/[a-zA-Z0-9_./\\-]+")

    fun resolveDisplayName(context: Context, uri: Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                } ?: uri.lastPathSegment ?: "resume.pdf"
        } catch (_: Exception) {
            uri.lastPathSegment ?: "resume.pdf"
        }
    }

    suspend fun parseUri(context: Context, uri: Uri, fileName: String): ResumeParseOutcome =
        withContext(Dispatchers.IO) {
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@withContext ResumeParseOutcome.Failure(
                        "Unable to open the selected file. Please choose a readable PDF or text file."
                    )

                if (bytes.isEmpty()) {
                    return@withContext ResumeParseOutcome.Failure("The selected file is empty.")
                }

                val isPdf = fileName.endsWith(".pdf", ignoreCase = true) ||
                    (bytes.size >= 4 && bytes[0] == '%'.code.toByte() && bytes[1] == 'P'.code.toByte() &&
                        bytes[2] == 'D'.code.toByte() && bytes[3] == 'F'.code.toByte())

                val extractedText = if (isPdf) {
                    extractTextFromPdfBytes(bytes)
                } else {
                    String(bytes, StandardCharsets.UTF_8)
                }

                buildOutcome(fileName = fileName, rawText = extractedText, isPdf = isPdf)
            } catch (e: Exception) {
                ResumeParseOutcome.Failure(
                    "Could not read '$fileName': ${e.localizedMessage ?: "Unsupported or unreadable format."}"
                )
            }
        }

    fun parseRawText(fileName: String, rawText: String): ResumeParseOutcome {
        return buildOutcome(fileName = fileName, rawText = rawText, isPdf = false)
    }

    fun extractTextFromPdfBytes(pdfBytes: ByteArray): String {
        val rawLatin = String(pdfBytes, Charset.forName("ISO-8859-1"))
        if (rawLatin.contains("/Encrypt")) {
            throw IllegalStateException("This PDF is password-protected or encrypted and cannot be extracted.")
        }

        val extractedChunks = mutableListOf<String>()

        // 1. Parse all PDF streams (both FlateDecode-compressed and plain uncompressed content streams)
        val streamStartMarker = "stream"
        val streamEndMarker = "endstream"
        var searchPos = 0

        while (searchPos < rawLatin.length) {
            val sIdx = rawLatin.indexOf(streamStartMarker, searchPos)
            if (sIdx < 0) break

            // Inspect preceding dictionary header (up to 600 chars back)
            val dictWindowStart = maxOf(0, sIdx - 600)
            val dictHeader = rawLatin.substring(dictWindowStart, sIdx)

            var dataStart = sIdx + streamStartMarker.length
            if (dataStart < pdfBytes.size && pdfBytes[dataStart] == '\r'.code.toByte()) dataStart++
            if (dataStart < pdfBytes.size && pdfBytes[dataStart] == '\n'.code.toByte()) dataStart++

            val eIdx = rawLatin.indexOf(streamEndMarker, dataStart)
            if (eIdx < 0) break

            var dataEnd = eIdx
            while (dataEnd > dataStart && (pdfBytes[dataEnd - 1] == '\n'.code.toByte() || pdfBytes[dataEnd - 1] == '\r'.code.toByte())) {
                dataEnd--
            }

            val isImageOrFontBinary = dictHeader.contains("/Subtype /Image") ||
                dictHeader.contains("/Subtype/Image") ||
                dictHeader.contains("/Length1")

            if (!isImageOrFontBinary && dataEnd > dataStart) {
                val streamSlice = pdfBytes.copyOfRange(dataStart, dataEnd)
                val decodedBytes = if (dictHeader.contains("/FlateDecode")) {
                    inflateZlib(streamSlice)
                } else {
                    streamSlice
                }

                if (decodedBytes != null) {
                    val contentStream = String(decodedBytes, Charset.forName("ISO-8859-1"))
                    val textFromStream = parsePdfContentStreamText(contentStream)
                    if (textFromStream.isNotBlank()) {
                        extractedChunks.add(textFromStream)
                    }
                }
            }

            searchPos = eIdx + streamEndMarker.length
        }

        // 2. Fallback: if PDF had direct BT...ET text outside streams
        if (extractedChunks.isEmpty()) {
            val direct = parsePdfContentStreamText(rawLatin)
            if (direct.isNotBlank()) {
                extractedChunks.add(direct)
            }
        }

        return cleanExtractedText(extractedChunks.joinToString("\n"))
    }

    private fun inflateZlib(compressed: ByteArray): ByteArray? {
        return try {
            val inflater = Inflater()
            inflater.setInput(compressed)
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            var guard = 0
            while (!inflater.finished() && guard < 2048) {
                val count = inflater.inflate(buffer)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    output.write(buffer, 0, count)
                }
                guard++
            }
            inflater.end()
            val result = output.toByteArray()
            if (result.isEmpty()) null else result
        } catch (_: Exception) {
            null
        }
    }

    private fun parsePdfContentStreamText(content: String): String {
        val output = StringBuilder()
        val btRegex = Regex("BT(.*?)ET", RegexOption.DOT_MATCHES_ALL)
        val matches = btRegex.findAll(content)

        for (match in matches) {
            val block = match.groupValues[1]
            val lineText = extractTextOperatorsFromBlock(block)
            if (lineText.isNotBlank()) {
                output.append(lineText).append('\n')
            }
        }
        return output.toString()
    }

    private fun extractTextOperatorsFromBlock(block: String): String {
        val out = StringBuilder()
        var i = 0
        val n = block.length

        while (i < n) {
            when (val ch = block[i]) {
                '(' -> {
                    val (decoded, nextIdx) = readPdfLiteralString(block, i)
                    if (decoded.isNotEmpty()) out.append(decoded)
                    i = nextIdx
                }
                '<' -> {
                    if (i + 1 < n && block[i + 1] == '<') {
                        i += 2 // Dictionary marker <<
                    } else {
                        val end = block.indexOf('>', i + 1)
                        if (end > i) {
                            val hexContent = block.substring(i + 1, end)
                            val decoded = decodePdfHexString(hexContent)
                            if (decoded.isNotEmpty()) out.append(decoded)
                            i = end + 1
                        } else {
                            i++
                        }
                    }
                }
                '[' -> {
                    val (arrayText, nextIdx) = readPdfTextArray(block, i)
                    if (arrayText.isNotEmpty()) out.append(arrayText)
                    i = nextIdx
                }
                'T' -> {
                    // Td, TD, T*, Tm indicate positioning / new line breaks
                    if (i + 1 < n && (block[i + 1] == 'd' || block[i + 1] == 'D' || block[i + 1] == '*' || block[i + 1] == 'm')) {
                        if (out.isNotEmpty() && !out.endsWith(" ") && !out.endsWith("\n")) {
                            out.append(if (block[i + 1] == '*') '\n' else ' ')
                        }
                        i += 2
                    } else {
                        i++
                    }
                }
                else -> i++
            }
        }
        return out.toString()
    }

    private fun readPdfTextArray(block: String, startIndex: Int): Pair<String, Int> {
        val sb = StringBuilder()
        var i = startIndex + 1
        val n = block.length
        while (i < n && block[i] != ']') {
            when (block[i]) {
                '(' -> {
                    val (decoded, nextIdx) = readPdfLiteralString(block, i)
                    sb.append(decoded)
                    i = nextIdx
                }
                '<' -> {
                    val end = block.indexOf('>', i + 1)
                    if (end > i) {
                        sb.append(decodePdfHexString(block.substring(i + 1, end)))
                        i = end + 1
                    } else {
                        i++
                    }
                }
                '-' -> {
                    // Large negative kerning values in TJ arrays (e.g., -180) represent word spaces
                    val numStart = i + 1
                    var numEnd = numStart
                    while (numEnd < n && (block[numEnd].isDigit() || block[numEnd] == '.')) numEnd++
                    val shift = block.substring(numStart, numEnd).toDoubleOrNull() ?: 0.0
                    if (shift >= 120.0 && sb.isNotEmpty() && !sb.endsWith(" ")) {
                        sb.append(' ')
                    }
                    i = numEnd
                }
                else -> i++
            }
        }
        return sb.toString() to minOf(n, i + 1)
    }

    private fun readPdfLiteralString(src: String, startIndex: Int): Pair<String, Int> {
        val sb = StringBuilder()
        var i = startIndex + 1
        var depth = 1
        val n = src.length
        while (i < n && depth > 0) {
            val c = src[i]
            if (c == '\\' && i + 1 < n) {
                val next = src[i + 1]
                when (next) {
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append('\r'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    'b' -> { sb.append('\b'); i += 2 }
                    'f' -> { sb.append('\u000C'); i += 2 }
                    '(', ')', '\\' -> { sb.append(next); i += 2 }
                    '\r', '\n' -> { i += 2 }
                    in '0'..'7' -> {
                        var octEnd = i + 1
                        while (octEnd < n && octEnd < i + 4 && src[octEnd] in '0'..'7') octEnd++
                        val code = src.substring(i + 1, octEnd).toIntOrNull(8)
                        if (code != null && code in 32..255) {
                            sb.append(code.toChar())
                        }
                        i = octEnd
                    }
                    else -> { sb.append(next); i += 2 }
                }
            } else if (c == '(') {
                depth++
                sb.append(c)
                i++
            } else if (c == ')') {
                depth--
                if (depth > 0) sb.append(c)
                i++
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString() to i
    }

    private fun decodePdfHexString(hexRaw: String): String {
        val hex = hexRaw.filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
        if (hex.length < 2) return ""
        val padded = if (hex.length % 2 == 1) "${hex}0" else hex
        val bytes = ByteArray(padded.length / 2) { idx ->
            padded.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
        return if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
        } else {
            val printable = bytes.map { b ->
                val unsigned = b.toInt() and 0xFF
                if (unsigned in 32..126 || unsigned == 10 || unsigned == 13 || unsigned == 9) unsigned.toChar() else ' '
            }.joinToString("")
            printable
        }
    }

    private fun cleanExtractedText(raw: String): String {
        return raw
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace(Regex("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\uFFFD]"), " ")
            .replace(Regex("[ \\t]{2,}"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    private fun buildOutcome(fileName: String, rawText: String, isPdf: Boolean): ResumeParseOutcome {
        val cleaned = cleanExtractedText(rawText)
        val words = cleaned.split(Regex("\\s+")).filter { it.any { ch -> ch.isLetterOrDigit() } }

        if (words.size < 12) {
            val hint = if (isPdf) {
                "The PDF could not be reliably read (it may be a scanned image-only PDF, custom-encoded font, or empty document). Please upload a text-based PDF or paste your resume text directly."
            } else {
                "Not enough readable resume text was detected (minimum 12 words required)."
            }
            return ResumeParseOutcome.Failure(hint)
        }

        // Reject severely corrupted output (high non-printable / non-alphanumeric symbol ratio)
        val letterDigits = cleaned.count { it.isLetterOrDigit() }
        val totalNonSpace = cleaned.count { !it.isWhitespace() }.coerceAtLeast(1)
        val readabilityRatio = letterDigits.toDouble() / totalNonSpace.toDouble()
        if (isPdf && readabilityRatio < 0.45) {
            return ResumeParseOutcome.Failure(
                "The PDF text stream appears corrupted or uses an unsupported glyph encoding. Please export a standard text PDF or paste your resume text."
            )
        }

        val email = EMAIL_REGEX.find(cleaned)?.value ?: "Not detected"
        val phone = PHONE_REGEX.find(cleaned)?.value ?: "Not detected"
        val links = LINK_REGEX.findAll(cleaned)
            .map { match ->
                val raw = match.value.trimEnd('.', ',', ')', ';')
                if (raw.startsWith("http", ignoreCase = true)) raw else "https://$raw"
            }
            .distinct()
            .take(10)
            .toList()

        val sections = SECTION_PATTERNS.mapNotNull { (name, regex) ->
            if (regex.containsMatchIn(cleaned)) name else null
        }

        val detectedSkills = KNOWN_SKILLS.filter { skill ->
            val escaped = Regex.escape(skill)
            Regex("(?i)(?:^|[^a-zA-Z0-9+#])$escaped(?:$|[^a-zA-Z0-9+#])").containsMatchIn(cleaned)
        }

        return ResumeParseOutcome.Success(
            ExtractedResumeData(
                fileName = fileName,
                rawText = cleaned,
                wordCount = words.size,
                detectedEmail = email,
                detectedPhone = phone,
                detectedLinks = links,
                detectedSections = sections,
                detectedSkills = detectedSkills
            )
        )
    }
}
