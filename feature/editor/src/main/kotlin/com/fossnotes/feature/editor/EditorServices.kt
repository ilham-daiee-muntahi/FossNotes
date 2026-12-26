package com.fossnotes.feature.editor

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.fossnotes.core.model.AiChatMessage
import com.fossnotes.core.model.DocumentSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

data class DictionaryResult(
    val word: String,
    val phonetic: String = "",
    val partOfSpeech: String = "",
    val definitions: List<String> = emptyList(),
)

data class TargetLanguage(
    val code: String,
    val name: String,
)

object SupportedTranslationLanguages {
    val ALL: List<TargetLanguage> = listOf(
        TargetLanguage("en", "English"),
        TargetLanguage("fr", "French"),
        TargetLanguage("es", "Spanish"),
        TargetLanguage("ar", "Arabic"),
        TargetLanguage("ru", "Russian"),
        TargetLanguage("hi", "Hindi"),
        TargetLanguage("vi", "Vietnamese"),
        TargetLanguage("ur", "Urdu"),
        TargetLanguage("ta", "Tamil"),
        TargetLanguage("de", "German"),
        TargetLanguage("ja", "Japanese"),
        TargetLanguage("ko", "Korean"),
        TargetLanguage("zh-CN", "Chinese"),
        TargetLanguage("pt", "Portuguese"),
        TargetLanguage("it", "Italian"),
        TargetLanguage("tr", "Turkish"),
    )
}

object EditorHttpClient {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .callTimeout(50, TimeUnit.SECONDS)
        .build()

    val json = Json { ignoreUnknownKeys = true }

    fun readBoundedString(resp: okhttp3.Response, maxBytes: Long = 2L * 1024L * 1024L): String {
        val stream = resp.body?.byteStream() ?: return ""
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(8_192)
        var total = 0L
        stream.use { input ->
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                total += n
                if (total > maxBytes) error("Response exceeded safety size limit")
                baos.write(buf, 0, n)
            }
        }
        return baos.toString(Charsets.UTF_8.name())
    }

    fun isLoopbackUrl(rawUrl: String): Boolean {
        val parsed = rawUrl.trim().toHttpUrlOrNull() ?: return false
        return parsed.host.lowercase() in setOf("localhost", "127.0.0.1", "::1")
    }

    /** Enforces HTTPS for all non-loopback endpoints so API keys and note text are never sent in cleartext. */
    fun resolveSafeEndpointUrl(rawBaseUrl: String, suffix: String = ""): okhttp3.HttpUrl? {
        val clean = rawBaseUrl.trim().trimEnd('/')
        val full = if (suffix.isNotEmpty() && !clean.endsWith(suffix)) "$clean$suffix" else clean
        val parsed = full.toHttpUrlOrNull() ?: return null
        val loopback = parsed.host.lowercase() in setOf("localhost", "127.0.0.1", "::1")
        if (!parsed.isHttps && !loopback) return null
        return parsed
    }
}

/**
 * Instant dictionary lookup via Free Dictionary API with graceful offline fallback.
 */
object DictionaryService {
    private val offlineFallback = mapOf(
        "anatomy" to DictionaryResult("anatomy", "/əˈnætəmi/", "noun", listOf("The study of the structure of organisms and their parts.")),
        "physiology" to DictionaryResult("physiology", "/ˌfɪziˈɒlədʒi/", "noun", listOf("The branch of biology dealing with normal functions of living organisms.")),
        "biochemistry" to DictionaryResult("biochemistry", "/ˌbaɪəʊˈkɛmɪstri/", "noun", listOf("The study of chemical processes within and relating to living organisms.")),
        "homeostasis" to DictionaryResult("homeostasis", "/ˌhəʊmɪəʊˈsteɪsɪs/", "noun", listOf("Maintenance of stable internal conditions in an organism.")),
        "mitosis" to DictionaryResult("mitosis", "/maɪˈtəʊsɪs/", "noun", listOf("Cell division producing two genetically identical daughter nuclei.")),
        "synapse" to DictionaryResult("synapse", "/ˈsɪnæps/", "noun", listOf("Junction between two nerve cells across which impulses pass.")),
    )

