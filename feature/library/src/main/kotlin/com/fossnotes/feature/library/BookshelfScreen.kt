package com.fossnotes.feature.library

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fossnotes.core.model.Folder
import com.fossnotes.core.model.Label
import com.fossnotes.core.model.LibraryItemTypeFilter
import com.fossnotes.core.model.NoteMeta
import com.fossnotes.core.model.PaperOrientation
import com.fossnotes.core.model.PaperSpec
import com.fossnotes.core.model.PaperStyle
import com.fossnotes.core.model.PaperTheme
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BookshelfScreen(
    onFossNotes: (String) -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenDashboard: () -> Unit = {},
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showCreateMenuSheet by remember { mutableStateOf(false) }
    var showStandardNoteDialog by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showNewLabelDialog by remember { mutableStateOf(false) }
    var showSearchField by remember { mutableStateOf(false) }
    var renameTargetNote by remember { mutableStateOf<NoteMeta?>(null) }
    var renameTargetFolder by remember { mutableStateOf<Folder?>(null) }
    var moveTargetNote by remember { mutableStateOf<NoteMeta?>(null) }
    var labelTargetNote by remember { mutableStateOf<NoteMeta?>(null) }
    var pendingScanFile by remember { mutableStateOf<File?>(null) }
    var showEmptyTrashDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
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
        val file = pendingScanFile
        if (success && file != null && file.exists()) {
            viewModel.createScannedDocumentNote(file.absolutePath, onFossNotes)
        }
    }

    fun openNoteWithLockCheck(note: NoteMeta) {
        if (!note.isLocked) {
            onFossNotes(note.id)
            return
        }
        val activity = context as? FragmentActivity
        if (activity == null) {
            onFossNotes(note.id)
            return
        }
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val canAuth = BiometricManager.from(activity).canAuthenticate(authenticators)
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            onFossNotes(note.id)
            return
        }
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onFossNotes(note.id)
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock \"${note.title}\"")
            .setSubtitle("Authenticate to open locked note")
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "FossNotes",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onClick = {
                        scope.launch { drawerState.close() }
                        onOpenDashboard()
                    }) {
                        Icon(Icons.Default.AccountCircle, contentDescription = "Dashboard")
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                // Core sidebar items: All, Recent, Favorites, Trash
                listOf(
                    LibrarySection.ALL to Icons.Default.Description,
                    LibrarySection.RECENT to Icons.Default.History,
                    LibrarySection.FAVORITES to Icons.Default.Star,
                    LibrarySection.TRASH to Icons.Default.Delete,
                ).forEach { (sec, icon) ->
                    NavigationDrawerItem(
                        icon = { Icon(icon, contentDescription = null) },
                        label = { Text(sec.label) },
                        selected = state.section == sec,
                        onClick = {
                            viewModel.selectSection(sec)
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text(
                    "ORGANIZE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )

                // Dedicated Folders & Labels tabs
                NavigationDrawerItem(
                    icon = { Icon(Icons.Default.Folder, contentDescription = null) },
                    label = { Text("Folders (${state.allFolders.size})") },
                    selected = state.section == LibrarySection.FOLDERS,
                    onClick = {
                        viewModel.selectSection(LibrarySection.FOLDERS)
                        scope.launch { drawerState.close() }
                    },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                NavigationDrawerItem(
                    icon = { Icon(Icons.Default.Label, contentDescription = null) },
                    label = { Text("Labels (${state.labels.size})") },
                    selected = state.section == LibrarySection.LABELS,
                    onClick = {
                        viewModel.selectSection(LibrarySection.LABELS)
                        scope.launch { drawerState.close() }
                    },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )

                // Quick folder shortcuts
                if (state.allFolders.isNotEmpty()) {
                    state.allFolders.take(6).forEach { folder ->
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Folder, contentDescription = null, tint = Color(folder.coverColorArgb)) },
                            label = { Text(folder.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            selected = state.currentFolderId == folder.id,
                            onClick = {
                                viewModel.popToFolder(-1)
                                viewModel.openFolder(folder)
                                scope.launch { drawerState.close() }
                            },
                            modifier = Modifier.padding(start = 24.dp, end = 12.dp),
                        )
                    }
                }

                Spacer(Modifier.weight(1f))
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                NavigationDrawerItem(
                    icon = { Icon(Icons.Default.AccountCircle, contentDescription = null) },
                    label = { Text("Dashboard & Stats") },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onOpenDashboard()
                    },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                NavigationDrawerItem(
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text("Settings") },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onOpenSettings()
                    },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                Spacer(Modifier.height(12.dp))
            }
        },
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "Menu")
                        }
                    },
                    title = {
                        if (showSearchField) {
                            OutlinedTextField(
                                value = state.searchQuery,
                                onValueChange = viewModel::updateSearchQuery,
                                placeholder = { Text("Search notes & PDFs…") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Text(
                                text = state.folderStack.lastOrNull()?.title ?: state.section.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    actions = {
                        if (state.section == LibrarySection.TRASH && (state.folders.isNotEmpty() || state.notes.isNotEmpty())) {
                            TextButton(onClick = { showEmptyTrashDialog = true }) {
                                Text("Empty Trash", color = MaterialTheme.colorScheme.error)
                            }
                        }
                        IconButton(onClick = {
                            showSearchField = !showSearchField
                            if (!showSearchField) viewModel.updateSearchQuery("")
                        }) {
                            Icon(Icons.Default.Search, contentDescription = "Search")
                        }
                        IconButton(onClick = viewModel::toggleGridMode) {
                            Icon(
                                if (state.isGridMode) Icons.Default.ViewList else Icons.Default.GridView,
                                contentDescription = "Toggle layout",
                            )
                        }
                        IconButton(onClick = onOpenDashboard) {
                            Icon(Icons.Default.AccountCircle, contentDescription = "Dashboard")
                        }
                    },
                )
            },
            floatingActionButton = {
                if (state.section != LibrarySection.TRASH) {
                    FloatingActionButton(onClick = { showCreateMenuSheet = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Create or Import")
                    }
                }
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                // File Type Filter Chips: All, PDF, Note, Folder
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(LibraryItemTypeFilter.entries) { filter ->
                        FilterChip(
                            selected = state.typeFilter == filter,
                            onClick = { viewModel.selectTypeFilter(filter) },
                            label = { Text(filter.displayName) },
                        )
                    }
                }

                // Labels tab bar when in LABELS section
                if (state.section == LibrarySection.LABELS) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        item {
                            FilterChip(
                                selected = state.selectedLabelId == null,
                                onClick = { viewModel.selectLabel(null) },
                                label = { Text("All Labeled") },
                            )
                        }
                        items(state.labels, key = { it.id }) { label ->
                            FilterChip(
                                selected = state.selectedLabelId == label.id,
                                onClick = { viewModel.selectLabel(label.id) },
                                label = { Text(label.name) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier.size(10.dp).clip(CircleShape)
                                            .background(Color(label.colorArgb)),
                                    )
                                },
                            )
                        }
                        item {
                            TextButton(onClick = { showNewLabelDialog = true }) {
                                Text("+ Label")
                            }
                        }
                    }
                }

                // Folder Breadcrumbs
                if (state.folderStack.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { viewModel.popToFolder(-1) }) { Text("Home") }
                        state.folderStack.forEachIndexed { idx, folder ->
                            Text(" / ", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(onClick = { viewModel.popToFolder(idx) }) { Text(folder.title) }
                        }
                    }
                }

                val folders = state.filteredFolders
                val notes = state.filteredNotes

                if (folders.isEmpty() && notes.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = when (state.section) {
                                    LibrarySection.TRASH -> "Trash is empty"
                                    LibrarySection.FAVORITES -> "No starred items yet"
                                    LibrarySection.LABELS -> "No notes match this label"
                                    else -> "Tap + to create a note or import a PDF"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else if (state.isGridMode) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 164.dp),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(folders, key = { "f_${it.id}" }) { folder ->
                            FolderCard(
                                folder = folder,
                                inTrash = state.section == LibrarySection.TRASH,
                                onClick = { if (state.section != LibrarySection.TRASH) viewModel.openFolder(folder) },
                                onRename = { renameTargetFolder = folder },
                                onTrash = { viewModel.moveFolderToTrash(folder.id) },
                                onRestore = { viewModel.restoreFolder(folder.id) },
                                onDeleteForever = { viewModel.deleteFolderForever(folder.id) },
                            )
                        }
                        items(notes, key = { "n_${it.id}" }) { note ->
                            NoteCard(
                                note = note,
                                labels = state.labels.filter { it.id in note.labelIds },
                                inTrash = state.section == LibrarySection.TRASH,
                                onClick = { if (state.section != LibrarySection.TRASH) openNoteWithLockCheck(note) },
                                onToggleFavorite = { viewModel.toggleNoteFavorite(note) },
                                onRename = { renameTargetNote = note },
                                onMove = { moveTargetNote = note },
                                onAssignLabels = { labelTargetNote = note },
                                onToggleLock = { viewModel.toggleNoteLocked(note) },
                                onTrash = { viewModel.moveNoteToTrash(note.id) },
                                onRestore = { viewModel.restoreNote(note.id) },
                                onDeleteForever = { viewModel.deleteNoteForever(note.id) },
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(folders, key = { "lf_${it.id}" }) { folder ->
                            FolderListRow(
                                folder = folder,
                                inTrash = state.section == LibrarySection.TRASH,
                                onClick = { if (state.section != LibrarySection.TRASH) viewModel.openFolder(folder) },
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
                                onClick = { if (state.section != LibrarySection.TRASH) openNoteWithLockCheck(note) },
                                onToggleFavorite = { viewModel.toggleNoteFavorite(note) },
                                onRename = { renameTargetNote = note },
                                onMove = { moveTargetNote = note },
                                onAssignLabels = { labelTargetNote = note },
                                onToggleLock = { viewModel.toggleNoteLocked(note) },
                                onTrash = { viewModel.moveNoteToTrash(note.id) },
                                onRestore = { viewModel.restoreNote(note.id) },
                                onDeleteForever = { viewModel.deleteNoteForever(note.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    // Creation & Import Menu (+) Sheet
    if (showCreateMenuSheet) {
        ModalBottomSheet(onDismissRequest = { showCreateMenuSheet = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                Text(
                    "Create & Import",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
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
                CreateMenuRow(Icons.Default.AllInclusive, "Infinite Canvas", "Unbounded whiteboard with Mini Map") {
                    showCreateMenuSheet = false
                    viewModel.createInfiniteCanvas(onFossNotes)
                }
                CreateMenuRow(Icons.Default.CreateNewFolder, "New Folder", "Organize courses & projects") {
                    showCreateMenuSheet = false
                    showNewFolderDialog = true
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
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
                    pendingScanFile = file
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
            title = { Text("Empty Trash") },
            text = { Text("Permanently delete all notes and folders in Trash? This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    showEmptyTrashDialog = false
                    viewModel.emptyTrash()
                }) { Text("Empty Trash", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showEmptyTrashDialog = false }) { Text("Cancel") } },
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
                    }) { Text("Home (Root)") }
                    state.allFolders.forEach { folder ->
                        TextButton(onClick = {
                            viewModel.moveNoteToFolder(target.id, folder.id)
                            moveTargetNote = null
                        }) { Text(folder.title) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { moveTargetNote = null }) { Text("Cancel") } },
        )
    }

    labelTargetNote?.let { target ->
        AlertDialog(
            onDismissRequest = { labelTargetNote = null },
            title = { Text("Labels for \"${target.title}\"") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (state.labels.isEmpty()) {
                        Text("No labels created yet.")
                    }
                    state.labels.forEach { label ->
                        val attached = label.id in target.labelIds
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable {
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
                    TextButton(onClick = { showNewLabelDialog = true }) { Text("+ Create New Label") }
                }
            },
            confirmButton = { TextButton(onClick = { labelTargetNote = null }) { Text("Done") } },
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
    ListItem(
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
        supportingContent = { Text(subtitle) },
        modifier = Modifier.clickable(onClick = onClick),
    )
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
    var menuExpanded by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.Folder,
                contentDescription = null,
                tint = Color(folder.coverColorArgb),
                modifier = Modifier.size(36.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = folder.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Options")
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    if (!inTrash) {
                        DropdownMenuItem(text = { Text("Rename") }, onClick = { menuExpanded = false; onRename() })
                        DropdownMenuItem(text = { Text("Move to Trash") }, onClick = { menuExpanded = false; onTrash() })
                    } else {
                        DropdownMenuItem(text = { Text("Restore") }, onClick = { menuExpanded = false; onRestore() })
                        DropdownMenuItem(text = { Text("Delete Forever") }, onClick = { menuExpanded = false; onDeleteForever() })
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteCard(
    note: NoteMeta,
    labels: List<Label>,
    inTrash: Boolean,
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
    var menuExpanded by remember { mutableStateOf(false) }
    val thumbBitmap = remember(note.thumbnailPath) {
        if (note.thumbnailPath.isNotEmpty() && File(note.thumbnailPath).exists()) {
            BitmapFactory.decodeFile(note.thumbnailPath)?.asImageBitmap()
        } else {
            null
        }
    }
    val dateLabel = remember(note.modifiedAt) {
        SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(note.modifiedAt))
    }

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.85f)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (thumbBitmap != null && !note.isLocked) {
                    Image(
                        bitmap = thumbBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = when {
                            note.isLocked -> Icons.Default.Lock
                            note.isPdfDocument -> Icons.Default.PictureAsPdf
                            else -> Icons.Default.Description
                        },
                        contentDescription = null,
                        tint = if (note.isPdfDocument) Color(0xFFC62828) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.size(44.dp),
                    )
                }

                // Type badge (PDF / ∞)
                if (note.isPdfDocument || note.unboundedNote) {
                    Surface(
                        color = if (note.isPdfDocument) Color(0xFFC62828) else MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                    ) {
                        Text(
                            text = if (note.isPdfDocument) "PDF" else "∞",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }

                if (!inTrash) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.align(Alignment.TopEnd),
                    ) {
                        Icon(
                            imageVector = if (note.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = "Favorite",
                            tint = if (note.isFavorite) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (note.isLocked) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(14.dp))
                        }
                        Text(
                            text = note.title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = if (note.unboundedNote) "Infinite · $dateLabel" else "${note.totalPagesCount}p · $dateLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (labels.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 3.dp)) {
                            labels.take(3).forEach { lbl ->
                                Box(Modifier.size(8.dp).clip(CircleShape).background(Color(lbl.colorArgb)))
                            }
                        }
                    }
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Options")
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        if (!inTrash) {
                            DropdownMenuItem(text = { Text("Rename") }, onClick = { menuExpanded = false; onRename() })
                            DropdownMenuItem(text = { Text("Labels") }, onClick = { menuExpanded = false; onAssignLabels() })
                            DropdownMenuItem(text = { Text("Move to Folder") }, onClick = { menuExpanded = false; onMove() })
                            DropdownMenuItem(
                                text = { Text(if (note.isLocked) "Unlock Note" else "Lock Note") },
                                onClick = { menuExpanded = false; onToggleLock() },
                            )
                            DropdownMenuItem(text = { Text("Move to Trash") }, onClick = { menuExpanded = false; onTrash() })
                        } else {
                            DropdownMenuItem(text = { Text("Restore") }, onClick = { menuExpanded = false; onRestore() })
                            DropdownMenuItem(text = { Text("Delete Forever") }, onClick = { menuExpanded = false; onDeleteForever() })
                        }
                    }
                }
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
    var menuExpanded by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 1.dp,
    ) {
        Row(modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Folder, contentDescription = null, tint = Color(folder.coverColorArgb))
            Spacer(Modifier.width(12.dp))
            Text(folder.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Options")
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    if (!inTrash) {
                        DropdownMenuItem(text = { Text("Rename") }, onClick = { menuExpanded = false; onRename() })
                        DropdownMenuItem(text = { Text("Move to Trash") }, onClick = { menuExpanded = false; onTrash() })
                    } else {
                        DropdownMenuItem(text = { Text("Restore") }, onClick = { menuExpanded = false; onRestore() })
                        DropdownMenuItem(text = { Text("Delete Forever") }, onClick = { menuExpanded = false; onDeleteForever() })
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
    var menuExpanded by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 1.dp,
    ) {
        Row(modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (note.isPdfDocument) Icons.Default.PictureAsPdf else Icons.Default.Description,
                contentDescription = null,
                tint = if (note.isPdfDocument) Color(0xFFC62828) else MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(note.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = if (note.unboundedNote) "Infinite Canvas" else "${note.totalPagesCount} pages",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (note.isLocked) {
                Icon(Icons.Default.Lock, contentDescription = "Locked", modifier = Modifier.size(18.dp))
            }
            if (!inTrash) {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (note.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                        contentDescription = "Favorite",
                        tint = if (note.isFavorite) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Options")
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    if (!inTrash) {
                        DropdownMenuItem(text = { Text("Rename") }, onClick = { menuExpanded = false; onRename() })
                        DropdownMenuItem(text = { Text("Labels") }, onClick = { menuExpanded = false; onAssignLabels() })
                        DropdownMenuItem(text = { Text("Move to Folder") }, onClick = { menuExpanded = false; onMove() })
                        DropdownMenuItem(
                            text = { Text(if (note.isLocked) "Unlock Note" else "Lock Note") },
                            onClick = { menuExpanded = false; onToggleLock() },
                        )
                        DropdownMenuItem(text = { Text("Move to Trash") }, onClick = { menuExpanded = false; onTrash() })
                    } else {
                        DropdownMenuItem(text = { Text("Restore") }, onClick = { menuExpanded = false; onRestore() })
                        DropdownMenuItem(text = { Text("Delete Forever") }, onClick = { menuExpanded = false; onDeleteForever() })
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
        title = { Text("New Folder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Folder name (e.g. Anatomy, Journal)") },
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
        confirmButton = { TextButton(onClick = { onConfirm(title, selectedColor) }) { Text("Create") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun NewLabelDialog(onDismiss: () -> Unit, onConfirm: (String, Int) -> Unit) {
    var name by remember { mutableStateOf("") }
    val colors = listOf(0xFF1E88E5.toInt(), 0xFF43A047.toInt(), 0xFFE53935.toInt(), 0xFF8E24AA.toInt(), 0xFFFB8C00.toInt(), 0xFF00ACC1.toInt())
    var selectedColor by remember { mutableStateOf(colors.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Label") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Label name") },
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
        confirmButton = { TextButton(onClick = { onConfirm(name, selectedColor) }) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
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
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(value) }) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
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
        title = { Text("New Standard Note") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Paper Size", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PaperSpec.ALL.forEach { spec ->
                        FilterChip(
                            selected = spec == selectedSpec,
                            onClick = { selectedSpec = spec },
                            label = { Text(spec.displayName) },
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
                Text("Template", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PaperStyle.entries.forEach { style ->
                        FilterChip(
                            selected = style == selectedStyle,
                            onClick = { selectedStyle = style },
                            label = { Text(style.displayName) },
                        )
                    }
                }
                Text("Paper Color", style = MaterialTheme.typography.labelLarge)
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
                Text("Create")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
