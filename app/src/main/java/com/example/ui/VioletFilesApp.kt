package com.example.ui

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TableChart
import com.example.ui.components.MediaFormats
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.model.FileCategory
import com.example.model.ManagedFile
import com.example.ui.screens.BrowserScope
import com.example.ui.screens.ConverterHubScreen
import com.example.ui.screens.DocumentEditorScreen
import com.example.ui.screens.DocumentViewerHubScreen
import com.example.ui.screens.EditorKind
import com.example.ui.screens.FileBrowserScreen
import com.example.ui.screens.FilePreviewScreen
import com.example.ui.screens.FilesHomeScreen
import com.example.ui.screens.SafeFolderScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.VioletFilesTheme
import com.example.util.FileUtils
import com.example.util.StoragePermissions
import kotlinx.coroutines.launch

private const val ROUTE_HOME = "home"
private const val ROUTE_BROWSER = "browser/{scopeKey}"
private const val ROUTE_SAFE = "safe"
private const val ROUTE_CONVERTER = "converter"
private const val ROUTE_PREVIEW = "preview"
private const val ROUTE_DOC_VIEWER = "doc_viewer"
private const val ROUTE_EDITOR = "editor"

@Composable
fun VioletFilesApp(viewModel: FilesViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val conversionState by viewModel.conversionState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var previewTargetId by remember { mutableStateOf<String?>(null) }
    var editorTargetFileId by remember { mutableStateOf<String?>(null) }
    var editorNewKind by remember { mutableStateOf<EditorKind?>(null) }
    var editorTemplateId by remember { mutableStateOf<String?>(null) }
    var promptedOnStartup by remember { mutableStateOf(false) }
    var promptedRuntimeMedia by remember { mutableStateOf(false) }

    // Android 11+ All Files Access (MANAGE_EXTERNAL_STORAGE) Settings launcher
    val manageAllFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.onResumeCheckPermission()
    }

    // Runtime media & legacy storage permissions launcher (Android 7-16)
    val runtimeMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.onResumeCheckPermission()
    }

    fun requestAllFilesAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                manageAllFilesLauncher.launch(StoragePermissions.createAllFilesAccessIntent(context))
            }.onFailure {
                Toast.makeText(context, "Unable to open All Files Access settings", Toast.LENGTH_SHORT).show()
            }
        } else {
            runtimeMediaLauncher.launch(StoragePermissions.runtimeMediaPermissions())
        }
    }

    // Request MANAGE_EXTERNAL_STORAGE (or runtime media permissions on Android <11) on startup
    LaunchedEffect(Unit) {
        if (!promptedOnStartup && !StoragePermissions.hasAllFilesAccess(context)) {
            promptedOnStartup = true
            requestAllFilesAccess()
        } else if (!StoragePermissions.hasMediaAccess(context) && !promptedRuntimeMedia) {
            promptedRuntimeMedia = true
            runtimeMediaLauncher.launch(StoragePermissions.runtimeMediaPermissions())
        }
    }

    // Re-check All Files Access & Media access whenever returning from Settings or permission modal
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onResumeCheckPermission()
                if (promptedOnStartup && !promptedRuntimeMedia && !StoragePermissions.hasMediaAccess(context)) {
                    promptedRuntimeMedia = true
                    runtimeMediaLauncher.launch(StoragePermissions.runtimeMediaPermissions())
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun openExternal(file: ManagedFile) {
        FileUtils.openExternally(context, file).onFailure {
            Toast.makeText(context, "No external app found to open ${file.extension.uppercase()}", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareFile(file: ManagedFile) {
        FileUtils.shareFile(context, file).onFailure {
            Toast.makeText(context, "Unable to share ${file.name}", Toast.LENGTH_SHORT).show()
        }
    }

    fun navigateToPreview(file: ManagedFile) {
        previewTargetId = file.id
        navController.navigate(ROUTE_PREVIEW)
    }

    fun navigateToConverter(file: ManagedFile?) {
        viewModel.selectFileForConverter(file)
        navController.navigate(ROUTE_CONVERTER)
    }

    fun navigateToEditor(
        file: ManagedFile? = null,
        newKind: EditorKind? = null,
        templateId: String? = null
    ) {
        editorTargetFileId = file?.id
        editorNewKind = newKind
        editorTemplateId = templateId
        navController.navigate(ROUTE_EDITOR)
    }

    VioletFilesTheme(themeMode = uiState.themeMode) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(
                    drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 24.dp)
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                text = "NANTEZFILES",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "File Manager, Viewer, Editors & Converter",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        NavigationDrawerItem(
                            label = { Text("Browse Home") },
                            icon = { Icon(Icons.Rounded.Home, null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.popBackStack(ROUTE_HOME, inclusive = false)
                            },
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                        NavigationDrawerItem(
                            label = { Text("Universal Converter") },
                            icon = { Icon(Icons.Rounded.SwapHoriz, null, tint = MaterialTheme.colorScheme.primary) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navigateToConverter(null)
                            },
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                        NavigationDrawerItem(
                            label = { Text("Internal Storage") },
                            icon = { Icon(Icons.Rounded.PhoneAndroid, null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate("browser/INTERNAL")
                            },
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                        NavigationDrawerItem(
                            label = { Text("Starred") },
                            icon = { Icon(Icons.Rounded.Star, null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate("browser/STARRED")
                            },
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                        NavigationDrawerItem(
                            label = { Text("Safe Folder") },
                            icon = { Icon(Icons.Rounded.Lock, null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(ROUTE_SAFE)
                            },
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )

                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                        Text(
                            text = "Document Viewer & Editors",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
                        )
                        NavigationDrawerItem(
                            label = { Text("Document Viewer (All Docs)") },
                            icon = { Icon(Icons.Rounded.MenuBook, null, tint = MaterialTheme.colorScheme.primary) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(ROUTE_DOC_VIEWER)
                            },
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .testTag("drawer_doc_viewer")
                        )
                        NavigationDrawerItem(
                            label = { Text("Document Editors Hub") },
                            icon = { Icon(Icons.Rounded.EditNote, null, tint = MaterialTheme.colorScheme.primary) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navigateToEditor(null, null)
                            },
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .testTag("drawer_editors_hub")
                        )
                        NavigationDrawerItem(
                            label = { Text("Word Editor (.docx)") },
                            icon = { Icon(Icons.Rounded.Description, null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navigateToEditor(null, EditorKind.WORD)
                            },
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .testTag("drawer_word_editor")
                        )
                        NavigationDrawerItem(
                            label = { Text("PDF Editor (.pdf)") },
                            icon = { Icon(Icons.Rounded.PictureAsPdf, null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navigateToEditor(null, EditorKind.PDF)
                            },
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .testTag("drawer_pdf_editor")
                        )
                        NavigationDrawerItem(
                            label = { Text("Excel & Sheet Editor") },
                            icon = { Icon(Icons.Rounded.TableChart, null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navigateToEditor(null, EditorKind.EXCEL)
                            },
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .testTag("drawer_excel_editor")
                        )
                        NavigationDrawerItem(
                            label = { Text("Slides Editor (.pptx)") },
                            icon = { Icon(Icons.Rounded.Slideshow, null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navigateToEditor(null, EditorKind.SLIDES, "pptx_pitch")
                            },
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .testTag("drawer_slides_editor")
                        )

                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                        if (!uiState.hasAllFilesAccess) {
                            NavigationDrawerItem(
                                label = { Text("Grant All Files Access") },
                                icon = { Icon(Icons.Rounded.Security, null, tint = MaterialTheme.colorScheme.primary) },
                                selected = false,
                                onClick = {
                                    scope.launch { drawerState.close() }
                                    requestAllFilesAccess()
                                },
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                        }

                        NavigationDrawerItem(
                            label = { Text("Refresh Storage Index") },
                            icon = { Icon(Icons.Rounded.Refresh, null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                viewModel.performManualScan()
                            },
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )

                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                            Text(
                                text = "Theme",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AppThemeMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = uiState.themeMode == mode,
                                        onClick = { viewModel.setThemeMode(mode) },
                                        label = { Text(mode.label) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = when (mode) {
                                                    AppThemeMode.DARK -> Icons.Rounded.DarkMode
                                                    AppThemeMode.LIGHT -> Icons.Rounded.LightMode
                                                    AppThemeMode.SYSTEM -> Icons.Rounded.SettingsBrightness
                                                },
                                                contentDescription = null
                                            )
                                        }
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "FileObserver & MediaStore ContentObserver sync single-item additions & deletes instantaneously.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        ) {
            Scaffold(
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
            ) { outerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = ROUTE_HOME,
                    modifier = Modifier.padding(bottom = 0.dp)
                ) {
                    composable(ROUTE_HOME) {
                        FilesHomeScreen(
                            uiState = uiState,
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            onSearchQueryChange = viewModel::setSearchQuery,
                            onCycleTheme = viewModel::cycleThemeMode,
                            onManualRescan = { viewModel.performManualScan() },
                            onRequestAllFilesAccess = ::requestAllFilesAccess,
                            onOpenRecentAll = { navController.navigate("browser/RECENT") },
                            onOpenCategory = { cat -> navController.navigate("browser/${cat.name}") },
                            onOpenStarred = { navController.navigate("browser/STARRED") },
                            onOpenSafeFolder = { navController.navigate(ROUTE_SAFE) },
                            onOpenInternalStorage = { navController.navigate("browser/INTERNAL") },
                            onOpenConverterHub = { navigateToConverter(null) },
                            onPreviewFile = ::navigateToPreview,
                            onEditFile = { file -> navigateToEditor(file, null) },
                            onOpenCreateHub = { navigateToEditor(null, null) },
                            onConvertFile = ::navigateToConverter,
                            onToggleStar = viewModel::toggleStar,
                            onRenameFile = viewModel::renameFile,
                            onMoveSafe = viewModel::moveToSafeFolder,
                            onExportDownloads = viewModel::exportToDownloads,
                            onShareFile = ::shareFile,
                            onOpenExternal = ::openExternal,
                            onDeleteFile = { viewModel.deleteFiles(listOf(it)) },
                            onCreateQuickDoc = { name, body -> viewModel.createQuickDocument(name, body) }
                        )
                    }

                    composable(
                        route = ROUTE_BROWSER,
                        arguments = listOf(navArgument("scopeKey") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val key = backStackEntry.arguments?.getString("scopeKey") ?: "RECENT"
                        val browserScope = when (key) {
                            "RECENT" -> BrowserScope.RecentAll
                            "STARRED" -> BrowserScope.Starred
                            "INTERNAL" -> BrowserScope.InternalStorage
                            else -> runCatching { BrowserScope.Category(FileCategory.valueOf(key)) }
                                .getOrDefault(BrowserScope.RecentAll)
                        }
                        FileBrowserScreen(
                            scope = browserScope,
                            uiState = uiState,
                            listDirectories = viewModel::listInternalDirectories,
                            onBack = {
                                viewModel.clearSelection()
                                navController.popBackStack()
                            },
                            onSortChange = viewModel::setSortOption,
                            onToggleSelect = viewModel::toggleSelection,
                            onSelectAll = viewModel::selectAll,
                            onClearSelection = viewModel::clearSelection,
                            onManualRescan = { viewModel.performManualScan() },
                            onCreateFolder = viewModel::createSubfolder,
                            onPreviewFile = ::navigateToPreview,
                            onEditFile = { file -> navigateToEditor(file, null) },
                            onConvertFile = ::navigateToConverter,
                            onBatchImagesToPdf = { imgs ->
                                viewModel.selectBatchForConverter(imgs)
                                navController.navigate(ROUTE_CONVERTER)
                            },
                            onBatchZip = { items ->
                                viewModel.selectBatchForConverter(items)
                                navController.navigate(ROUTE_CONVERTER)
                            },
                            onToggleStar = viewModel::toggleStar,
                            onRenameFile = viewModel::renameFile,
                            onMoveSafe = viewModel::moveToSafeFolder,
                            onExportDownloads = viewModel::exportToDownloads,
                            onShareFile = ::shareFile,
                            onOpenExternal = ::openExternal,
                            onDeleteFiles = viewModel::deleteFiles
                        )
                    }

                    composable(ROUTE_SAFE) {
                        SafeFolderScreen(
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onSetupPin = viewModel::setupSafePin,
                            onUnlockWithPin = viewModel::unlockSafeFolder,
                            onLockNow = viewModel::lockSafeFolder,
                            onPreviewFile = ::navigateToPreview,
                            onEditFile = { file -> navigateToEditor(file, null) },
                            onConvertFile = ::navigateToConverter,
                            onToggleStar = viewModel::toggleStar,
                            onRenameFile = viewModel::renameFile,
                            onRestoreFromSafe = viewModel::removeFromSafeFolder,
                            onExportDownloads = viewModel::exportToDownloads,
                            onShareFile = ::shareFile,
                            onOpenExternal = ::openExternal,
                            onDeleteFile = { viewModel.deleteFiles(listOf(it)) }
                        )
                    }

                    composable(ROUTE_CONVERTER) {
                        ConverterHubScreen(
                            filesUiState = uiState,
                            conversionState = conversionState,
                            onBack = { navController.popBackStack() },
                            onSelectSource = viewModel::selectFileForConverter,
                            onSelectBatch = viewModel::selectBatchForConverter,
                            onRunConversion = viewModel::runSingleConversion,
                            onRunBatchImagesToPdf = viewModel::runBatchImagesToPdf,
                            onRunBatchZip = viewModel::runBatchZip,
                            onPreviewOutput = ::navigateToPreview,
                            onOpenExternal = ::openExternal,
                            onExportDownloads = viewModel::exportToDownloads,
                            onShareFile = ::shareFile
                        )
                    }

                    composable(ROUTE_DOC_VIEWER) {
                        DocumentViewerHubScreen(
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onOpenViewer = ::navigateToPreview,
                            onOpenEditor = { file -> navigateToEditor(file, null) },
                            onOpenNewEditor = { ext ->
                                val kind = when (ext.lowercase()) {
                                    "pdf" -> EditorKind.PDF
                                    "docx", "doc" -> EditorKind.WORD
                                    "xlsx", "csv", "tsv" -> EditorKind.EXCEL
                                    "pptx", "ppt" -> EditorKind.SLIDES
                                    else -> EditorKind.TEXT
                                }
                                navigateToEditor(null, kind)
                            }
                        )
                    }

                    composable(ROUTE_EDITOR) {
                        val target = editorTargetFileId?.let { id ->
                            (uiState.files + uiState.safeFiles + conversionState.latestOutputs)
                                .firstOrNull { it.id == id }
                        }
                        DocumentEditorScreen(
                            uiState = uiState,
                            initialFile = target,
                            initialNewKind = editorNewKind,
                            initialTemplateId = editorTemplateId,
                            fileRepository = viewModel.fileRepository,
                            onBack = { navController.popBackStack() },
                            onSelectFileToEdit = { file ->
                                editorTargetFileId = file.id
                                editorNewKind = null
                                editorTemplateId = null
                            },
                            onStartNewDocument = { kind, tplId ->
                                editorTargetFileId = null
                                editorNewKind = kind
                                editorTemplateId = tplId
                            },
                            onSwitchToHub = {
                                editorTargetFileId = null
                                editorNewKind = null
                                editorTemplateId = null
                            },
                            onSavedFile = { savedFile, message ->
                                viewModel.registerEditedFile(savedFile, message)
                                editorTargetFileId = savedFile.absolutePath
                                editorTemplateId = null
                            }
                        )
                    }

                    composable(ROUTE_PREVIEW) {
                        val allCombined = uiState.files + uiState.safeFiles + conversionState.latestOutputs
                        val target = allCombined.firstOrNull { it.id == previewTargetId }
                        if (target == null) {
                            LaunchedEffect(Unit) { navController.popBackStack() }
                        } else {
                            val playlist = remember(target.id, uiState.files) {
                                when {
                                    MediaFormats.isAudio(target) -> uiState.files.filter { MediaFormats.isAudio(it) }
                                    MediaFormats.isVideo(target) -> uiState.files.filter { MediaFormats.isVideo(it) }
                                    else -> emptyList()
                                }
                            }
                            FilePreviewScreen(
                                file = target,
                                fileRepository = viewModel.fileRepository,
                                siblingPlaylist = playlist,
                                onSelectSibling = { next -> previewTargetId = next.id },
                                onBack = { navController.popBackStack() },
                                onEdit = { f -> navigateToEditor(f, null) },
                                onConvert = ::navigateToConverter,
                                onToggleStar = viewModel::toggleStar,
                                onExportDownloads = viewModel::exportToDownloads,
                                onShare = ::shareFile,
                                onOpenExternal = ::openExternal,
                                onDeleteAndExit = { f ->
                                    viewModel.deleteFiles(listOf(f))
                                    navController.popBackStack()
                                }
                            )
                        }
                    }
                }
                if (false) Spacer(Modifier.height(outerPadding.calculateBottomPadding()))
            }
        }
    }
}
