package com.fossnotes.core.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.fossnotes.core.database.ContentDatabase
import com.fossnotes.core.database.EditorPreferences
import com.fossnotes.core.database.EditorSettings
import com.fossnotes.core.database.LibraryDatabase
import com.fossnotes.core.database.NoteRepository
import com.fossnotes.core.database.StrokeEntity
import com.fossnotes.core.model.DisplayTransform
import com.fossnotes.core.model.PaperSpec
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.StrokeSamplePoint
import com.fossnotes.engine.ink.InkStrokeProtoCodec
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
class LocalBackupAndDriveSyncTest {

    private lateinit var context: Context
    private lateinit var libraryDb: LibraryDatabase
    private lateinit var contentDb: ContentDatabase
    private lateinit var repository: NoteRepository
    private lateinit var preferences: EditorPreferences
    private lateinit var archiveBuilder: NoteArchiveBuilder
    private lateinit var localBackupManager: LocalBackupManager
    private lateinit var oauthManager: GoogleDriveOAuthManager
    private lateinit var cloudSyncManager: CloudSyncManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        libraryDb = Room.inMemoryDatabaseBuilder(context, LibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        contentDb = Room.inMemoryDatabaseBuilder(context, ContentDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = NoteRepository(libraryDb, contentDb)
        preferences = EditorPreferences(context)
        archiveBuilder = NoteArchiveBuilder(context, repository)
        localBackupManager = LocalBackupManager(context, repository, preferences, archiveBuilder)
        oauthManager = GoogleDriveOAuthManager(preferences)
        cloudSyncManager = CloudSyncManager(
            context = context,
            repository = repository,
            preferences = preferences,
            archiveBuilder = archiveBuilder,
            localBackupManager = localBackupManager,
            oauthManager = oauthManager,
        )
        localBackupManager.getAutoBackupDirectory().listFiles()?.forEach { it.delete() }
    }

    @After
    fun tearDown() {
        libraryDb.close()
        contentDb.close()
    }

    @Test
    fun defaultSettings_enablePeriodicLocalBackupDaily() {
        val defaults = EditorSettings()
        assertThat(defaults.autoLocalBackupEnabled).isTrue()
        assertThat(defaults.autoLocalBackupIntervalDays).isEqualTo(1)
        assertThat(defaults.hasCompletedBackupSetup).isFalse()
    }

    @Test
    fun autoLocalBackup_overwritesPreviousFileAndRestoresTransformedStrokes() = runBlocking {
        val note = repository.createNote("Physics Lab", paperSpec = PaperSpec.A4)
        val bundle = repository.loadNoteBundle(note.id)!!
        val pageId = bundle.pages.first().id
        val layerId = bundle.layers.first().id

        val transform = DisplayTransform.IDENTITY
            .translated(85f, -40f)
            .scaledXY(1.6f, 1.2f, pivotX = 120f, pivotY = 90f)
        val rawStroke = RawStrokeData(
            id = "stroke-transformed-1",
            pageId = pageId,
            layerId = layerId,
            creationTimeMs = 1234L,
            brushFamilyId = RawStrokeData.BRUSH_FOUNTAIN,
            brushSize = 5f,
            brushColorArgb = 0xFF1565C0.toInt(),
            points = listOf(
                StrokeSamplePoint(20f, 30f, 0L),
                StrokeSamplePoint(100f, 80f, 15L),
            ),
            transform = transform,
        )
        val bounds = rawStroke.computeWorldBounds()
        repository.upsertStroke(
            StrokeEntity(
                id = rawStroke.id,
                pageId = pageId,
                layerId = layerId,
                creationTimeMs = rawStroke.creationTimeMs,
                inkStrokeBlob = InkStrokeProtoCodec.encode(rawStroke),
                left = bounds.left,
                top = bounds.top,
                right = bounds.right,
                bottom = bounds.bottom,
                localTransform = transform.serialize(),
            ),
        )

        // First rolling backup
        val firstRes = localBackupManager.performAutoLocalBackup()
        assertThat(firstRes.success).isTrue()
        assertThat(firstRes.noteCount).isEqualTo(1)
        assertThat(firstRes.sizeBytes).isGreaterThan(0L)

        // Create a second note and run backup again -> MUST overwrite previous backup so only 1 file remains!
        repository.createNote("Biology Lab", paperSpec = PaperSpec.A4)
        val secondRes = localBackupManager.performAutoLocalBackup()
        assertThat(secondRes.success).isTrue()
        assertThat(secondRes.noteCount).isEqualTo(2)

        val backupFiles = localBackupManager.getAutoBackupDirectory().listFiles()?.filter { it.isFile }.orEmpty()
        assertThat(backupFiles.map(File::getName)).containsExactly(LocalBackupManager.AUTO_BACKUP_FILE_NAME)

        // Wipe DB and restore directly from the rolling auto-backup
        repository.deleteNotePermanently(note.id)
        assertThat(repository.loadNoteBundle(note.id)).isNull()

        val restoredCount = localBackupManager.restoreLatestAutoBackup()
        assertThat(restoredCount).isEqualTo(2)

        val reloaded = repository.loadNoteBundle(note.id)
        assertThat(reloaded).isNotNull()
        assertThat(reloaded!!.meta.title).isEqualTo("Physics Lab")
        val decodedStrokes = reloaded.strokesByPage[pageId].orEmpty().map {
            InkStrokeProtoCodec.decode(pageId, it.inkStrokeBlob)
        }
        assertThat(decodedStrokes).hasSize(1)
        assertThat(decodedStrokes.first().transform).isEqualTo(transform)
    }

    @Test
    fun autoLocalBackup_deduplicatesAndRestoresPdfsAndLockedNotesAfterFullWipe() = runBlocking {
        val pdfsDir = File(context.filesDir, "pdfs").apply { mkdirs() }
        val sharedPdf = File(pdfsDir, "textbook.pdf")
        val pdfBytes = "%PDF-1.4\n% FossNotes Test PDF Content\n1 0 obj<<>>endobj\ntrailer<<>>\n%%EOF\n".toByteArray()
        sharedPdf.writeBytes(pdfBytes)

        val note1 = repository.createPdfNote(
            title = "Anatomy Textbook",
            pdfFilePath = sharedPdf.absolutePath,
            pageSizesPt = listOf(595f to 842f),
        )
        val note2 = repository.createPdfNote(
            title = "Locked Anatomy Copy",
            pdfFilePath = sharedPdf.absolutePath,
            pageSizesPt = listOf(595f to 842f),
        )
        repository.setNoteLocked(note2.id, true)
        val originalOpenedAt = note1.lastOpenedAt

        val backupRes = localBackupManager.performAutoLocalBackup()
        assertThat(backupRes.success).isTrue()
        assertThat(backupRes.noteCount).isEqualTo(2)
        assertThat(backupRes.pdfCount).isEqualTo(1) // Deduplicated!

        // Verify outer zip contains exactly 1 pdfs/<sha>.pdf entry
        val backupFile = localBackupManager.getAutoBackupFile()
        val zipEntries = ArrayList<String>()
        java.util.zip.ZipInputStream(java.io.FileInputStream(backupFile)).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                zipEntries.add(e.name)
                zis.closeEntry()
                e = zis.nextEntry
            }
        }
        assertThat(zipEntries.count { it.startsWith("pdfs/") && it.endsWith(".pdf") }).isEqualTo(1)
        assertThat(zipEntries).contains("backup_manifest.json")