    suspend fun lookup(rawWord: String): DictionaryResult = withContext(Dispatchers.IO) {
        val word = rawWord.trim().lowercase().replace(Regex("[^a-z'-]"), "")
        if (word.isEmpty()) return@withContext DictionaryResult(rawWord, definitions = listOf("Select a word to define."))

        runCatching {
            val encoded = URLEncoder.encode(word, "UTF-8")
            val req = Request.Builder()
                .url("https://api.dictionaryapi.dev/api/v2/entries/en/$encoded")
                .get()
                .build()
            EditorHttpClient.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = EditorHttpClient.readBoundedString(resp)
                val arr = EditorHttpClient.json.parseToJsonElement(body).jsonArray
                val first = arr.first().jsonObject
                val phonetic = first["phonetic"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val meanings = first["meanings"]?.jsonArray.orEmpty()
                val firstMeaning = meanings.firstOrNull()?.jsonObject
                val pos = firstMeaning?.get("partOfSpeech")?.jsonPrimitive?.contentOrNull.orEmpty()
                val defs = firstMeaning?.get("definitions")?.jsonArray.orEmpty()
                    .take(3)
                    .mapNotNull { it.jsonObject["definition"]?.jsonPrimitive?.contentOrNull }
                if (defs.isNotEmpty()) {
                    return@withContext DictionaryResult(word, phonetic, pos, defs)
                }
            }
        }

        offlineFallback[word] ?: DictionaryResult(
            word = word,
            definitions = listOf("Offline or word not found in free dictionary. Connect to internet for full definitions."),
        )
    }
}

/**
 * Built-in translation with auto-detect via MyMemory open translation API.
 */
object TranslationService {
    suspend fun translate(text: String, targetLangCode: String): String = withContext(Dispatchers.IO) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return@withContext ""
        runCatching {
            val q = URLEncoder.encode(trimmed.take(450), "UTF-8")
            val pair = URLEncoder.encode("autodetect|$targetLangCode", "UTF-8")
            val req = Request.Builder()
                .url("https://api.mymemory.translated.net/get?q=$q&langpair=$pair")
                .get()
                .build()
            EditorHttpClient.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = EditorHttpClient.readBoundedString(resp)
                val obj = EditorHttpClient.json.parseToJsonElement(body).jsonObject
                val translated = obj["responseData"]?.jsonObject?.get("translatedText")?.jsonPrimitive?.contentOrNull
                if (!translated.isNullOrBlank()) return@withContext translated
            }
        }
        "Translation unavailable offline. Connect to internet to translate to $targetLangCode."
    }
}

/**
 * On-device ML Kit Text Recognition for Recognize Page, Circle to Ask OCR, and Handwriting Input.
 */
object PageOcrService {
    suspend fun recognizeBitmap(bitmap: Bitmap): String = suspendCancellableCoroutine { cont ->
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val image = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(image)
            .addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result.text.trim())
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume("")
            }
    }
}

/**
 * Provider-agnostic BYOK AI assistant (OpenAI / Ollama / OpenRouter / Groq compatible)
 * with graceful local extractive fallback when no API key is configured.
 */
object AiAssistantService {
    suspend fun askAboutRegion(
        baseUrl: String,
        apiKey: String,
        model: String,
        action: String,
        extractedText: String,
        customQuestion: String,
        croppedBitmap: Bitmap?,
    ): String = withContext(Dispatchers.IO) {
        val prompt = buildString {
            append("Task: ").append(action).append("\n")
            if (extractedText.isNotBlank()) {
                append("Extracted text from selection:\n").append(extractedText).append("\n")
            }
            if (customQuestion.isNotBlank()) {
                append("User question: ").append(customQuestion)
            }
        }

        if (apiKey.isBlank() && !EditorHttpClient.isLoopbackUrl(baseUrl)) {
            return@withContext buildLocalFallbackAnswer(action, extractedText, customQuestion)
        }

        val imageDataUrl = croppedBitmap?.let { bmp ->
            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 80, baos)
            "data:image/jpeg;base64," + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        }

