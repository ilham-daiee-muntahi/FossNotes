package com.fossnotes.feature.library
import com.fossnotes.core.designsystem.AppStrings
import com.fossnotes.core.designsystem.tr

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fossnotes.core.database.TrashedPageEntry
import com.fossnotes.core.designsystem.LucideIcons
import com.fossnotes.core.designsystem.NoteinIcons
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.model.Folder
import com.fossnotes.core.model.Label
import com.fossnotes.core.model.LibraryItemTypeFilter
import com.fossnotes.core.model.LibrarySortBy
import com.fossnotes.core.model.NoteMeta
import com.fossnotes.core.model.PaperOrientation
import com.fossnotes.core.model.PaperSpec
import com.fossnotes.core.model.PaperStyle
import com.fossnotes.core.model.PaperTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Bounded in-memory thumbnail cache so sorting/filtering never flickers or re-decodes PNGs from disk. */
private object LibraryThumbnailCache {
    private val cache = LruCache<String, ImageBitmap>(64)

    fun key(path: String, modifiedAt: Long): String = "$path#$modifiedAt"

    fun get(path: String, modifiedAt: Long): ImageBitmap? {
        if (path.isEmpty()) return null
        return cache.get(key(path, modifiedAt))
    }

    fun decodeAndCache(path: String, modifiedAt: Long, maxSidePx: Int = 360): ImageBitmap? {
        if (path.isEmpty()) return null
        val k = key(path, modifiedAt)
        cache.get(k)?.let { return it }
        val file = File(path)
        if (!file.exists()) return null
        val decoded = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            while (longest / (sample * 2) >= maxSidePx) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample.coerceAtLeast(1) }
            BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap()
        }.getOrNull() ?: return null
        cache.put(k, decoded)
        return decoded
    }
}

private val libraryShortDateFormat = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yy/MM/dd", Locale.getDefault())
}