        // Verify backup did NOT clobber lastOpenedAt
        val metaAfterBackup = repository.getNoteMeta(note1.id)!!
        assertThat(metaAfterBackup.lastOpenedAt).isEqualTo(originalOpenedAt)

        // Simulate clearing app data: delete both notes AND delete the PDF file from disk!
        repository.deleteNotePermanently(note1.id)
        repository.deleteNotePermanently(note2.id)
        sharedPdf.delete()
        assertThat(sharedPdf.exists()).isFalse()

        // Ensure 0-note backup REFUSES to overwrite existing non-empty backup
        val zeroRes = localBackupManager.performAutoLocalBackup()
        assertThat(zeroRes.success).isFalse()
        assertThat(backupFile.exists() && backupFile.length() > 0L).isTrue()

        // Restore full backup and confirm PDF bytes, bindings, and locked flag are restored!
        val restoredCount = localBackupManager.restoreLatestAutoBackup()
        assertThat(restoredCount).isEqualTo(2)

        val restored1 = repository.loadNoteBundle(note1.id, markAsOpened = false)!!
        assertThat(restored1.meta.pdfFilePath).isNotEmpty()
        val restoredPdfFile = File(restored1.meta.pdfFilePath)
        assertThat(restoredPdfFile.exists()).isTrue()
        assertThat(restoredPdfFile.readBytes()).isEqualTo(pdfBytes)
        assertThat(restored1.pages.first().sourcePdfPath).isEqualTo(restored1.meta.pdfFilePath)