        val contentEl = if (imageDataUrl != null) {
            buildJsonArray {
                add(buildJsonObject {
                    put("type", JsonPrimitive("text"))
                    put("text", JsonPrimitive(prompt))
                })
                add(buildJsonObject {
                    put("type", JsonPrimitive("image_url"))
                    put("image_url", buildJsonObject { put("url", JsonPrimitive(imageDataUrl)) })
                })
            }
        } else {
            JsonPrimitive(prompt)
        }

        callChatCompletion(baseUrl, apiKey, model, "You are a concise, accurate study assistant.", contentEl)
            ?: buildLocalFallbackAnswer(action, extractedText, customQuestion)
    }

    suspend fun generateDocumentSummary(
        noteId: String,
        noteTitle: String,
        documentText: String,
        baseUrl: String,
        apiKey: String,
        model: String,
    ): DocumentSummary = withContext(Dispatchers.IO) {
        val cleanText = documentText.trim().take(12_000)
        if (cleanText.isEmpty()) {
            return@withContext DocumentSummary(
                noteId = noteId,
                overview = "No text content detected in \"$noteTitle\" yet. Add text boxes, import a PDF, or run Recognize Page first.",
                keyPoints = listOf("Use Recognize Page on handwritten pages to extract searchable text."),
                generatedAt = System.currentTimeMillis(),
            )
        }

        if (apiKey.isNotBlank() || EditorHttpClient.isLoopbackUrl(baseUrl)) {
            val sys = "Return ONLY a JSON object with keys: overview (string), keyPoints (array of strings), highlights (array of strings), keyTerms (array of strings)."
            val reply = callChatCompletion(
                baseUrl = baseUrl,
                apiKey = apiKey,
                model = model,
                systemPrompt = sys,
                userContent = JsonPrimitive("Summarize the document \"$noteTitle\":\n\n$cleanText"),
            )
            if (reply != null) {
                parseSummaryJson(noteId, reply)?.let { return@withContext it }
            }
        }

        buildExtractiveSummary(noteId, noteTitle, cleanText)
    }

    suspend fun sendChatConversation(
        baseUrl: String,
        apiKey: String,
        model: String,
        history: List<AiChatMessage>,
        userPrompt: String,
        contextLabel: String = "",
        contextText: String = "",
        attachedImageBitmap: Bitmap? = null,
    ): String = withContext(Dispatchers.IO) {
        val cleanPrompt = userPrompt.trim()
        val cleanContext = contextText.trim().take(8000)

        if (apiKey.isBlank() && !EditorHttpClient.isLoopbackUrl(baseUrl)) {
            return@withContext buildLocalChatFallback(cleanPrompt, contextLabel, cleanContext)
        }

        val imageDataUrl = attachedImageBitmap?.takeIf { !it.isRecycled }?.let { bmp ->
            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            "data:image/jpeg;base64," + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        }

        val combinedUserText = buildString {
            if (cleanContext.isNotBlank()) {
                val label = contextLabel.ifBlank { "Note Context" }
                append("[$label]\n").append(cleanContext).append("\n\n")
            }
            append(cleanPrompt.ifBlank { "Explain the attached content." })
        }

        val latestUserContent: kotlinx.serialization.json.JsonElement = if (imageDataUrl != null) {
            buildJsonArray {
                add(buildJsonObject {
                    put("type", JsonPrimitive("text"))
                    put("text", JsonPrimitive(combinedUserText))
                })
                add(buildJsonObject {
                    put("type", JsonPrimitive("image_url"))
                    put("image_url", buildJsonObject { put("url", JsonPrimitive(imageDataUrl)) })
                })
            }
        } else {
            JsonPrimitive(combinedUserText)
        }

        val messages = buildJsonArray {
            add(buildJsonObject {
                put("role", JsonPrimitive("system"))
                put(
                    "content",
                    JsonPrimitive(
                        "You are FossNotes AI, a clear and helpful study & note-taking assistant. " +
                            "Respond in clean GitHub-flavored Markdown (use headings, bullet lists, bold key terms, tables, and fenced code blocks when helpful).",
                    ),
                )
            })
            history.takeLast(12).forEach { msg ->
                val role = if (msg.role == "assistant") "assistant" else "user"
                add(buildJsonObject {
                    put("role", JsonPrimitive(role))
                    put("content", JsonPrimitive(msg.content))
                })
            }
            add(buildJsonObject {
                put("role", JsonPrimitive("user"))
                put("content", latestUserContent)
            })
        }

        callChatCompletionMessages(baseUrl, apiKey, model, messages)
            ?: buildLocalChatFallback(cleanPrompt, contextLabel, cleanContext)
    }

    private fun callChatCompletion(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userContent: kotlinx.serialization.json.JsonElement,
    ): String? {
        val messages = buildJsonArray {
            add(buildJsonObject {
                put("role", JsonPrimitive("system"))
                put("content", JsonPrimitive(systemPrompt))
            })
            add(buildJsonObject {
                put("role", JsonPrimitive("user"))
                put("content", userContent)
            })
        }
        return callChatCompletionMessages(baseUrl, apiKey, model, messages)
    }

    private fun callChatCompletionMessages(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: JsonArray,
    ): String? = runCatching {
        val safeUrl = EditorHttpClient.resolveSafeEndpointUrl(baseUrl, "/chat/completions")
            ?: return@runCatching null
        val bodyJson = buildJsonObject {
            put("model", JsonPrimitive(model.ifBlank { "gpt-4o-mini" }))
            put("messages", messages)
            put("temperature", JsonPrimitive(0.3))
        }.toString()

        val reqBuilder = Request.Builder()
            .url(safeUrl)
            .post(bodyJson.toRequestBody("application/json".toMediaType()))
        if (apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $apiKey")
        }
        EditorHttpClient.client.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val raw = EditorHttpClient.readBoundedString(resp)
            val obj = EditorHttpClient.json.parseToJsonElement(raw).jsonObject
            obj["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull?.trim()
        }
    }.getOrNull()

    private fun buildLocalChatFallback(prompt: String, contextLabel: String, contextText: String): String {
        val isExtractOnly = prompt.equals("Extract Text", ignoreCase = true) ||
            prompt.startsWith("Extract text", ignoreCase = true)
        if (isExtractOnly) {
            return if (contextText.isBlank()) {
                "No readable text was detected in the attached region."
            } else {
                "### Extracted Text\n\n> ${contextText.replace("\n", "\n> ")}"
            }
        }
        return buildString {
            if (contextText.isNotBlank()) {
                val heading = contextLabel.ifBlank { "Attached Context" }
                append("### $heading\n")
                val excerpt = contextText.take(600).replace("\n", "\n> ")
                append("> $excerpt\n\n")
            }
            append("**Offline Assistant Mode**\n\n")
            append("Add your own API key in **Settings → AI Assistant** to get full multi-turn AI responses:\n")
            append("- Supports **OpenAI**, **OpenRouter**, **Groq**, or local **Ollama**\n")
            append("- Your chat history for this note is saved locally on your device")
        }
    }

    private fun parseSummaryJson(noteId: String, rawReply: String): DocumentSummary? = runCatching {
        val start = rawReply.indexOf('{')
        val end = rawReply.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val obj = EditorHttpClient.json.parseToJsonElement(rawReply.substring(start, end + 1)).jsonObject
        DocumentSummary(
            noteId = noteId,
            overview = obj["overview"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            keyPoints = obj["keyPoints"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty(),
            highlights = obj["highlights"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty(),
            keyTerms = obj["keyTerms"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty(),
            generatedAt = System.currentTimeMillis(),
        )
    }.getOrNull()

    private fun buildLocalFallbackAnswer(action: String, extractedText: String, question: String): String {
        val header = if (extractedText.isNotBlank()) "Extracted text:\n\"$extractedText\"\n\n" else ""
        return header + when (action) {
            "Extract Text" -> if (extractedText.isBlank()) "No readable text found in the selected region." else "Text extracted via on-device OCR above."
            else -> "Configure your BYOK AI API Key (OpenAI, OpenRouter, Groq, or local Ollama) in Settings → AI Assistant to run \"$action\"${if (question.isNotBlank()) " on \"$question\"" else ""}."
        }
    }

    private fun buildExtractiveSummary(noteId: String, title: String, text: String): DocumentSummary {
        val sentences = text.split(Regex("(?<=[.!?\\n])\\s+")).map { it.trim() }.filter { it.length > 18 }
        val overview = sentences.take(2).joinToString(" ").ifBlank { text.take(220) }
        val keyPoints = sentences.drop(2).take(4).ifEmpty { listOf("Document \"$title\" contains ${text.split(Regex("\\s+")).size} words.") }
        val highlights = sentences.filter { it.contains(":") || it.length in 35..140 }.take(3)
        val stopWords = setOf("the", "and", "that", "with", "from", "this", "have", "into", "were", "their", "which", "about", "there", "these")
        val terms = text.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 5 && it !in stopWords }
            .groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }
            .take(6)
            .map { it.key.replaceFirstChar { c -> c.uppercase() } }
        return DocumentSummary(
            noteId = noteId,
            overview = "$overview\n(Local extractive summary — add an AI API key in Settings for LLM summaries.)",
            keyPoints = keyPoints,
            highlights = highlights,
            keyTerms = terms,
            generatedAt = System.currentTimeMillis(),
        )
    }

    /**
     * Generates a structured document outline (title, 0-based pageIndex, level).
     * Uses configured BYOK LLM when an API key or localhost endpoint is set,
     * and automatically falls back to an on-device heading & section extractor offline.
     */
    suspend fun generateOutline(
        noteTitle: String,
        pageTexts: List<Pair<Int, String>>,
        embeddedPdfOutlines: List<Pair<String, Int>>,
        baseUrl: String,
        apiKey: String,
        model: String,
    ): List<Triple<String, Int, Int>> = withContext(Dispatchers.IO) {
        val compactPages = pageTexts
            .filter { it.second.isNotBlank() }
            .take(40)
            .joinToString("\n\n") { (idx, txt) ->
                "=== PAGE ${idx + 1} ===\n${txt.trim().take(600)}"
            }
            .take(12_000)

        if (compactPages.isNotBlank() && (apiKey.isNotBlank() || EditorHttpClient.isLoopbackUrl(baseUrl))) {
            val sys = "Return ONLY a JSON array of objects with keys: title (string, concise section heading <= 60 chars), pageNumber (1-based integer), level (0 for chapter/main heading, 1 for subheading). Max 25 items."
            val reply = callChatCompletion(
                baseUrl = baseUrl,
                apiKey = apiKey,
                model = model,
                systemPrompt = sys,
                userContent = JsonPrimitive("Create a clean table-of-contents outline for \"$noteTitle\":\n\n$compactPages"),
            )
            if (reply != null) {
                val parsed = parseOutlineJson(reply, pageTexts.size.coerceAtLeast(1))
                if (parsed.isNotEmpty()) return@withContext parsed
            }
        }

        // Offline / heuristic fallback: prefer embedded PDF TOC if rich, else extract headings per page
        if (embeddedPdfOutlines.isNotEmpty()) {
            return@withContext embeddedPdfOutlines.take(40).map { (title, pIdx) ->
                Triple(title.trim().take(72), pIdx.coerceAtLeast(0), 0)
            }
        }

        val results = ArrayList<Triple<String, Int, Int>>()
        val seen = HashSet<String>()
        val headingRegex = Regex("^(chapter|unit|part|lab|exercise|section|module|\\d+\\.|[IVX]+\\.)\\s+.+", RegexOption.IGNORE_CASE)
        for ((idx, text) in pageTexts) {
            if (text.isBlank()) continue
            val lines = text.lines().map { it.trim() }.filter { it.length in 3..80 }
            val candidates = lines.filter { line ->
                headingRegex.matches(line) ||
                    (line.length in 4..56 && line == line.uppercase() && line.any { it.isLetter() }) ||
                    (line.endsWith(":") && line.length <= 48)
            }.ifEmpty { lines.take(1) }

            for (cand in candidates.take(2)) {
                val clean = cand.trimEnd(':').trim()
                val key = "${idx}_${clean.lowercase()}"
                if (clean.length >= 3 && seen.add(key)) {
                    val level = if (headingRegex.matches(clean) || clean == clean.uppercase()) 0 else 1
                    results.add(Triple(clean.take(68), idx, level))
                }
            }
            if (results.size >= 32) break
        }
        if (results.isEmpty() && pageTexts.isNotEmpty()) {
            results.add(Triple(noteTitle.ifBlank { "Page 1" }, 0, 0))
        }
        results
    }

    private fun parseOutlineJson(rawReply: String, maxPageCount: Int): List<Triple<String, Int, Int>> = runCatching {
        val start = rawReply.indexOf('[')
        val end = rawReply.lastIndexOf(']')
        if (start < 0 || end <= start) return emptyList()
        val arr = EditorHttpClient.json.parseToJsonElement(rawReply.substring(start, end + 1)).jsonArray
        arr.mapNotNull { el ->
            val obj = el.jsonObject
            val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val pageNum = obj["pageNumber"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                ?: obj["page"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                ?: 1
            val level = obj["level"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()?.coerceIn(0, 2) ?: 0
            if (title.isBlank()) null
            else Triple(title.take(72), (pageNum - 1).coerceIn(0, (maxPageCount - 1).coerceAtLeast(0)), level)
        }
    }.getOrDefault(emptyList())
}

/**
 * Scoped audio recorder & playback engine for voice notes & stroke-to-audio sync.
 * Supports true pause/resume, scrubbing, variable playback speed, AudioFocus,
 * safe short-recording cleanup, and metadata duration extraction.
 */
class AudioRecorderPlayer(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private val audioManager: android.media.AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
    private var focusRequest: android.media.AudioFocusRequest? = null
    private var currentSpeed: Float = 1.0f

    var recordingStartMs: Long = 0L
        private set
    var currentRecordingFile: File? = null
        private set
    var currentAudioId: String? = null
        private set
    var isRecording: Boolean = false
        private set
    var isPaused: Boolean = false
        private set
    var activeFilePath: String? = null
        private set

    private fun requestAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        android.media.AudioAttributes.Builder()
                            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    .setOnAudioFocusChangeListener { change ->
                        if (change == android.media.AudioManager.AUDIOFOCUS_LOSS ||
                            change == android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                        ) {
                            pause()
                        }
                    }
                    .build()
                focusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(null, android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            }
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { am.abandonAudioFocusRequest(it) }
                focusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        }
    }

    fun startRecording(noteId: String, audioId: String): File? {
        stopPlayback()
        stopRecording()
        val dir = File(context.filesDir, "audio/$noteId").apply { mkdirs() }
        val file = File(dir, "$audioId.m4a")
        return runCatching {
            requestAudioFocus()
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setAudioSamplingRate(44100)
            rec.setAudioEncodingBitRate(96000)
            rec.setOutputFile(file.absolutePath)
            rec.prepare()
            rec.start()
            recorder = rec
            currentRecordingFile = file
            currentAudioId = audioId
            recordingStartMs = System.currentTimeMillis()
            isRecording = true
            file
        }.onFailure {
            runCatching { file.delete() }
            abandonAudioFocus()
        }.getOrNull()
    }

    fun stopRecording(): Pair<File, Long>? {
        if (!isRecording) return null
        val file = currentRecordingFile
        val elapsed = (System.currentTimeMillis() - recordingStartMs).coerceAtLeast(0L)
        val stoppedCleanly = runCatching { recorder?.stop() }.isSuccess
        runCatching { recorder?.release() }
        recorder = null
        isRecording = false
        currentRecordingFile = null
        currentAudioId = null
        abandonAudioFocus()
        if (file == null || !file.exists() || !stoppedCleanly || file.length() < 256L) {
            runCatching { file?.delete() }
            return null
        }
        val probed = extractDurationMs(file.absolutePath)
        val duration = if (probed > 0L) probed else elapsed.coerceAtLeast(500L)
        return file to duration
    }

    fun currentRecordingOffsetMs(): Long =
        if (isRecording) (System.currentTimeMillis() - recordingStartMs).coerceAtLeast(0L) else 0L

    fun play(
        filePath: String,
        seekMs: Int = 0,
        speed: Float = 1f,
        onCompletion: () -> Unit = {},
    ): Boolean {
        stopPlayback()
        if (!File(filePath).exists()) {
            onCompletion()
            return false
        }
        currentSpeed = speed.coerceIn(0.5f, 2.5f)
        val started = runCatching {
            requestAudioFocus()
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                setDataSource(filePath)
                prepare()
                if (seekMs > 0) seekTo(seekMs.coerceAtMost(duration.coerceAtLeast(0)))
                runCatching { playbackParams = playbackParams.setSpeed(currentSpeed) }
                setOnCompletionListener {
                    isPaused = false
                    abandonAudioFocus()
                    onCompletion()
                }
                setOnErrorListener { _, _, _ ->
                    isPaused = false
                    abandonAudioFocus()
                    onCompletion()
                    true
                }
                start()
            }
            player = mp
            activeFilePath = filePath
            isPaused = false
        }.isSuccess
        if (!started) {
            abandonAudioFocus()
            onCompletion()
        }
        return started
    }

    fun pause(): Boolean {
        val mp = player ?: return false
        return runCatching {
            if (mp.isPlaying) {
                mp.pause()
                isPaused = true
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    fun resume(): Boolean {
        val mp = player ?: return false
        return runCatching {
            if (!mp.isPlaying) {
                requestAudioFocus()
                mp.start()
                runCatching { mp.playbackParams = mp.playbackParams.setSpeed(currentSpeed) }
                isPaused = false
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    fun isCurrentlyPlaying(): Boolean = runCatching { player?.isPlaying == true }.getOrDefault(false)

    fun seekTo(positionMs: Int) {
        val mp = player ?: return
        runCatching {
            val clamped = positionMs.coerceIn(0, mp.duration.coerceAtLeast(0))
            mp.seekTo(clamped)
        }
    }

    fun currentPositionMs(): Long = runCatching { player?.currentPosition?.toLong()?.coerceAtLeast(0L) ?: 0L }.getOrDefault(0L)

    fun durationMs(): Long = runCatching { player?.duration?.toLong()?.coerceAtLeast(0L) ?: 0L }.getOrDefault(0L)

    fun setPlaybackSpeed(speed: Float) {
        currentSpeed = speed.coerceIn(0.5f, 2.5f)
        runCatching {
            player?.let { mp ->
                if (mp.isPlaying) {
                    mp.playbackParams = mp.playbackParams.setSpeed(currentSpeed)
                }
            }
        }
    }

    fun stopPlayback() {
        runCatching {
            if (player?.isPlaying == true) player?.stop()
        }
        runCatching { player?.release() }
        player = null
        activeFilePath = null
        isPaused = false
        abandonAudioFocus()
    }

    fun release() {
        stopRecording()
        stopPlayback()
    }

    companion object {
        fun extractDurationMs(filePath: String): Long {
            if (filePath.isBlank() || !File(filePath).exists()) return 0L
            val retriever = android.media.MediaMetadataRetriever()
            return try {
                retriever.setDataSource(filePath)
                retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
                    ?.coerceAtLeast(0L)
                    ?: 0L
            } catch (_: Throwable) {
                0L
            } finally {
                runCatching { retriever.release() }
            }
        }
    }
}
