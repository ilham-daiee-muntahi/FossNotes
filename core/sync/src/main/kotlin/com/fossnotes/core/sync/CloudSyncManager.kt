package com.fossnotes.core.sync

import android.content.Context
import android.net.Uri
import com.fossnotes.core.database.EditorPreferences
import com.fossnotes.core.database.EditorSettings
import com.fossnotes.core.database.NoteRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class CloudSyncResult(
    val success: Boolean,
    val uploadedCount: Int = 0,
    val downloadedCount: Int = 0,
    val unchangedCount: Int = 0,
    val backupUploaded: Boolean = false,
    val summary: String,
    val errorMessage: String? = null,
)

data class CloudSyncUiState(
    val isSyncing: Boolean = false,
    val progressMessage: String = "",
    val lastResult: CloudSyncResult? = null,
)

/**
 * Real bidirectional Cloud Sync coordinator supporting:
 * 1) Direct Google Drive REST API v3 sync (`GOOGLE_DRIVE`) with automatic token refresh & in-place PATCH updates
 * 2) Android Storage Access Framework Sync Folder (`SYNC_FOLDER`) for DriveSync / FolderSync / Nextcloud / Syncthing
 */
@Singleton
class CloudSyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: NoteRepository,
    private val preferences: EditorPreferences,
    private val archiveBuilder: NoteArchiveBuilder,
    private val localBackupManager: LocalBackupManager,
    private val oauthManager: GoogleDriveOAuthManager,
) {
    companion object {
        const val CLOUD_BACKUP_ZIP_NAME = "fossnotes_cloud_backup.zip"
        const val FOSSNOTE_MIME = "application/octet-stream"
        private const val MODIFIED_TOLERANCE_MS = 1_500L
    }

    private val syncMutex = Mutex()
    private val _syncState = MutableStateFlow(CloudSyncUiState())
    val syncState: StateFlow<CloudSyncUiState> = _syncState.asStateFlow()

    internal var driveApiClient: GoogleDriveApiClient = GoogleDriveApiClient()

    suspend fun syncNow(): CloudSyncResult = syncMutex.withLock {
        val settings = preferences.settingsFlow.first()
        if (!settings.isCloudSyncReady) {
            val msg = if (settings.cloudSyncProvider == "SYNC_FOLDER") {
                "Choose a Sync Folder in Settings first"
            } else {
                "Sign in to Google Drive in Settings first"
            }
            val result = CloudSyncResult(success = false, summary = msg, errorMessage = msg)
            _syncState.value = CloudSyncUiState(isSyncing = false, lastResult = result)
            return@withLock result
        }

        _syncState.value = CloudSyncUiState(isSyncing = true, progressMessage = "Connecting...")
        val result = withContext(Dispatchers.IO) {
            try {
                when (settings.cloudSyncProvider) {
                    "SYNC_FOLDER" -> syncWithSafFolder(settings)
                    else -> syncWithGoogleDriveWithRetry(settings)
                }
            } catch (err: Exception) {
                val msg = err.message ?: "Cloud sync failed"
                CloudSyncResult(success = false, summary = msg, errorMessage = msg)
            }
        }
        if (result.success) {
            preferences.recordCloudSyncResult(result.summary)
        }
        _syncState.value = CloudSyncUiState(
            isSyncing = false,
            progressMessage = "",
            lastResult = result,
        )
        result
    }

    private suspend fun syncWithGoogleDriveWithRetry(settings: EditorSettings): CloudSyncResult {
        return try {
            val token = oauthManager.getValidAccessToken(forceRefresh = false)
            syncWithGoogleDrive(token, settings)
        } catch (_: GoogleDriveUnauthorizedException) {
            val refreshed = oauthManager.getValidAccessToken(forceRefresh = true)
            syncWithGoogleDrive(refreshed, settings)
        }
    }

    internal suspend fun syncWithGoogleDrive(
        accessToken: String,
        settings: EditorSettings,
    ): CloudSyncResult {
        _syncState.value = _syncState.value.copy(progressMessage = "Opening FossNotes folder on Google Drive...")
        val folderId = driveApiClient.findOrCreateFolder(
            accessToken = accessToken,
            folderName = GoogleDriveApiClient.DEFAULT_FOLDER_NAME,
            cachedFolderId = settings.googleDriveFolderId,
        )
        if (folderId != settings.googleDriveFolderId) {
            preferences.setGoogleDriveFolderId(folderId)
        }

        _syncState.value = _syncState.value.copy(progressMessage = "Comparing local and Drive notes...")
        val remoteFiles = driveApiClient.listFilesInFolder(accessToken, folderId)
        val remoteByNoteId = LinkedHashMap<String, DriveFileMeta>()
        var existingBackupFile: DriveFileMeta? = null
        for (rf in remoteFiles) {
            if (rf.name == CLOUD_BACKUP_ZIP_NAME) {
                existingBackupFile = rf
            } else if (rf.name.endsWith(".fossnote")) {
                val nid = rf.fossnotesNoteId ?: continue
                val prev = remoteByNoteId[nid]
                if (prev == null || rf.fossnotesModifiedAtMs > prev.fossnotesModifiedAtMs) {
                    remoteByNoteId[nid] = rf
                }
            }
        }

        val localNotes = repository.getAllActiveNoteMetas()
        val localById = localNotes.associateBy { it.id }
        val allNoteIds = LinkedHashSet<String>().apply {
            addAll(localById.keys)
            addAll(remoteByNoteId.keys)
        }

        var uploaded = 0
        var downloaded = 0
        var unchanged = 0

        for (noteId in allNoteIds) {
            val local = localById[noteId]
            val remote = remoteByNoteId[noteId]

            when {
                local != null && remote == null -> {
                    _syncState.value = _syncState.value.copy(progressMessage = "Uploading \"${local.title}\"...")
                    val exported = archiveBuilder.exportNoteToBytes(local.id) ?: continue
                    driveApiClient.uploadOrUpdateFile(
                        accessToken = accessToken,
                        folderId = folderId,
                        existingFileId = null,
                        fileName = "${local.id}.fossnote",
                        mimeType = FOSSNOTE_MIME,
                        contentBytes = exported.second,
                        appProperties = mapOf(
                            "fossnotesNoteId" to local.id,
                            "fossnotesModifiedAt" to local.modifiedAt.toString(),
                            "fossnotesTitle" to local.title.take(100),
                        ),
                    )
                    uploaded++
                }

                local == null && remote != null -> {
                    _syncState.value = _syncState.value.copy(progressMessage = "Downloading ${remote.name}...")
                    val bytes = driveApiClient.downloadFile(accessToken, remote.id)
                    if (bytes.isNotEmpty()) {
                        archiveBuilder.importNoteFromBytes(bytes, preserveIds = true)
                        downloaded++
                    }
                }

                local != null && remote != null -> {
                    val localMod = local.modifiedAt
                    val remoteMod = remote.fossnotesModifiedAtMs
                    when {
                        localMod > remoteMod + MODIFIED_TOLERANCE_MS -> {
                            _syncState.value = _syncState.value.copy(progressMessage = "Updating \"${local.title}\" on Drive...")
                            val exported = archiveBuilder.exportNoteToBytes(local.id) ?: continue
                            driveApiClient.uploadOrUpdateFile(
                                accessToken = accessToken,
                                folderId = folderId,
                                existingFileId = remote.id,
                                fileName = "${local.id}.fossnote",
                                mimeType = FOSSNOTE_MIME,
                                contentBytes = exported.second,
                                appProperties = mapOf(
                                    "fossnotesNoteId" to local.id,
                                    "fossnotesModifiedAt" to local.modifiedAt.toString(),
                                    "fossnotesTitle" to local.title.take(100),
                                ),
                            )
                            uploaded++
                        }

                        remoteMod > localMod + MODIFIED_TOLERANCE_MS -> {
                            _syncState.value = _syncState.value.copy(progressMessage = "Downloading newer \"${local.title}\"...")
                            val bytes = driveApiClient.downloadFile(accessToken, remote.id)
                            if (bytes.isNotEmpty()) {
                                archiveBuilder.importNoteFromBytes(bytes, preserveIds = true)
                                downloaded++
                            }
                        }

                        else -> unchanged++
                    }
                }
            }
        }

        var backupUploaded = false
        if (settings.cloudBackupEnabled) {
            _syncState.value = _syncState.value.copy(progressMessage = "Updating Google Drive backup snapshot...")
            val baos = ByteArrayOutputStream()
            localBackupManager.writeAllActiveNotesZip(baos)
            driveApiClient.uploadOrUpdateFile(
                accessToken = accessToken,
                folderId = folderId,
                existingFileId = existingBackupFile?.id,
                fileName = CLOUD_BACKUP_ZIP_NAME,
                mimeType = "application/zip",
                contentBytes = baos.toByteArray(),
                appProperties = mapOf("fossnotesBackupAt" to System.currentTimeMillis().toString()),
            )
            backupUploaded = true
        }

        val summary = formatSyncSummary(uploaded, downloaded, unchanged, backupUploaded)
        return CloudSyncResult(
            success = true,
            uploadedCount = uploaded,
            downloadedCount = downloaded,
            unchangedCount = unchanged,
            backupUploaded = backupUploaded,
            summary = summary,
        )
    }

    private suspend fun syncWithSafFolder(settings: EditorSettings): CloudSyncResult {
        val treeUri = Uri.parse(settings.cloudSyncFolderUri)
        val resolver = context.contentResolver
        _syncState.value = _syncState.value.copy(progressMessage = "Scanning sync folder...")

        val remoteFiles = SafTreeHelper.listFiles(resolver, treeUri)
        val remoteByNoteId = LinkedHashMap<String, SafFileEntry>()
        for (rf in remoteFiles) {
            if (rf.name.endsWith(".fossnote")) {
                val nid = rf.name.removeSuffix(".fossnote")
                remoteByNoteId[nid] = rf
            }
        }

        val localById = repository.getAllActiveNoteMetas().associateBy { it.id }
        val allIds = LinkedHashSet<String>().apply {
            addAll(localById.keys)
            addAll(remoteByNoteId.keys)
        }

        var uploaded = 0
        var downloaded = 0
        var unchanged = 0

        for (noteId in allIds) {
            val local = localById[noteId]
            val remote = remoteByNoteId[noteId]
            when {
                local != null && remote == null -> {
                    _syncState.value = _syncState.value.copy(progressMessage = "Writing \"${local.title}\"...")
                    val exported = archiveBuilder.exportNoteToBytes(local.id) ?: continue
                    SafTreeHelper.writeOrOverwriteFile(resolver, treeUri, "${local.id}.fossnote", FOSSNOTE_MIME) { os ->
                        os.write(exported.second)
                    }
                    uploaded++
                }

                local == null && remote != null -> {
                    _syncState.value = _syncState.value.copy(progressMessage = "Importing ${remote.name}...")
                    val bytes = SafTreeHelper.readFileBytes(resolver, remote.uri)
                    if (bytes != null && bytes.isNotEmpty()) {
                        archiveBuilder.importNoteFromBytes(bytes, preserveIds = true)
                        downloaded++
                    }
                }

                local != null && remote != null -> {
                    val localMod = local.modifiedAt
                    val remoteMod = remote.lastModifiedMs
                    when {
                        localMod > remoteMod + MODIFIED_TOLERANCE_MS -> {
                            _syncState.value = _syncState.value.copy(progressMessage = "Updating \"${local.title}\"...")
                            val exported = archiveBuilder.exportNoteToBytes(local.id) ?: continue
                            SafTreeHelper.writeOrOverwriteFile(resolver, treeUri, "${local.id}.fossnote", FOSSNOTE_MIME) { os ->
                                os.write(exported.second)
                            }
                            uploaded++
                        }

                        remoteMod > localMod + MODIFIED_TOLERANCE_MS -> {
                            _syncState.value = _syncState.value.copy(progressMessage = "Importing newer \"${local.title}\"...")
                            val bytes = SafTreeHelper.readFileBytes(resolver, remote.uri)
                            if (bytes != null && bytes.isNotEmpty()) {
                                archiveBuilder.importNoteFromBytes(bytes, preserveIds = true)
                                downloaded++
                            }
                        }

                        else -> unchanged++
                    }
                }
            }
        }

        var backupUploaded = false
        if (settings.cloudBackupEnabled) {
            _syncState.value = _syncState.value.copy(progressMessage = "Overwriting folder backup snapshot...")
            val baos = ByteArrayOutputStream()
            localBackupManager.writeAllActiveNotesZip(baos)
            val zipBytes = baos.toByteArray()
            SafTreeHelper.writeOrOverwriteFile(resolver, treeUri, CLOUD_BACKUP_ZIP_NAME, "application/zip") { os ->
                os.write(zipBytes)
            }
            backupUploaded = true
        }

        val summary = formatSyncSummary(uploaded, downloaded, unchanged, backupUploaded)
        return CloudSyncResult(
            success = true,
            uploadedCount = uploaded,
            downloadedCount = downloaded,
            unchangedCount = unchanged,
            backupUploaded = backupUploaded,
            summary = summary,
        )
    }

    private fun formatSyncSummary(
        uploaded: Int,
        downloaded: Int,
        unchanged: Int,
        backupUploaded: Boolean,
    ): String {
        val parts = ArrayList<String>()
        if (uploaded > 0) parts.add("↑$uploaded uploaded")
        if (downloaded > 0) parts.add("↓$downloaded downloaded")
        if (parts.isEmpty()) {
            parts.add(if (unchanged > 0) "$unchanged note(s) up to date" else "No notes to sync")
        }
        if (backupUploaded) parts.add("backup updated")
        return "Synced: ${parts.joinToString(", ")}"
    }
}