        val restored2 = repository.loadNoteBundle(note2.id, markAsOpened = false)!!
        assertThat(restored2.meta.isLocked).isTrue()
        assertThat(File(restored2.meta.pdfFilePath).readBytes()).isEqualTo(pdfBytes)
    }

    @Test
    fun standaloneFossnoteArchive_bundlesAndRestoresPdfBytes() = runBlocking {
        val pdfsDir = File(context.filesDir, "pdfs").apply { mkdirs() }
        val srcPdf = File(pdfsDir, "slides.pdf")
        val pdfBytes = "%PDF-1.4\n% Standalone Slide Deck\n%%EOF\n".toByteArray()
        srcPdf.writeBytes(pdfBytes)

        val note = repository.createPdfNote(
            title = "Lecture Slides",
            pdfFilePath = srcPdf.absolutePath,
            pageSizesPt = listOf(792f to 612f),
        )
        val exportedBytes = archiveBuilder.exportNoteToBytes(note.id)!!.second

        // Wipe note and PDF
        repository.deleteNotePermanently(note.id)
        srcPdf.delete()
        pdfsDir.listFiles()?.forEach { it.delete() }

        // Re-import standalone .fossnote with fresh ID
        val imported = archiveBuilder.importNoteFromBytes(exportedBytes, preserveIds = false)
        assertThat(imported.meta.pdfFilePath).isNotEmpty()
        assertThat(File(imported.meta.pdfFilePath).exists()).isTrue()
        assertThat(File(imported.meta.pdfFilePath).readBytes()).isEqualTo(pdfBytes)
    }

    @Test
    fun googleDriveSync_uploadsUpdatesDownloadsAndOverwritesCloudBackup() = runBlocking {
        val mockDrive = FakeGoogleDriveServer()
        val serverJob = launch(Dispatchers.IO) { mockDrive.serve() }
        try {
            val baseUrl = "http://127.0.0.1:${mockDrive.port}"
            cloudSyncManager.driveApiClient = GoogleDriveApiClient(
                httpClient = OkHttpClient(),
                apiBaseUrl = "$baseUrl/drive/v3",
                uploadBaseUrl = "$baseUrl/upload/drive/v3",
            )

            // 1. Create a local note and sync -> should upload via POST
            val localNote = repository.createNote("Synced Lecture")
            val settings = EditorSettings(
                cloudSyncEnabled = true,
                cloudBackupEnabled = true,
                cloudSyncProvider = "GOOGLE_DRIVE",
                googleAccessToken = "test-access-token",
            )
            val sync1 = cloudSyncManager.syncWithGoogleDrive("test-access-token", settings)
            assertThat(sync1.success).isTrue()
            assertThat(sync1.uploadedCount).isEqualTo(1)
            assertThat(sync1.downloadedCount).isEqualTo(0)
            assertThat(sync1.backupUploaded).isTrue()

            // Verify Drive has 1 note file + 1 rolling cloud backup zip
            val noteDriveFiles1 = mockDrive.files.values.filter { it.name == "${localNote.id}.fossnote" }
            val backupDriveFiles1 = mockDrive.files.values.filter { it.name == CloudSyncManager.CLOUD_BACKUP_ZIP_NAME }
            assertThat(noteDriveFiles1).hasSize(1)
            assertThat(backupDriveFiles1).hasSize(1)

            // 2. Rename local note (bumps modifiedAt) and sync again -> should PATCH in place without duplicates
            val newerTs = localNote.modifiedAt + 10_000L
            repository.renameNote(localNote.id, "Synced Lecture v2")
            repository.touchNoteModified(localNote.id, newerTs)

            val sync2 = cloudSyncManager.syncWithGoogleDrive("test-access-token", settings)
            assertThat(sync2.success).isTrue()
            assertThat(sync2.uploadedCount).isEqualTo(1)
            assertThat(mockDrive.patchCount.get()).isAtLeast(2) // updated note + updated backup zip
            assertThat(mockDrive.files.values.filter { it.name == "${localNote.id}.fossnote" }).hasSize(1)
            assertThat(mockDrive.files.values.filter { it.name == CloudSyncManager.CLOUD_BACKUP_ZIP_NAME }).hasSize(1)

            // 3. Delete note locally and sync -> should download it back from Google Drive!
            repository.deleteNotePermanently(localNote.id)
            assertThat(repository.loadNoteBundle(localNote.id)).isNull()

            val sync3 = cloudSyncManager.syncWithGoogleDrive("test-access-token", settings)
            assertThat(sync3.success).isTrue()
            assertThat(sync3.downloadedCount).isEqualTo(1)

            val restored = repository.loadNoteBundle(localNote.id)
            assertThat(restored).isNotNull()
            assertThat(restored!!.meta.title).isEqualTo("Synced Lecture v2")
        } finally {
            mockDrive.close()
            serverJob.cancel()
        }
    }

    /** Minimal local HTTP mock implementing the Google Drive REST API v3 endpoints used by FossNotes. */
    private class FakeGoogleDriveServer {
        data class StoredFile(
            val id: String,
            var name: String,
            var mimeType: String,
            var parentId: String,
            var bytes: ByteArray,
            var appProperties: Map<String, String>,
        )

        private val json = Json { ignoreUnknownKeys = true }
        private val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val port: Int get() = socket.localPort
        val files = ConcurrentHashMap<String, StoredFile>()
        val patchCount = AtomicInteger(0)
        private val idSeq = AtomicInteger(1)
        @Volatile
        private var running = true

        fun serve() {
            while (running) {
                val client = try {
                    socket.accept()
                } catch (_: Exception) {
                    break
                }
                runCatching {
                    client.use { handleClient(it) }
                }
            }
        }

        fun close() {
            running = false
            runCatching { socket.close() }
        }

        private fun handleClient(client: java.net.Socket) {
            val input = BufferedInputStream(client.getInputStream())
            val headerBytes = readUntilHeadersEnd(input)
            val headerText = headerBytes.toString(Charsets.ISO_8859_1)
            val lines = headerText.split("\r\n")
            val requestLine = lines.firstOrNull().orEmpty().split(" ")
            if (requestLine.size < 2) return
            val method = requestLine[0]
            val fullTarget = requestLine[1]
            val path = fullTarget.substringBefore("?")
            val query = fullTarget.substringAfter("?", "")
            val headers = HashMap<String, String>()
            for (i in 1 until lines.size) {
                val idx = lines[i].indexOf(':')
                if (idx > 0) {
                    headers[lines[i].substring(0, idx).trim().lowercase()] = lines[i].substring(idx + 1).trim()
                }
            }
            val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
            val body = ByteArray(contentLength)
            var read = 0
            while (read < contentLength) {
                val n = input.read(body, read, contentLength - read)
                if (n <= 0) break
                read += n
            }

            val out = client.getOutputStream()
            when {
                method == "GET" && path == "/drive/v3/files" -> {
                    val decodedQ = URLDecoder.decode(query, "UTF-8")
                    val matching = if (decodedQ.contains(GoogleDriveApiClient.FOLDER_MIME_TYPE)) {
                        files.values.filter { it.mimeType == GoogleDriveApiClient.FOLDER_MIME_TYPE }
                    } else {
                        files.values.filter { it.mimeType != GoogleDriveApiClient.FOLDER_MIME_TYPE }
                    }
                    val respJson = buildJsonObject {
                        put(
                            "files",
                            buildJsonArray {
                                for (f in matching) {
                                    add(fileToJson(f))
                                }
                            },
                        )
                    }.toString()
                    writeJson(out, 200, respJson)
                }

                method == "POST" && path == "/drive/v3/files" -> {
                    val obj = json.parseToJsonElement(body.toString(Charsets.UTF_8)).jsonObject
                    val id = "folder-${idSeq.getAndIncrement()}"
                    val stored = StoredFile(
                        id = id,
                        name = obj["name"]?.jsonPrimitive?.content ?: "FossNotes",
                        mimeType = obj["mimeType"]?.jsonPrimitive?.content ?: GoogleDriveApiClient.FOLDER_MIME_TYPE,
                        parentId = "",
                        bytes = ByteArray(0),
                        appProperties = emptyMap(),
                    )
                    files[id] = stored
                    writeJson(out, 200, fileToJson(stored).toString())
                }

                method == "GET" && path.startsWith("/drive/v3/files/") -> {
                    val fileId = path.removePrefix("/drive/v3/files/")
                    val stored = files[fileId]
                    if (stored == null) {
                        writeJson(out, 404, """{"error":{"message":"Not found"}}""")
                    } else if (query.contains("alt=media")) {
                        writeBytes(out, 200, "application/octet-stream", stored.bytes)
                    } else {
                        writeJson(out, 200, fileToJson(stored).toString())
                    }
                }

                (method == "POST" || method == "PATCH") && path.startsWith("/upload/drive/v3/files") -> {
                    val contentType = headers["content-type"].orEmpty()
                    val boundary = contentType.substringAfter("boundary=").trim()
                    val (metaJsonStr, mediaBytes) = parseMultipart(body, boundary)
                    val metaObj = json.parseToJsonElement(metaJsonStr).jsonObject
                    val name = metaObj["name"]?.jsonPrimitive?.content ?: "file"
                    val props = metaObj["appProperties"]?.jsonObject
                        ?.mapValues { (_, v) -> v.jsonPrimitive.content }
                        .orEmpty()

                    val stored = if (method == "PATCH") {
                        patchCount.incrementAndGet()
                        val fileId = path.removePrefix("/upload/drive/v3/files/")
                        val existing = files[fileId]!!
                        existing.name = name
                        existing.bytes = mediaBytes
                        existing.appProperties = props
                        existing
                    } else {
                        val id = "file-${idSeq.getAndIncrement()}"
                        StoredFile(
                            id = id,
                            name = name,
                            mimeType = "application/octet-stream",
                            parentId = "folder-1",
                            bytes = mediaBytes,
                            appProperties = props,
                        ).also { files[id] = it }
                    }
                    writeJson(out, 200, fileToJson(stored).toString())
                }

                else -> writeJson(out, 404, """{"error":{"message":"Unhandled $method $path"}}""")
            }
        }

        private fun fileToJson(f: StoredFile) = buildJsonObject {
            put("id", f.id)
            put("name", f.name)
            put("mimeType", f.mimeType)
            put("trashed", false)
            put("size", f.bytes.size.toString())
            put("modifiedTime", "2026-12-22T00:00:00.000Z")
            if (f.appProperties.isNotEmpty()) {
                put(
                    "appProperties",
                    buildJsonObject {
                        for ((k, v) in f.appProperties) put(k, v)
                    },
                )
            }
        }

        private fun parseMultipart(body: ByteArray, boundary: String): Pair<String, ByteArray> {
            val delim = "--$boundary".toByteArray(Charsets.ISO_8859_1)
            val positions = ArrayList<Int>()
            var pos = 0
            while (pos <= body.size - delim.size) {
                var matched = true
                for (i in delim.indices) {
                    if (body[pos + i] != delim[i]) {
                        matched = false
                        break
                    }
                }
                if (matched) {
                    positions.add(pos)
                    pos += delim.size
                } else {
                    pos++
                }
            }
            fun extractPartBody(startIdx: Int, endIdx: Int): ByteArray {
                val sep = "\r\n\r\n".toByteArray(Charsets.ISO_8859_1)
                var bodyStart = startIdx
                for (i in startIdx until endIdx - sep.size) {
                    if (body[i] == sep[0] && body[i + 1] == sep[1] && body[i + 2] == sep[2] && body[i + 3] == sep[3]) {
                        bodyStart = i + 4
                        break
                    }
                }
                var bodyEnd = endIdx
                if (bodyEnd >= 2 && body[bodyEnd - 2] == '\r'.code.toByte() && body[bodyEnd - 1] == '\n'.code.toByte()) {
                    bodyEnd -= 2
                }
                return body.copyOfRange(bodyStart, bodyEnd.coerceAtLeast(bodyStart))
            }
            val metaPart = extractPartBody(positions[0] + delim.size, positions[1]).toString(Charsets.UTF_8)
            val mediaPart = extractPartBody(positions[1] + delim.size, positions[2])
            return metaPart to mediaPart
        }

        private fun readUntilHeadersEnd(input: BufferedInputStream): ByteArray {
            val baos = ByteArrayOutputStream()
            var state = 0
            while (true) {
                val b = input.read()
                if (b < 0) break
                baos.write(b)
                state = when {
                    state == 0 && b == '\r'.code -> 1
                    state == 1 && b == '\n'.code -> 2
                    state == 2 && b == '\r'.code -> 3
                    state == 3 && b == '\n'.code -> break
                    else -> 0
                }
            }
            return baos.toByteArray()
        }

        private fun writeJson(out: java.io.OutputStream, code: Int, jsonBody: String) {
            writeBytes(out, code, "application/json; charset=UTF-8", jsonBody.toByteArray(Charsets.UTF_8))
        }

        private fun writeBytes(out: java.io.OutputStream, code: Int, mime: String, data: ByteArray) {
            val header = "HTTP/1.1 $code OK\r\nContent-Type: $mime\r\nContent-Length: ${data.size}\r\nConnection: close\r\n\r\n"
            out.write(header.toByteArray(Charsets.ISO_8859_1))
            out.write(data)
            out.flush()
        }
    }
}