private fun formatLibraryShortDate(timestampMs: Long): String {
    val ts = if (timestampMs > 0L) timestampMs else System.currentTimeMillis()
    return libraryShortDateFormat.get()?.format(Date(ts)) ?: ""
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BookshelfScreen(
    onFossNotes: (String) -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenDashboard: () -> Unit = {},
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = NoteinTheme.colors
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var drawerTab by remember { mutableIntStateOf(0) } // 0 = Browse, 1 = Folders, 2 = Labels
    var trashTab by remember { mutableIntStateOf(0) } // 0 = Notes & Folders, 1 = Deleted Pages
    var showCreateMenuSheet by remember { mutableStateOf(false) }
    var showStandardNoteDialog by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showNewLabelDialog by remember { mutableStateOf(false) }
    var showSearchField by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showSubSortMenu by remember { mutableStateOf(false) }
    var showTopMoreMenu by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedNoteIds by remember { mutableStateOf(setOf<String>()) }
    var showBatchMoveDialog by remember { mutableStateOf(false) }
    var renameTargetNote by remember { mutableStateOf<NoteMeta?>(null) }
    var renameTargetFolder by remember { mutableStateOf<Folder?>(null) }
    var moveTargetNote by remember { mutableStateOf<NoteMeta?>(null) }
    var labelTargetNote by remember { mutableStateOf<NoteMeta?>(null) }
    var pendingScanFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var showEmptyTrashDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(AppStrings.translate(msg))
        viewModel.clearStatusMessage()
    }

    LaunchedEffect(state.section) {
        selectedNoteIds = emptySet()
        selectionMode = false
        if (state.section != LibrarySection.TRASH) trashTab = 0
    }

    val importDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let { viewModel.importDocumentUri(it, onFossNotes) } }

    val importImageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri -> uri?.let { viewModel.importImageUriAsNote(it, "Imported Image", onFossNotes) } }

    val importPhotoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri -> uri?.let { viewModel.importImageUriAsNote(it, "Photo Note", onFossNotes) } }

    val scanDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { success ->
        val path = pendingScanFilePath
        pendingScanFilePath = null
        val file = path?.let { File(it) }
        if (success && file != null && file.exists()) {
            viewModel.createScannedDocumentNote(file.absolutePath, onFossNotes)
        }
    }

    val firstLaunchBackupTreeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            viewModel.completeFirstLaunchBackupFolder(uri)
        }
    }

    fun authenticateForLockedAction(title: String, subtitle: String, onAllowed: () -> Unit) {
        val activity = context as? FragmentActivity
        if (activity == null) {
            viewModel.showMessage("Authentication unavailable — locked note cannot be accessed")
            return
        }
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val canAuth = BiometricManager.from(activity).canAuthenticate(authenticators)
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            // NEVER fall through and allow access to a locked note when biometrics/PIN are unavailable
            viewModel.showMessage("Set up a device screen lock (PIN/Biometric) to access locked notes")
            return
        }
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onAllowed()
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }

    fun withNoteLockAuth(note: NoteMeta, subtitle: String, onAllowed: () -> Unit) {
        if (!note.isLocked) {
            onAllowed()
        } else {
            authenticateForLockedAction("Unlock \"${note.title}\"", subtitle, onAllowed)
        }
    }

    fun openNoteWithLockCheck(note: NoteMeta) {
        withNoteLockAuth(note, "Authenticate to open locked note") {
            onFossNotes(note.id)
        }
    }

    fun toggleSelection(noteId: String) {
        selectedNoteIds = if (noteId in selectedNoteIds) selectedNoteIds - noteId else selectedNoteIds + noteId
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        scrimColor = Color.Black.copy(alpha = 0.58f),
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = colors.surfaceBar,
                drawerContentColor = colors.textPrimary,
                drawerShape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
                modifier = Modifier.width(292.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                ) {
                    Spacer(Modifier.height(14.dp))

                    // Top Segmented Switcher: Browse | Folders | Labels
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(colors.drawerSegmentTrack)
                            .padding(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val tabs = listOf("Browse", "Folders", "Labels")
                        tabs.forEachIndexed { idx, label ->
                            val selected = drawerTab == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(if (selected) colors.drawerSegmentSelected else Color.Transparent)
                                    .clickable { drawerTab = idx },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                    color = if (selected) colors.textPrimary else colors.textPrimary.copy(alpha = 0.85f),
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    when (drawerTab) {
                        0 -> {
                            val items = listOf(
                                Triple(LibrarySection.ALL, "All", NoteinIcons.ArchiveBox),
                                Triple(LibrarySection.RECENT, "Recent", NoteinIcons.HistoryClock),
                                Triple(LibrarySection.FAVORITES, "Favorites", NoteinIcons.HeartOutline),
                                Triple(LibrarySection.TRASH, "Trash", NoteinIcons.Trash),
                            )
                            items.forEach { (sec, label, icon) ->
                                val selected = state.section == sec && state.folderStack.isEmpty()
                                DrawerPillRow(
                                    icon = icon,
                                    label = label,
                                    selected = selected,
                                    onClick = {
                                        viewModel.popToFolder(-1)
                                        viewModel.selectSection(sec)
                                        scope.launch { drawerState.close() }
                                    },
                                )
                            }
                        }

                        1 -> {
                            DrawerPillRow(
                                icon = NoteinIcons.Plus,
                                label = "New Folder",
                                selected = false,
                                onClick = {
                                    scope.launch { drawerState.close() }
                                    showNewFolderDialog = true
                                },
                            )
                            Spacer(Modifier.height(4.dp))
                            LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                                items(state.allFolders, key = { it.id }) { folder ->
                                    val selected = state.currentFolderId == folder.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 2.dp)
                                            .height(44.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) colors.drawerSelectedItemBg else Color.Transparent)
                                            .clickable {
                                                viewModel.openFolderFromDrawer(folder)
                                                scope.launch { drawerState.close() }
                                            }
                                            .padding(horizontal = 18.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Default.Folder,
                                            contentDescription = null,
                                            tint = Color(folder.coverColorArgb),
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Spacer(Modifier.width(14.dp))
                                        Text(
                                            text = folder.title,
                                            fontSize = 15.sp,
                                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }

                        else -> {
                            DrawerPillRow(
                                icon = NoteinIcons.Plus,
                                label = "New Label",
                                selected = false,
                                onClick = {
                                    scope.launch { drawerState.close() }
                                    showNewLabelDialog = true
                                },
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 2.dp)
                                    .height(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (state.section == LibrarySection.LABELS && state.selectedLabelId == null) {
                                            colors.drawerSelectedItemBg
                                        } else {
                                            Color.Transparent
                                        },
                                    )
                                    .clickable {
                                        viewModel.selectSection(LibrarySection.LABELS)
                                        viewModel.selectLabel(null)
                                        scope.launch { drawerState.close() }
                                    }
                                    .padding(horizontal = 18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Default.Label,
                                    contentDescription = null,
                                    tint = colors.iconPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(14.dp))
                                Text(tr("All Labeled"), fontSize = 15.sp, color = colors.textPrimary)
                            }
                            LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                                items(state.labels, key = { it.id }) { label ->
                                    val selected = state.section == LibrarySection.LABELS && state.selectedLabelId == label.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 2.dp)
                                            .height(44.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) colors.drawerSelectedItemBg else Color.Transparent)
                                            .clickable {
                                                viewModel.selectSection(LibrarySection.LABELS)
                                                viewModel.selectLabel(label.id)
                                                scope.launch { drawerState.close() }
                                            }
                                            .padding(horizontal = 18.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(Color(label.colorArgb)),
                                        )
                                        Spacer(Modifier.width(18.dp))
                                        Text(
                                            text = label.name,
                                            fontSize = 15.sp,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    // Double hairline divider matching screenshot 1 footer
                    HorizontalDivider(
                        color = colors.popoverDivider,
                        thickness = 1.dp,
                        modifier = Modifier.padding(horizontal = 18.dp),
                    )
                    Spacer(Modifier.height(22.dp))
                    HorizontalDivider(
                        color = colors.popoverDivider,
                        thickness = 1.dp,
                        modifier = Modifier.padding(horizontal = 18.dp),
                    )

                    // Bottom profile / dashboard row
                    val accountLabel = state.settings.cloudDriveAccount.ifBlank { "FossNotes" }
                    val avatarInitial = accountLabel.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "F"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                scope.launch { drawerState.close() }
                                onOpenDashboard()
                            }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(colors.drawerSelectedItemBg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = avatarInitial,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = accountLabel,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = NoteinIcons.DiamondBadge,
                            contentDescription = "Open Source Pro",
                            tint = colors.diamondGold,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvasBg),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Bar (matches Screenshot 2: #1C1C1E bg, hamburger left, 5 icons right, hairline bottom)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.canvasBg)
                        .statusBarsPadding()
                        .height(52.dp)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { scope.launch { drawerState.open() } },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            imageVector = LucideIcons.Menu,
                            contentDescription = "Menu",
                            tint = colors.iconPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    if (showSearchField) {
                        Spacer(Modifier.width(6.dp))
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                                .clip(CircleShape)
                                .background(colors.segmentTrack)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BasicTextField(
                                value = state.searchQuery,
                                onValueChange = viewModel::updateSearchQuery,
                                singleLine = true,
                                textStyle = TextStyle(color = colors.textPrimary, fontSize = 14.sp),
                                cursorBrush = SolidColor(colors.accentBlue),
                                modifier = Modifier.weight(1f),
                                decorationBox = { inner ->
                                    if (state.searchQuery.isEmpty()) {
                                        Text(
                                            tr("Search notes & PDFs…"),
                                            color = colors.textSecondary,
                                            fontSize = 14.sp,
                                        )
                                    }
                                    inner()
                                },
                            )
                            if (state.searchQuery.isNotEmpty()) {
                                Icon(
                                    imageVector = LucideIcons.X,
                                    contentDescription = "Clear",
                                    tint = colors.textSecondary,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { viewModel.updateSearchQuery("") },
                                )
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                    } else if (state.folderStack.isNotEmpty()) {
                        IconButton(
                            onClick = { viewModel.popToFolder(state.folderStack.lastIndex - 1) },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = LucideIcons.ChevronLeft,
                                contentDescription = "Up",
                                tint = colors.iconPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Text(
                            text = state.folderStack.last().title,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }

                    // Right action icons: Cloud, Search, Sort By, Grid/List Toggle, Settings, Multi-Select, More
                    IconButton(
                        onClick = {
                            if (state.settings.isCloudSyncReady) {
                                viewModel.triggerCloudSync()
                            } else {
                                viewModel.showMessage("Connect Google Drive or a Sync Folder in Settings")
                                onOpenSettings()
                            }
                        },
                        modifier = Modifier.size(34.dp),
                    ) {
                        if (state.syncState.isSyncing) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = colors.accentBlue,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Icon(
                                imageVector = LucideIcons.Cloud,
                                contentDescription = "Cloud Sync",
                                tint = if (state.settings.isCloudSyncReady) colors.accentBlue else colors.iconPrimary,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            showSearchField = !showSearchField
                            if (!showSearchField) viewModel.updateSearchQuery("")
                        },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = LucideIcons.Search,
                            contentDescription = "Search",
                            tint = if (showSearchField) colors.accentBlue else colors.iconPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showSortMenu = true },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = LucideIcons.ArrowUpDown,
                                contentDescription = tr("Sort by"),
                                tint = if (state.settings.librarySortBy != LibrarySortBy.MODIFIED_DESC) colors.accentBlue else colors.iconPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        LibrarySortDropdownMenu(
                            expanded = showSortMenu,
                            currentSort = state.settings.librarySortBy,
                            onSelect = { sort ->
                                showSortMenu = false
                                viewModel.setSortBy(sort)
                            },
                            onDismiss = { showSortMenu = false },
                        )
                    }
                    IconButton(
                        onClick = { viewModel.toggleGridMode() },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = if (state.isGridMode) LucideIcons.List else LucideIcons.LayoutGrid,
                            contentDescription = if (state.isGridMode) "Switch to List View" else "Switch to Grid View",
                            tint = colors.iconPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = LucideIcons.Settings,
                            contentDescription = "Settings",
                            tint = colors.iconPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            selectionMode = !selectionMode
                            if (!selectionMode) selectedNoteIds = emptySet()
                        },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = LucideIcons.CircleCheck,
                            contentDescription = "Select",
                            tint = if (selectionMode) colors.accentBlue else colors.iconPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showTopMoreMenu = true },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = LucideIcons.Ellipsis,
                                contentDescription = "More",
                                tint = colors.iconPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = showTopMoreMenu,
                            onDismissRequest = { showTopMoreMenu = false },
                            containerColor = colors.surfacePopover,
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        if (state.isGridMode) LucideIcons.List else LucideIcons.LayoutGrid,
                                        contentDescription = null,
                                        tint = colors.iconPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                text = { Text(if (state.isGridMode) tr("List View") else tr("Grid View"), color = colors.textPrimary) },
                                onClick = { showTopMoreMenu = false; viewModel.toggleGridMode() },
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(LucideIcons.FolderPlus, null, tint = colors.iconPrimary, modifier = Modifier.size(18.dp)) },
                                text = { Text(tr("New Folder"), color = colors.textPrimary) },
                                onClick = { showTopMoreMenu = false; showNewFolderDialog = true },
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Default.Label, null, tint = colors.iconPrimary, modifier = Modifier.size(18.dp)) },
                                text = { Text(tr("New Label"), color = colors.textPrimary) },
                                onClick = { showTopMoreMenu = false; showNewLabelDialog = true },
                            )
                            if (state.section == LibrarySection.TRASH && (state.folders.isNotEmpty() || state.notes.isNotEmpty() || state.trashedPages.isNotEmpty())) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(LucideIcons.Trash2, null, tint = Color(0xFFFF6B6B), modifier = Modifier.size(18.dp)) },
                                    text = { Text(tr("Empty Trash"), color = Color(0xFFFF6B6B)) },
                                    onClick = { showTopMoreMenu = false; showEmptyTrashDialog = true },
                                )
                            }
                            HorizontalDivider(color = colors.popoverDivider)
                            DropdownMenuItem(
                                leadingIcon = { Icon(LucideIcons.LayoutDashboard, null, tint = colors.iconPrimary, modifier = Modifier.size(18.dp)) },
                                text = { Text(tr("Dashboard & Stats"), color = colors.textPrimary) },
                                onClick = { showTopMoreMenu = false; onOpenDashboard() },
                            )
                        }
                    }
                }

                // Hairline separator below top bar
                HorizontalDivider(color = colors.divider, thickness = 1.dp)

                // Multi-Select Action Strip
                if (selectionMode) {
                    val visibleNotes = state.filteredNotes
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surfaceBar)
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "${selectedNoteIds.size} selected",
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        TextButton(onClick = {
                            selectedNoteIds = if (selectedNoteIds.size == visibleNotes.size) {
                                emptySet()
                            } else {
                                visibleNotes.map { it.id }.toSet()
                            }
                        }) {
                            Text(
                                if (selectedNoteIds.size == visibleNotes.size && visibleNotes.isNotEmpty()) "None" else "All",
                                color = colors.accentBlue,
                                fontSize = 13.sp,
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        if (selectedNoteIds.isNotEmpty()) {
                            val hasLockedSelected = visibleNotes.any { it.id in selectedNoteIds && it.isLocked }
                            if (state.section == LibrarySection.TRASH) {
                                IconButton(onClick = {
                                    viewModel.batchRestoreNotes(selectedNoteIds)
                                    selectedNoteIds = emptySet()
                                    selectionMode = false
                                }) {
                                    Icon(Icons.Default.RestoreFromTrash, "Restore", tint = colors.iconPrimary)
                                }
                                IconButton(onClick = {
                                    val ids = selectedNoteIds
                                    val runDelete = {
                                        viewModel.batchDeleteNotesForever(ids)
                                        selectedNoteIds = emptySet()
                                        selectionMode = false
                                    }
                                    if (hasLockedSelected) {
                                        authenticateForLockedAction("Delete Locked Notes", "Authenticate to permanently delete locked notes", runDelete)
                                    } else {
                                        runDelete()
                                    }
                                }) {
                                    Icon(Icons.Default.Delete, "Delete Forever", tint = Color(0xFFFF6B6B))
                                }
                            } else {
                                IconButton(onClick = {
                                    viewModel.batchToggleFavorite(selectedNoteIds, makeFavorite = true)
                                    selectedNoteIds = emptySet()
                                    selectionMode = false
                                }) {
                                    Icon(NoteinIcons.HeartOutline, "Favorite", tint = colors.iconPrimary, modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = { showBatchMoveDialog = true }) {
                                    Icon(Icons.Default.Folder, "Move", tint = colors.iconPrimary, modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = {
                                    val ids = selectedNoteIds
                                    val runTrash = {
                                        viewModel.batchMoveNotesToTrash(ids)
                                        selectedNoteIds = emptySet()
                                        selectionMode = false
                                    }
                                    if (hasLockedSelected) {
                                        authenticateForLockedAction("Trash Locked Notes", "Authenticate to move locked notes to Trash", runTrash)
                                    } else {
                                        runTrash()
                                    }
                                }) {
                                    Icon(NoteinIcons.Trash, "Trash", tint = Color(0xFFFF6B6B), modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                        TextButton(onClick = {
                            selectionMode = false
                            selectedNoteIds = emptySet()
                        }) {
                            Text(tr("Done"), color = colors.accentBlue, fontSize = 13.sp)
                        }
                    }
                }

                // In Trash Bin: 2-tab switcher (Notes & Folders | Deleted Pages)
                if (state.section == LibrarySection.TRASH) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 8.dp)
                            .height(38.dp)
                            .clip(CircleShape)
                            .background(colors.segmentTrack)
                            .padding(2.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val trashTabs = listOf(
                            "Notes & Folders (${state.folders.size + state.notes.size})",
                            "Deleted Pages (${state.trashedPages.size})",
                        )
                        trashTabs.forEachIndexed { idx, label ->
                            val selected = trashTab == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(if (selected) colors.segmentSelected else Color.Transparent)
                                    .clickable { trashTab = idx },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (selected) colors.textPrimary else colors.textPrimary.copy(alpha = 0.85f),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                } else {
                    // Full-width Segmented Type Filter Bar: All | PDF | Note | Folder
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 10.dp)
                            .height(38.dp)
                            .clip(CircleShape)
                            .background(colors.segmentTrack)
                            .padding(2.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LibraryItemTypeFilter.entries.forEach { filter ->
                            val selected = state.typeFilter == filter
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(if (selected) colors.segmentSelected else Color.Transparent)
                                    .clickable { viewModel.selectTypeFilter(filter) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = tr(filter.displayName),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (selected) colors.textPrimary else colors.textPrimary.copy(alpha = 0.88f),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                // Labels chip strip when viewing Labels section
                if (state.section == LibrarySection.LABELS) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        item {
                            FilterChip(
                                selected = state.selectedLabelId == null,
                                onClick = { viewModel.selectLabel(null) },
                                label = { Text(tr("All Labeled")) },
                            )
                        }
                        items(state.labels, key = { it.id }) { label ->
                            FilterChip(
                                selected = state.selectedLabelId == label.id,
                                onClick = { viewModel.selectLabel(label.id) },
                                label = { Text(label.name) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(label.colorArgb)),
                                    )
                                },
                            )
                        }
                        item {
                            TextButton(onClick = { showNewLabelDialog = true }) {
                                Text(tr("+ Label"), color = colors.accentBlue)
                            }
                        }
                    }
                }

                val folders = state.filteredFolders
                val notes = state.filteredNotes

                // Sub-header row: Folder breadcrumbs (or item count) on left + compact Sort By pill on right
                if (state.section != LibrarySection.TRASH || trashTab == 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (state.folderStack.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = tr("Home"),
                                    fontSize = 13.sp,
                                    color = colors.accentBlue,
                                    modifier = Modifier
                                        .clickable { viewModel.popToFolder(-1) }
                                        .padding(vertical = 4.dp),
                                )
                                state.folderStack.forEachIndexed { idx, folder ->
                                    Text(" / ", fontSize = 13.sp, color = colors.textMuted)
                                    Text(
                                        text = folder.title,
                                        fontSize = 13.sp,
                                        color = if (idx == state.folderStack.lastIndex) colors.textPrimary else colors.accentBlue,
                                        modifier = Modifier
                                            .clickable { viewModel.popToFolder(idx) }
                                            .padding(vertical = 4.dp),
                                    )
                                }
                            }
                        } else {
                            val totalCount = folders.size + notes.size
                            Text(
                                text = "$totalCount ${tr(if (totalCount == 1) "item" else "items")}",
                                fontSize = 12.sp,
                                color = colors.textMuted,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Box {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.surfaceBar,
                                border = BorderStroke(0.5.dp, colors.divider),
                                modifier = Modifier.clickable { showSubSortMenu = true },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                ) {
                                    Icon(
                                        imageVector = LucideIcons.ArrowUpDown,
                                        contentDescription = tr("Sort by"),
                                        tint = colors.accentBlue,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = tr(state.settings.librarySortBy.shortLabel),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                    )
                                    Icon(
                                        imageVector = LucideIcons.ChevronDown,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            }
                            LibrarySortDropdownMenu(
                                expanded = showSubSortMenu,
                                currentSort = state.settings.librarySortBy,
                                onSelect = { sort ->
                                    showSubSortMenu = false
                                    viewModel.setSortBy(sort)
                                },
                                onDismiss = { showSubSortMenu = false },
                            )
                        }
                    }
                }

                if (state.section == LibrarySection.TRASH && trashTab == 1) {
                    // Deleted Pages Trash Tab across all notes
                    if (state.trashedPages.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(tr("No deleted pages in Trash"), style = MaterialTheme.typography.titleMedium, color = colors.textSecondary)
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 112.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            items(state.trashedPages, key = { "tp_${it.page.id}" }) { entry ->
                                TrashedPageLibraryRow(
                                    entry = entry,
                                    onRestore = {
                                        if (entry.noteIsLocked) {
                                            authenticateForLockedAction("Restore Locked Page", "Authenticate to restore a page from \"${entry.noteTitle}\"") {
                                                viewModel.restoreTrashedPage(entry.page.id)
                                            }
                                        } else {
                                            viewModel.restoreTrashedPage(entry.page.id)
                                        }
                                    },
                                    onDeleteForever = {
                                        if (entry.noteIsLocked) {
                                            authenticateForLockedAction("Delete Locked Page", "Authenticate to permanently delete a page from \"${entry.noteTitle}\"") {
                                                viewModel.deleteTrashedPageForever(entry.page.noteId, entry.page.id)
                                            }
                                        } else {
                                            viewModel.deleteTrashedPageForever(entry.page.noteId, entry.page.id)
                                        }
                                    },
                                )
                            }
                        }
                    }
                } else if (folders.isEmpty() && notes.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = when (state.section) {
                                    LibrarySection.TRASH -> "Trash is empty"
                                    LibrarySection.FAVORITES -> "No starred items yet"
                                    LibrarySection.LABELS -> "No notes match this label"
                                    else -> "Tap + to create a note or import a PDF"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textSecondary,
                            )
                        }
                    }
                } else if (state.isGridMode) {
                    val gridState = rememberLazyGridState()
                    LaunchedEffect(state.settings.librarySortBy, state.section, state.currentFolderId) {
                        gridState.scrollToItem(0)
                    }
                    androidx.compose.foundation.layout.BoxWithConstraints(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    ) {
                        val gridCells = if (maxWidth < 600.dp) {
                            GridCells.Fixed(2)
                        } else {
                            GridCells.Adaptive(minSize = 156.dp)
                        }
                        LazyVerticalGrid(
                            columns = gridCells,
                            state = gridState,
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 112.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                        items(folders, key = { "f_${it.id}" }) { folder ->
                            FolderCard(
                                folder = folder,
                                inTrash = state.section == LibrarySection.TRASH,
                                onClick = {
                                    if (!selectionMode && state.section != LibrarySection.TRASH) {
                                        viewModel.openFolder(folder)
                                    }
                                },
                                onRename = { renameTargetFolder = folder },
                                onTrash = { viewModel.moveFolderToTrash(folder.id) },
                                onRestore = { viewModel.restoreFolder(folder.id) },
                                onDeleteForever = { viewModel.deleteFolderForever(folder.id) },
                            )
                        }
                        items(notes, key = { "n_${it.id}" }) { note ->
                            NoteCard(
                                note = note,
                                inTrash = state.section == LibrarySection.TRASH,
                                selectionMode = selectionMode,
                                isSelected = note.id in selectedNoteIds,
                                onClick = {
                                    if (selectionMode) toggleSelection(note.id)
                                    else if (state.section != LibrarySection.TRASH) openNoteWithLockCheck(note)
                                },
                                onToggleFavorite = { viewModel.toggleNoteFavorite(note) },
                                onRename = { withNoteLockAuth(note, "Authenticate to rename locked note") { renameTargetNote = note } },
                                onMove = { withNoteLockAuth(note, "Authenticate to move locked note") { moveTargetNote = note } },
                                onAssignLabels = { labelTargetNote = note },
                                onToggleLock = {
                                    if (note.isLocked) {
                                        withNoteLockAuth(note, "Authenticate to remove lock from this note") {
                                            viewModel.toggleNoteLocked(note)
                                        }
                                    } else {
                                        viewModel.toggleNoteLocked(note)
                                    }
                                },
                                onTrash = { withNoteLockAuth(note, "Authenticate to move locked note to Trash") { viewModel.moveNoteToTrash(note.id) } },
                                onRestore = { viewModel.restoreNote(note.id) },
                                onDeleteForever = { withNoteLockAuth(note, "Authenticate to permanently delete locked note") { viewModel.deleteNoteForever(note.id) } },
                            )
                        }
                    }
                    }
                } else {
                    val listState = rememberLazyListState()
                    LaunchedEffect(state.settings.librarySortBy, state.section, state.currentFolderId) {
                        listState.scrollToItem(0)
                    }
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 112.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        items(folders, key = { "lf_${it.id}" }) { folder ->
                            FolderListRow(
                                folder = folder,
                                inTrash = state.section == LibrarySection.TRASH,
                                onClick = {
                                    if (!selectionMode && state.section != LibrarySection.TRASH) {
                                        viewModel.openFolder(folder)
                                    }
                                },
                                onRename = { renameTargetFolder = folder },
                                onTrash = { viewModel.moveFolderToTrash(folder.id) },
                                onRestore = { viewModel.restoreFolder(folder.id) },
                                onDeleteForever = { viewModel.deleteFolderForever(folder.id) },
                            )
                        }
                        items(notes, key = { "ln_${it.id}" }) { note ->
                            NoteListRow(
                                note = note,
                                inTrash = state.section == LibrarySection.TRASH,
                                selectionMode = selectionMode,
                                isSelected = note.id in selectedNoteIds,
                                onClick = {
                                    if (selectionMode) toggleSelection(note.id)
                                    else if (state.section != LibrarySection.TRASH) openNoteWithLockCheck(note)
                                },
                                onToggleFavorite = { viewModel.toggleNoteFavorite(note) },
                                onRename = { withNoteLockAuth(note, "Authenticate to rename locked note") { renameTargetNote = note } },
                                onMove = { withNoteLockAuth(note, "Authenticate to move locked note") { moveTargetNote = note } },
                                onAssignLabels = { labelTargetNote = note },
                                onToggleLock = {
                                    if (note.isLocked) {
                                        withNoteLockAuth(note, "Authenticate to remove lock from this note") {
                                            viewModel.toggleNoteLocked(note)
                                        }
                                    } else {
                                        viewModel.toggleNoteLocked(note)
                                    }
                                },
                                onTrash = { withNoteLockAuth(note, "Authenticate to move locked note to Trash") { viewModel.moveNoteToTrash(note.id) } },
                                onRestore = { viewModel.restoreNote(note.id) },
                                onDeleteForever = { withNoteLockAuth(note, "Authenticate to permanently delete locked note") { viewModel.deleteNoteForever(note.id) } },
                            )
                        }
                    }
                }
            }

            // Stacked Dual Circular FABs (matches Screenshot 2 bottom-right)
            if (state.section != LibrarySection.TRASH) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 18.dp, bottom = 18.dp)
                        .navigationBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Surface(
                        onClick = { viewModel.createQuickNote(onFossNotes) },
                        shape = CircleShape,
                        color = colors.fabSecondary,
                        shadowElevation = 4.dp,
                        modifier = Modifier.size(42.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = NoteinIcons.EditPencil,
                                contentDescription = "Quick Note",
                                tint = Color(0xFFEAEAEF),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        onClick = { showCreateMenuSheet = true },
                        shape = CircleShape,
                        color = colors.fabPrimary,
                        shadowElevation = 6.dp,
                        modifier = Modifier.size(58.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = NoteinIcons.Plus,
                                contentDescription = "Create or Import",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
            )
        }
    }

    // Creation & Import Menu (+) Sheet
    if (showCreateMenuSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCreateMenuSheet = false },
            containerColor = colors.surfacePopover,
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                Text(
                    tr("Create & Import"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
                CreateMenuRow(Icons.Default.Bolt, "Quick Note", "Instant A4 ruled notebook") {
                    showCreateMenuSheet = false
                    viewModel.createQuickNote(onFossNotes)
                }
                CreateMenuRow(Icons.AutoMirrored.Filled.NoteAdd, "Standard Note", "Choose paper size, style & color") {
                    showCreateMenuSheet = false
                    showStandardNoteDialog = true
                }
                CreateMenuRow(Icons.Default.AllInclusive, "Infinite Canvas (2D)", "Unbounded 2D whiteboard with Mini Map") {
                    showCreateMenuSheet = false
                    viewModel.createInfiniteCanvas(onFossNotes)
                }
                CreateMenuRow(Icons.Default.ViewStream, "Vertical Scroll", "Endless downward page with no breaks") {
                    showCreateMenuSheet = false
                    viewModel.createVerticalScrollNote(onFossNotes)
                }
                CreateMenuRow(Icons.Default.CreateNewFolder, "New Folder", "Organize courses & projects") {
                    showCreateMenuSheet = false
                    showNewFolderDialog = true
                }
                HorizontalDivider(color = colors.popoverDivider, modifier = Modifier.padding(vertical = 6.dp))
                CreateMenuRow(Icons.Default.UploadFile, "Import Document", "PDF or Native .fossnote archive") {
                    showCreateMenuSheet = false
                    importDocumentLauncher.launch(arrayOf("application/pdf", "application/octet-stream", "application/zip", "*/*"))
                }
                CreateMenuRow(Icons.Default.Image, "Import Image", "Start a note from an image file") {
                    showCreateMenuSheet = false
                    importImageLauncher.launch("image/*")
                }
                CreateMenuRow(Icons.Default.PhotoLibrary, "Import Photo", "Pick a photo from gallery") {
                    showCreateMenuSheet = false
                    importPhotoLauncher.launch("image/*")
                }
                CreateMenuRow(Icons.Default.DocumentScanner, "Scan Document", "Capture page with device camera") {
                    showCreateMenuSheet = false
                    val scanDir = File(context.filesDir, "scans").apply { mkdirs() }
                    val file = File(scanDir, "scan_${UUID.randomUUID()}.jpg")
                    pendingScanFilePath = file.absolutePath
                    runCatching {
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        scanDocLauncher.launch(uri)
                    }
                }
            }
        }
    }

    if (showStandardNoteDialog) {
        PaperConfigDialog(
            onDismiss = { showStandardNoteDialog = false },
            onCreate = { title, spec, orientation, theme ->
                showStandardNoteDialog = false
                viewModel.createNote(title, spec, orientation, theme, onFossNotes)
            },
        )
    }

    if (showNewFolderDialog) {
        NewFolderDialog(
            onDismiss = { showNewFolderDialog = false },
            onConfirm = { title, colorArgb ->
                showNewFolderDialog = false
                viewModel.createFolder(title, colorArgb)
            },
        )
    }

    if (showNewLabelDialog) {
        NewLabelDialog(
            onDismiss = { showNewLabelDialog = false },
            onConfirm = { name, colorArgb ->
                showNewLabelDialog = false
                viewModel.createLabel(name, colorArgb)
            },
        )
    }

    if (showEmptyTrashDialog) {
        AlertDialog(
            onDismissRequest = { showEmptyTrashDialog = false },
            title = { Text(tr("Empty Trash")) },
            text = { Text(tr("Permanently delete all notes and folders in Trash? This cannot be undone.")) },
            confirmButton = {
                TextButton(onClick = {
                    showEmptyTrashDialog = false
                    val hasLockedTrash = state.notes.any { it.isLocked } || state.trashedPages.any { it.noteIsLocked }
                    if (hasLockedTrash) {
                        authenticateForLockedAction("Empty Trash", "Authenticate to permanently delete locked items in Trash") {
                            viewModel.emptyTrash()
                        }
                    } else {
                        viewModel.emptyTrash()
                    }
                }) { Text(tr("Empty Trash"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showEmptyTrashDialog = false }) { Text(tr("Cancel")) } },
        )
    }

    if (showBatchMoveDialog) {
        val hasLockedInBatchMove = state.notes.any { it.id in selectedNoteIds && it.isLocked }
        fun performBatchMove(targetFolderId: String?) {
            val ids = selectedNoteIds
            val doMove = {
                viewModel.batchMoveNotesToFolder(ids, targetFolderId)
                showBatchMoveDialog = false
                selectedNoteIds = emptySet()
                selectionMode = false
            }
            if (hasLockedInBatchMove) {
                showBatchMoveDialog = false
                authenticateForLockedAction("Move Locked Notes", "Authenticate to move locked notes", doMove)
            } else {
                doMove()
            }
        }
        AlertDialog(
            onDismissRequest = { showBatchMoveDialog = false },
            title = { Text("Move ${selectedNoteIds.size} item(s)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { performBatchMove(null) }) { Text(tr("Home (Root)")) }
                    state.allFolders.forEach { folder ->
                        TextButton(onClick = { performBatchMove(folder.id) }) { Text(folder.title) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBatchMoveDialog = false }) { Text(tr("Cancel")) } },
        )
    }

    renameTargetNote?.let { target ->
        SingleInputDialog(
            title = "Rename Note",
            initialValue = target.title,
            confirmLabel = "Save",
            onDismiss = { renameTargetNote = null },
            onConfirm = {
                renameTargetNote = null
                viewModel.renameNote(target.id, it)
            },
        )
    }

    renameTargetFolder?.let { target ->
        SingleInputDialog(
            title = "Rename Folder",
            initialValue = target.title,
            confirmLabel = "Save",
            onDismiss = { renameTargetFolder = null },
            onConfirm = {
                renameTargetFolder = null
                viewModel.renameFolder(target.id, it)
            },
        )
    }

    moveTargetNote?.let { target ->
        AlertDialog(
            onDismissRequest = { moveTargetNote = null },
            title = { Text("Move \"${target.title}\"") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        viewModel.moveNoteToFolder(target.id, null)
                        moveTargetNote = null
                    }) { Text(tr("Home (Root)")) }
                    state.allFolders.forEach { folder ->
                        TextButton(onClick = {
                            viewModel.moveNoteToFolder(target.id, folder.id)
                            moveTargetNote = null
                        }) { Text(folder.title) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { moveTargetNote = null }) { Text(tr("Cancel")) } },
        )
    }

    labelTargetNote?.let { target ->
        AlertDialog(
            onDismissRequest = { labelTargetNote = null },
            title = { Text("Labels for \"${target.title}\"") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (state.labels.isEmpty()) {
                        Text(tr("No labels created yet."))
                    }
                    state.labels.forEach { label ->
                        val attached = label.id in target.labelIds
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.toggleNoteLabel(target.id, label.id, !attached)
                                    labelTargetNote = target.copy(
                                        labelIds = if (attached) target.labelIds - label.id else target.labelIds + label.id,
                                    )
                                },
                        ) {
                            Checkbox(
                                checked = attached,
                                onCheckedChange = { checked ->
                                    viewModel.toggleNoteLabel(target.id, label.id, checked)
                                    labelTargetNote = target.copy(
                                        labelIds = if (checked) target.labelIds + label.id else target.labelIds - label.id,
                                    )
                                },
                            )
                            Box(Modifier.size(12.dp).clip(CircleShape).background(Color(label.colorArgb)))
                            Spacer(Modifier.width(8.dp))
                            Text(label.name)
                        }
                    }
                    TextButton(onClick = { showNewLabelDialog = true }) { Text(tr("+ Create New Label")) }
                }
            },
            confirmButton = { TextButton(onClick = { labelTargetNote = null }) { Text(tr("Done")) } },
        )
    }

    if (
        state.settingsLoaded &&
        !state.settings.hasCompletedBackupSetup &&
        state.settings.autoLocalBackupTreeUri.isBlank()
    ) {
        FirstLaunchBackupSetupDialog(
            onChooseFolder = { firstLaunchBackupTreeLauncher.launch(null) },
            onSkip = { viewModel.skipFirstLaunchBackupSetup() },
        )
    }
}

