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
        .readTimeout(35, TimeUnit.SECONDS)
        .build()

    val json = Json { ignoreUnknownKeys = true }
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
                val body = resp.body?.string().orEmpty()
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
                val body = resp.body?.string().orEmpty()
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

        if (apiKey.isBlank() && !baseUrl.contains("localhost") && !baseUrl.contains("127.0.0.1")) {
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

        if (apiKey.isNotBlank() || baseUrl.contains("localhost") || baseUrl.contains("127.0.0.1")) {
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

    private fun callChatCompletion(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userContent: kotlinx.serialization.json.JsonElement,
    ): String? = runCatching {
        val cleanBase = baseUrl.trimEnd('/')
        val url = if (cleanBase.endsWith("/chat/completions")) cleanBase else "$cleanBase/chat/completions"
        val bodyJson = buildJsonObject {
            put("model", JsonPrimitive(model.ifBlank { "gpt-4o-mini" }))
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", JsonPrimitive("system"))
                    put("content", JsonPrimitive(systemPrompt))
                })
                add(buildJsonObject {
                    put("role", JsonPrimitive("user"))
                    put("content", userContent)
                })
            })
            put("temperature", JsonPrimitive(0.3))
        }.toString()

        val reqBuilder = Request.Builder()
            .url(url)
            .post(bodyJson.toRequestBody("application/json".toMediaType()))
        if (apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $apiKey")
        }
        EditorHttpClient.client.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val raw = resp.body?.string().orEmpty()
            val obj = EditorHttpClient.json.parseToJsonElement(raw).jsonObject
            obj["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull?.trim()
        }
    }.getOrNull()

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
}

/**
 * Scoped audio recorder & playback engine for voice notes & stroke-to-audio sync.
 */
class AudioRecorderPlayer(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    var recordingStartMs: Long = 0L
        private set
    var currentRecordingFile: File? = null
        private set
    var currentAudioId: String? = null
        private set
    var isRecording: Boolean = false
        private set

    fun startRecording(noteId: String, audioId: String): File? {
        stopPlayback()
        stopRecording()
        val dir = File(context.filesDir, "audio/$noteId").apply { mkdirs() }
        val file = File(dir, "$audioId.m4a")
        return runCatching {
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
        }.getOrNull()
    }

    fun stopRecording(): Pair<File, Long>? {
        if (!isRecording) return null
        val file = currentRecordingFile
        val duration = (System.currentTimeMillis() - recordingStartMs).coerceAtLeast(500L)
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        isRecording = false
        currentRecordingFile = null
        currentAudioId = null
        return if (file != null && file.exists()) file to duration else null
    }

    fun currentRecordingOffsetMs(): Long =
        if (isRecording) (System.currentTimeMillis() - recordingStartMs).coerceAtLeast(0L) else 0L

    fun play(filePath: String, seekMs: Int = 0, speed: Float = 1f, onCompletion: () -> Unit = {}) {
        stopPlayback()
        if (!File(filePath).exists()) {
            onCompletion()
            return
        }
        val started = runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(filePath)
                prepare()
                if (seekMs > 0) seekTo(seekMs)
                playbackParams = playbackParams.setSpeed(speed.coerceIn(0.5f, 2.0f))
                setOnCompletionListener { onCompletion() }
                start()
            }
            player = mp
        }.isSuccess
        if (!started) {
            onCompletion()
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        runCatching {
            player?.let { mp ->
                if (mp.isPlaying) mp.playbackParams = mp.playbackParams.setSpeed(speed.coerceIn(0.5f, 2.0f))
            }
        }
    }

    fun stopPlayback() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
    }

    fun release() {
        stopRecording()
        stopPlayback()
    }
}