@Composable
private fun FirstLaunchBackupSetupDialog(
    onChooseFolder: () -> Unit,
    onSkip: () -> Unit,
) {
    val colors = NoteinTheme.colors
    AlertDialog(
        onDismissRequest = onSkip,
        containerColor = colors.surfacePopover,
        icon = {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.accentBlue.copy(alpha = if (colors.isDark) 0.22f else 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = LucideIcons.Folder,
                    contentDescription = null,
                    tint = colors.accentBlue,
                    modifier = Modifier.size(22.dp),
                )
            }
        },
        title = {
            Text(
                text = tr("Set Up Daily Local Backup"),
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Text(
                text = tr(
                    "Choose a folder on your device so FossNotes can automatically back up all your notes and PDFs every day. Each daily backup safely overwrites the previous archive to save storage, and you can change or disable this anytime in Settings.",
                ),
                color = colors.textSecondary,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
            )
        },
        confirmButton = {
            Button(onClick = onChooseFolder) {
                Text(tr("Choose Backup Folder"))
            }
        },
        dismissButton = {
            TextButton(onClick = onSkip) {
                Text(tr("Skip for now"), color = colors.textSecondary)
            }
        },
    )
}

@Composable
private fun DrawerPillRow(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = NoteinTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 2.dp)
            .height(48.dp)
            .clip(CircleShape)
            .background(if (selected) colors.drawerSelectedItemBg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) colors.textPrimary else colors.iconPrimary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CreateMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = NoteinTheme.colors
    ListItem(
        leadingContent = { Icon(icon, contentDescription = null, tint = colors.accentBlue) },
        headlineContent = { Text(tr(title), fontWeight = FontWeight.Medium, color = colors.textPrimary) },
        supportingContent = { Text(tr(subtitle), color = colors.textSecondary) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun FolderCoverGraphic(
    tint: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val bgTop = if (isDark) Color(0xFF1A1C22) else Color(0xFFF3F5FA)
    val tabColor = tint.copy(alpha = if (isDark) 0.78f else 0.72f)
    val bodyColor = tint
    val sheetColor = if (isDark) Color(0xFFE7ECF4) else Color.White
    val highlightColor = Color.White.copy(alpha = if (isDark) 0.16f else 0.24f)
    Canvas(modifier = modifier.background(bgTop)) {
        val w = size.width
        val h = size.height
        val padX = w * 0.13f
        val folderW = w - padX * 2f
        val folderH = folderW * 0.78f
        val topY = (h - folderH) * 0.50f
        val cornerR = folderW * 0.10f
        val tabW = folderW * 0.42f
        val tabH = folderH * 0.17f

        // Back folder plate + top tab
        val backPath = Path().apply {
            moveTo(padX + cornerR * 0.7f, topY)
            lineTo(padX + tabW - cornerR * 0.6f, topY)
            lineTo(padX + tabW + tabH * 0.55f, topY + tabH)
            lineTo(padX + folderW - cornerR, topY + tabH)
            lineTo(padX + folderW, topY + tabH + cornerR)
            lineTo(padX + folderW, topY + folderH - cornerR)
            lineTo(padX, topY + folderH - cornerR)
            lineTo(padX, topY + cornerR * 0.7f)
            close()
        }
        drawPath(backPath, color = tabColor)
        drawRoundRect(
            color = tabColor,
            topLeft = Offset(padX, topY),
            size = Size(tabW, tabH + cornerR),
            cornerRadius = CornerRadius(cornerR * 0.75f, cornerR * 0.75f),
        )

        // Subtle paper sheet peeking inside the folder
        drawRoundRect(
            color = sheetColor.copy(alpha = 0.92f),
            topLeft = Offset(padX + folderW * 0.08f, topY + tabH * 0.78f),
            size = Size(folderW * 0.84f, folderH * 0.34f),
            cornerRadius = CornerRadius(cornerR * 0.5f, cornerR * 0.5f),
        )

        // Front folder body
        val bodyTop = topY + tabH * 1.18f
        val bodyHeight = folderH - tabH * 1.18f
        drawRoundRect(
            color = bodyColor,
            topLeft = Offset(padX, bodyTop),
            size = Size(folderW, bodyHeight),
            cornerRadius = CornerRadius(cornerR, cornerR),
        )

        // Soft top bevel highlight for depth
        drawRoundRect(
            color = highlightColor,
            topLeft = Offset(padX + folderW * 0.04f, bodyTop + bodyHeight * 0.06f),
            size = Size(folderW * 0.92f, bodyHeight * 0.08f),
            cornerRadius = CornerRadius(cornerR * 0.4f, cornerR * 0.4f),
        )
    }
}

@Composable
private fun FolderCard(
    folder: Folder,
    inTrash: Boolean,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onTrash: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
) {
    val colors = NoteinTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }
    val folderTint = Color(folder.coverColorArgb)
    val dateLabel = remember(folder.modifiedAt) { formatLibraryShortDate(folder.modifiedAt) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceCard,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, top = 8.dp)
                    .aspectRatio(0.74f)
                    .clip(RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center,
            ) {
                FolderCoverGraphic(
                    tint = folderTint,
                    isDark = colors.isDark,
                    modifier = Modifier.fillMaxSize(),
                )

                // Overflow 3-dots menu (bottom-right inside cover, matching NoteCard)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(2.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .clickable { menuExpanded = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Options",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    if (menuExpanded) {
                        DropdownMenu(
                            expanded = true,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = colors.surfacePopover,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            if (!inTrash) {
                                DropdownMenuItem(text = { Text(tr("Rename"), color = colors.textPrimary) }, onClick = { menuExpanded = false; onRename() })
                                DropdownMenuItem(text = { Text(tr("Move to Trash"), color = Color(0xFFFF6B6B)) }, onClick = { menuExpanded = false; onTrash() })
                            } else {
                                DropdownMenuItem(text = { Text(tr("Restore"), color = colors.textPrimary) }, onClick = { menuExpanded = false; onRestore() })
                                DropdownMenuItem(text = { Text(tr("Delete Forever"), color = Color(0xFFFF6B6B)) }, onClick = { menuExpanded = false; onDeleteForever() })
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = folder.title,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    minLines = 2,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "$dateLabel · ${tr("Folder")}",
                    fontSize = 12.sp,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun TrashedPageLibraryRow(
    entry: TrashedPageEntry,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
) {
    val colors = NoteinTheme.colors
    val cachedThumb = if (!entry.noteIsLocked) {
        LibraryThumbnailCache.get(entry.page.thumbnailPath, entry.page.modifiedAt)
    } else null
    var thumbBmp by remember(entry.page.thumbnailPath, entry.page.modifiedAt, entry.noteIsLocked) {
        mutableStateOf(cachedThumb)
    }
    LaunchedEffect(entry.page.thumbnailPath, entry.page.modifiedAt, entry.noteIsLocked) {
        if (entry.noteIsLocked || entry.page.thumbnailPath.isEmpty()) {
            thumbBmp = null
        } else if (thumbBmp == null) {
            thumbBmp = withContext(Dispatchers.IO) {
                LibraryThumbnailCache.decodeAndCache(entry.page.thumbnailPath, entry.page.modifiedAt, maxSidePx = 180)
            }
        }
    }
    val dateLabel = remember(entry.page.trashedAt) {
        if (entry.page.trashedAt > 0L) {
            SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(entry.page.trashedAt))
        } else ""
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceCard,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(42.dp)
                    .height(56.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (entry.noteIsLocked) colors.surfaceBar else Color(entry.page.paperTheme.backgroundColorArgb))
                    .border(1.dp, colors.pillBorder, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = thumbBmp
                if (entry.noteIsLocked) {
                    Icon(LucideIcons.Lock, contentDescription = "Locked", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                } else if (bmp != null) {
                    Image(bitmap = bmp, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(Icons.Default.Description, null, tint = Color.Gray, modifier = Modifier.size(18.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                val pageNum = if (entry.page.deletedFromIndex >= 0) "Page ${entry.page.deletedFromIndex + 1}" else "Deleted Page"
                Text(
                    text = "${entry.noteTitle} · $pageNum",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (dateLabel.isNotBlank()) {
                    Text("Deleted $dateLabel", fontSize = 12.sp, color = colors.textSecondary)
                }
            }
            IconButton(onClick = onRestore) {
                Icon(Icons.Default.RestoreFromTrash, contentDescription = "Restore page", tint = colors.accentBlue)
            }
            IconButton(onClick = onDeleteForever) {
                Icon(Icons.Default.Delete, contentDescription = "Delete page forever", tint = Color(0xFFFF6B6B))
            }
        }
    }
}

@Composable
private fun NoteCard(
    note: NoteMeta,
    inTrash: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onAssignLabels: () -> Unit,
    onToggleLock: () -> Unit,
    onTrash: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
) {
    val colors = NoteinTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }
    val initialThumb = if (!note.isLocked) {
        LibraryThumbnailCache.get(note.thumbnailPath, note.modifiedAt)
    } else null
    var thumbBitmap by remember(note.thumbnailPath, note.modifiedAt, note.isLocked) {
        mutableStateOf(initialThumb)
    }
    LaunchedEffect(note.thumbnailPath, note.modifiedAt, note.isLocked) {
        if (note.isLocked || note.thumbnailPath.isEmpty()) {
            thumbBitmap = null
        } else if (thumbBitmap == null) {
            thumbBitmap = withContext(Dispatchers.IO) {
                LibraryThumbnailCache.decodeAndCache(note.thumbnailPath, note.modifiedAt)
            }
        }
    }
    val dateLabel = remember(note.modifiedAt) { formatLibraryShortDate(note.modifiedAt) }
    val pageLabel = if (note.unboundedNote) "∞" else "${note.totalPagesCount}P"
    val showLightBacking = note.isPdfDocument && !note.isLocked && thumbBitmap == null

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceCard,
        border = if (selectionMode && isSelected) BorderStroke(1.5.dp, colors.accentBlue) else null,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, top = 8.dp)
                    .aspectRatio(0.74f)
                    .clip(RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center,
            ) {
                val loadedThumb = thumbBitmap
                when {
                    loadedThumb != null && !note.isLocked -> {
                        Image(
                            bitmap = loadedThumb,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    note.isLocked -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF161618)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = NoteinIcons.LockOutline,
                                contentDescription = "Locked",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                    note.isPdfDocument -> {
                        // Crisp miniature white PDF sheet preview when thumbnail hasn't rendered yet
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.White),
                        ) {
                            drawRect(Color(0xFF155E6F), Offset.Zero, Size(size.width, size.height * 0.16f))
                            var y = size.height * 0.25f
                            val step = size.height * 0.065f
                            while (y < size.height * 0.90f) {
                                val lineW = if (y < size.height * 0.30f) size.width * 0.56f else size.width * 0.78f
                                drawRect(
                                    Color(0xFFDDE2E8),
                                    Offset(size.width * 0.10f, y),
                                    Size(lineW, 3f),
                                )
                                y += step
                            }
                        }
                    }
                    else -> {
                        // Dark ruled/dotted scratch-paper miniature matching Screenshot 2
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(if (colors.isDark) Color(0xFF131315) else Color(0xFFFCFCFD)),
                        ) {
                            val lineColor = if (colors.isDark) Color(0xFF28282C) else Color(0xFFE3E6EC)
                            if (note.unboundedNote) {
                                val step = size.width / 7f
                                var y = step
                                while (y < size.height) {
                                    var x = step
                                    while (x < size.width) {
                                        drawCircle(lineColor, radius = 1.6f, center = Offset(x, y))
                                        x += step
                                    }
                                    y += step
                                }
                            } else {
                                val step = size.height / 16f
                                var y = step * 1.4f
                                while (y < size.height - 6f) {
                                    drawLine(lineColor, Offset(6f, y), Offset(size.width - 6f, y), strokeWidth = 1f)
                                    y += step
                                }
                            }
                        }
                    }
                }

                // Multi-select checkbox badge (top-left)
                if (selectionMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) colors.accentBlue else Color.Black.copy(alpha = 0.45f))
                            .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) {
                            Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                }

                // Favorite heart (top-right inside thumbnail)
                if (!inTrash && !selectionMode) {
                    val hasRealThumb = thumbBitmap != null && !note.isLocked
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (hasRealThumb) Color.Black.copy(alpha = 0.24f) else Color.Transparent)
                            .clickable(onClick = onToggleFavorite),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (note.isFavorite) NoteinIcons.HeartFilled else NoteinIcons.HeartOutline,
                            contentDescription = "Favorite",
                            tint = when {
                                note.isFavorite -> colors.favoriteRed
                                hasRealThumb -> Color.White.copy(alpha = 0.92f)
                                showLightBacking -> Color(0xFF5A5A60)
                                else -> Color(0xFFB5B5BC)
                            },
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Overflow 3-dots menu (bottom-right inside thumbnail)
                if (!selectionMode) {
                    val hasRealThumb = thumbBitmap != null && !note.isLocked
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(2.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(if (hasRealThumb) Color.Black.copy(alpha = 0.22f) else Color.Transparent)
                                .clickable { menuExpanded = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Options",
                                tint = when {
                                    hasRealThumb -> Color.White.copy(alpha = 0.92f)
                                    showLightBacking -> Color(0xFF5A5A60)
                                    else -> Color(0xFFB5B5BC)
                                },
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        if (menuExpanded) {
                            DropdownMenu(
                                expanded = true,
                                onDismissRequest = { menuExpanded = false },
                                containerColor = colors.surfacePopover,
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                if (!inTrash) {
                                    DropdownMenuItem(text = { Text(tr("Rename"), color = colors.textPrimary) }, onClick = { menuExpanded = false; onRename() })
                                    DropdownMenuItem(text = { Text(tr("Labels"), color = colors.textPrimary) }, onClick = { menuExpanded = false; onAssignLabels() })
                                    DropdownMenuItem(text = { Text(tr("Move to Folder"), color = colors.textPrimary) }, onClick = { menuExpanded = false; onMove() })
                                    DropdownMenuItem(
                                        text = { Text(if (note.isLocked) "Unlock Note" else "Lock Note", color = colors.textPrimary) },
                                        onClick = { menuExpanded = false; onToggleLock() },
                                    )
                                    DropdownMenuItem(text = { Text(tr("Move to Trash"), color = Color(0xFFFF6B6B)) }, onClick = { menuExpanded = false; onTrash() })
                                } else {
                                    DropdownMenuItem(text = { Text(tr("Restore"), color = colors.textPrimary) }, onClick = { menuExpanded = false; onRestore() })
                                    DropdownMenuItem(text = { Text(tr("Delete Forever"), color = Color(0xFFFF6B6B)) }, onClick = { menuExpanded = false; onDeleteForever() })
                                }
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = note.title,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    minLines = 2,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "$dateLabel · $pageLabel",
                    fontSize = 12.sp,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun FolderListRow(
    folder: Folder,
    inTrash: Boolean,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onTrash: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
) {
    val colors = NoteinTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }
    val dateLabel = remember(folder.modifiedAt) { formatLibraryShortDate(folder.modifiedAt) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceCard,
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 9.dp, bottom = 9.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val folderTint = Color(folder.coverColorArgb)
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(folderTint.copy(alpha = if (colors.isDark) 0.18f else 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(LucideIcons.Folder, contentDescription = null, tint = folderTint, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(folder.title, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$dateLabel · ${tr("Folder")}", fontSize = 12.sp, color = colors.textSecondary)
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(LucideIcons.EllipsisVertical, contentDescription = "Options", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                }
                if (menuExpanded) {
                    DropdownMenu(
                        expanded = true,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = colors.surfacePopover,
                    ) {
                        if (!inTrash) {
                            DropdownMenuItem(text = { Text(tr("Rename"), color = colors.textPrimary) }, onClick = { menuExpanded = false; onRename() })
                            DropdownMenuItem(text = { Text(tr("Move to Trash"), color = Color(0xFFFF6B6B)) }, onClick = { menuExpanded = false; onTrash() })
                        } else {
                            DropdownMenuItem(text = { Text(tr("Restore"), color = colors.textPrimary) }, onClick = { menuExpanded = false; onRestore() })
                            DropdownMenuItem(text = { Text(tr("Delete Forever"), color = Color(0xFFFF6B6B)) }, onClick = { menuExpanded = false; onDeleteForever() })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteListRow(
    note: NoteMeta,
    inTrash: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onAssignLabels: () -> Unit,
    onToggleLock: () -> Unit,
    onTrash: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
) {
    val colors = NoteinTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }
    val dateLabel = remember(note.modifiedAt) { formatLibraryShortDate(note.modifiedAt) }
    val pageLabel = if (note.unboundedNote) "∞" else "${note.totalPagesCount}P"
    val itemTint = if (note.isPdfDocument) Color(0xFFE05252) else colors.accentBlue
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceCard,
        border = if (selectionMode && isSelected) BorderStroke(1.5.dp, colors.accentBlue) else null,
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 9.dp, bottom = 9.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectionMode) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) colors.accentBlue else Color.Transparent)
                        .border(1.5.dp, if (isSelected) colors.accentBlue else colors.textSecondary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
                Spacer(Modifier.width(12.dp))
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(itemTint.copy(alpha = if (colors.isDark) 0.18f else 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (note.isPdfDocument) Icons.Default.PictureAsPdf else Icons.Default.Description,
                    contentDescription = null,
                    tint = itemTint,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(note.title, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$dateLabel · $pageLabel", fontSize = 12.sp, color = colors.textSecondary)
            }
            if (note.isLocked) {
                Icon(Icons.Default.Lock, contentDescription = "Locked", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
            }
            if (!inTrash && !selectionMode) {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (note.isFavorite) NoteinIcons.HeartFilled else NoteinIcons.HeartOutline,
                        contentDescription = "Favorite",
                        tint = if (note.isFavorite) colors.favoriteRed else colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (!selectionMode) {
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(LucideIcons.EllipsisVertical, contentDescription = "Options", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                    }
                    if (menuExpanded) {
                        DropdownMenu(
                            expanded = true,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = colors.surfacePopover,
                        ) {
                            if (!inTrash) {
                                DropdownMenuItem(text = { Text(tr("Rename"), color = colors.textPrimary) }, onClick = { menuExpanded = false; onRename() })
                                DropdownMenuItem(text = { Text(tr("Labels"), color = colors.textPrimary) }, onClick = { menuExpanded = false; onAssignLabels() })
                                DropdownMenuItem(text = { Text(tr("Move to Folder"), color = colors.textPrimary) }, onClick = { menuExpanded = false; onMove() })
                                DropdownMenuItem(
                                    text = { Text(if (note.isLocked) "Unlock Note" else "Lock Note", color = colors.textPrimary) },
                                    onClick = { menuExpanded = false; onToggleLock() },
                                )
                                DropdownMenuItem(text = { Text(tr("Move to Trash"), color = Color(0xFFFF6B6B)) }, onClick = { menuExpanded = false; onTrash() })
                            } else {
                                DropdownMenuItem(text = { Text(tr("Restore"), color = colors.textPrimary) }, onClick = { menuExpanded = false; onRestore() })
                                DropdownMenuItem(text = { Text(tr("Delete Forever"), color = Color(0xFFFF6B6B)) }, onClick = { menuExpanded = false; onDeleteForever() })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NewFolderDialog(onDismiss: () -> Unit, onConfirm: (String, Int) -> Unit) {
    var title by remember { mutableStateOf("") }
    val colors = listOf(0xFF4A78C2.toInt(), 0xFF2E7D32.toInt(), 0xFFC62828.toInt(), 0xFF6A1B9A.toInt(), 0xFFEF6C00.toInt(), 0xFF00838F.toInt())
    var selectedColor by remember { mutableStateOf(colors.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("New Folder")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(tr("Folder name (e.g. Anatomy, Journal)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    colors.forEach { argb ->
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    if (argb == selectedColor) 3.dp else 1.dp,
                                    if (argb == selectedColor) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    CircleShape,
                                )
                                .clickable { selectedColor = argb },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(title, selectedColor) }) { Text(tr("Create")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

@Composable
private fun NewLabelDialog(onDismiss: () -> Unit, onConfirm: (String, Int) -> Unit) {
    var name by remember { mutableStateOf("") }
    val colors = listOf(0xFF1E88E5.toInt(), 0xFF43A047.toInt(), 0xFFE53935.toInt(), 0xFF8E24AA.toInt(), 0xFFFB8C00.toInt(), 0xFF00ACC1.toInt())
    var selectedColor by remember { mutableStateOf(colors.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Create Label")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(tr("Label name")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    colors.forEach { argb ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    if (argb == selectedColor) 3.dp else 1.dp,
                                    if (argb == selectedColor) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    CircleShape,
                                )
                                .clickable { selectedColor = argb },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(name, selectedColor) }) { Text(tr("Add")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

@Composable
private fun SingleInputDialog(
    title: String,
    initialValue: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(title)) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(value) }) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaperConfigDialog(
    onDismiss: () -> Unit,
    onCreate: (String, PaperSpec, PaperOrientation, PaperTheme) -> Unit,
) {
    var title by remember { mutableStateOf("Untitled Note") }
    var selectedSpec by remember { mutableStateOf(PaperSpec.A4) }
    var selectedOrientation by remember { mutableStateOf(PaperOrientation.PORTRAIT) }
    var selectedStyle by remember { mutableStateOf(PaperStyle.RULED) }
    var selectedTheme by remember { mutableStateOf(PaperTheme.WHITE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("New Standard Note")) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(tr("Title")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(tr("Paper Size"), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PaperSpec.ALL.forEach { spec ->
                        FilterChip(
                            selected = spec == selectedSpec,
                            onClick = { selectedSpec = spec },
                            label = { Text(tr(spec.displayName)) },
                        )
                    }
                }
                if (!selectedSpec.isUnbounded) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PaperOrientation.entries.forEach { ori ->
                            FilterChip(
                                selected = ori == selectedOrientation,
                                onClick = { selectedOrientation = ori },
                                label = { Text(if (ori == PaperOrientation.PORTRAIT) "Portrait" else "Landscape") },
                            )
                        }
                    }
                }
                Text(tr("Template"), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PaperStyle.entries.forEach { style ->
                        FilterChip(
                            selected = style == selectedStyle,
                            onClick = { selectedStyle = style },
                            label = { Text(tr(style.displayName)) },
                        )
                    }
                }
                Text(tr("Paper Color"), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PaperTheme.PRESETS.forEach { theme ->
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(theme.backgroundColorArgb))
                                .border(
                                    width = if (theme.id == selectedTheme.id) 2.5.dp else 1.dp,
                                    color = if (theme.id == selectedTheme.id) MaterialTheme.colorScheme.primary else Color.Gray,
                                    shape = CircleShape,
                                )
                                .clickable { selectedTheme = theme },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(title, selectedSpec, selectedOrientation, selectedTheme.copy(style = selectedStyle)) }) {
                Text(tr("Create"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

@Composable
private fun LibrarySortDropdownMenu(
    expanded: Boolean,
    currentSort: LibrarySortBy,
    onSelect: (LibrarySortBy) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = NoteinTheme.colors
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = colors.surfacePopover,
        shape = RoundedCornerShape(14.dp),
    ) {
        Text(
            text = tr("Sort by"),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textMuted,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
        HorizontalDivider(color = colors.popoverDivider)
        LibrarySortBy.entries.forEach { option ->
            val selected = option == currentSort
            DropdownMenuItem(
                text = {
                    Text(
                        text = tr(option.displayName),
                        fontSize = 13.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) colors.accentBlue else colors.textPrimary,
                    )
                },
                trailingIcon = {
                    if (selected) {
                        Icon(
                            imageVector = LucideIcons.Check,
                            contentDescription = null,
                            tint = colors.accentBlue,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                },
                onClick = { onSelect(option) },
            )
        }
    }
}

