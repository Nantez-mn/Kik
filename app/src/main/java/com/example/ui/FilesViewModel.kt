package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.example.converter.ConversionCatalog
import com.example.converter.ConversionFormat
import com.example.converter.ConversionOption
import com.example.converter.PdfToDocxMode
import com.example.converter.UniversalConverterEngine
import com.example.data.FileRepository
import com.example.data.StorageWatcher
import com.example.data.local.ConversionRecordEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.VioletFilesDatabase
import com.example.model.CategorySummary
import com.example.model.FileCategory
import com.example.model.FolderItem
import com.example.model.ManagedFile
import com.example.model.SortOption
import com.example.model.StorageStats
import com.example.ui.theme.AppThemeMode
import com.example.util.StoragePermissions
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class ConversionUiState(
    val isConverting: Boolean = false,
    val progress: Float = 0f,
    val statusMessage: String = "",
    val selectedSourceFile: ManagedFile? = null,
    val selectedBatchFiles: List<ManagedFile> = emptyList(),
    val latestOutputs: List<ManagedFile> = emptyList(),
    val lastSummary: String? = null,
    val errorMessage: String? = null
)

data class FilesUiState(
    val files: List<ManagedFile> = emptyList(),
    val recentFiles: List<ManagedFile> = emptyList(),
    val starredFiles: List<ManagedFile> = emptyList(),
    val safeFiles: List<ManagedFile> = emptyList(),
    val categorySummaries: Map<FileCategory, CategorySummary> = emptyMap(),
    val storageStats: StorageStats = StorageStats(),
    val conversionHistory: List<ConversionRecordEntity> = emptyList(),
    val searchQuery: String = "",
    val sortOption: SortOption = SortOption.DATE_DESC,
    val selectedIds: Set<String> = emptySet(),
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val hasSafePin: Boolean = false,
    val isSafeUnlocked: Boolean = false,
    val isScanning: Boolean = false,
    val hasAllFilesAccess: Boolean = false,
    val lastScanTime: Long = 0L
)

class FilesViewModel(application: Application) : AndroidViewModel(application) {

    private val db = Room.databaseBuilder(
        application,
        VioletFilesDatabase::class.java,
        "violet_files_db"
    ).fallbackToDestructiveMigration().build()

    private val prefsRepo = UserPreferencesRepository(application)
    val fileRepository = FileRepository(
        context = application,
        cachedFileDao = db.cachedFileDao(),
        conversionHistoryDao = db.conversionHistoryDao(),
        prefsRepository = prefsRepo
    )
    private val converterEngine = UniversalConverterEngine(fileRepository)
    private val storageWatcher = StorageWatcher(application, fileRepository)

    private val _searchQuery = MutableStateFlow("")
    private val _sortOption = MutableStateFlow(SortOption.DATE_DESC)
    private val _selectedIds = MutableStateFlow<Set<String>>(emptySet())
    private val _isSafeUnlocked = MutableStateFlow(false)
    private val _isScanning = MutableStateFlow(false)
    private val _hasAllFilesAccess = MutableStateFlow(StoragePermissions.hasAllFilesAccess(application))
    private var lastMediaAccess = StoragePermissions.hasMediaAccess(application)

    private val _conversionState = MutableStateFlow(ConversionUiState())
    val conversionState: StateFlow<ConversionUiState> = _conversionState.asStateFlow()

    private val _events = MutableSharedFlow<String>()
    val events = _events.asSharedFlow()

    val uiState: StateFlow<FilesUiState> = combine(
        fileRepository.allFilesFlow,
        fileRepository.recentConversionsFlow,
        prefsRepo.themeMode,
        prefsRepo.safePinHash,
        prefsRepo.lastScanTime,
        _searchQuery,
        _sortOption,
        _selectedIds,
        _isSafeUnlocked,
        _isScanning,
        _hasAllFilesAccess
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val all = values[0] as List<ManagedFile>
        @Suppress("UNCHECKED_CAST")
        val history = values[1] as List<ConversionRecordEntity>
        val theme = values[2] as AppThemeMode
        val pinHash = values[3] as String?
        val lastScan = values[4] as Long
        val query = values[5] as String
        val sort = values[6] as SortOption
        @Suppress("UNCHECKED_CAST")
        val selected = values[7] as Set<String>
        val safeUnlocked = values[8] as Boolean
        val scanning = values[9] as Boolean
        val allAccess = values[10] as Boolean

        val regular = all.filter { !it.isInSafeFolder }
        val safe = all.filter { it.isInSafeFolder }
        val starred = regular.filter { it.isStarred }

        val summaries = FileCategory.entries.associateWith { cat ->
            val matching = if (cat == FileCategory.DOWNLOADS) {
                regular.filter { it.isInDownloads || it.category == FileCategory.DOWNLOADS }
            } else {
                regular.filter { it.category == cat }
            }
            CategorySummary(cat, matching.size, matching.sumOf { it.sizeBytes })
        }

        val sorted = applySort(regular, sort)
        val filtered = if (query.isBlank()) sorted else {
            val q = query.trim().lowercase()
            sorted.filter {
                it.name.lowercase().contains(q) ||
                    it.extension.lowercase().contains(q) ||
                    it.parentFolder.lowercase().contains(q)
            }
        }

        val totalIndexed = regular.sumOf { it.sizeBytes }
        FilesUiState(
            files = filtered,
            recentFiles = regular.sortedByDescending { it.lastModified }.take(12),
            starredFiles = applySort(starred, sort),
            safeFiles = applySort(safe, sort),
            categorySummaries = summaries,
            storageStats = fileRepository.getStorageStats(totalIndexed),
            conversionHistory = history,
            searchQuery = query,
            sortOption = sort,
            selectedIds = selected,
            themeMode = theme,
            hasSafePin = !pinHash.isNullOrEmpty(),
            isSafeUnlocked = safeUnlocked,
            isScanning = scanning,
            hasAllFilesAccess = allAccess,
            lastScanTime = lastScan
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = FilesUiState(hasAllFilesAccess = StoragePermissions.hasAllFilesAccess(application))
    )

    init {
        storageWatcher.start()
        viewModelScope.launch {
            performManualScan(silent = true)
        }
    }

    override fun onCleared() {
        super.onCleared()
        storageWatcher.stop()
    }

    private var pendingRescanAfterActive = false
    private var pendingRescanSilent = true

    fun onResumeCheckPermission() {
        val prevAll = _hasAllFilesAccess.value
        val nowAll = StoragePermissions.hasAllFilesAccess(getApplication())
        val prevMedia = lastMediaAccess
        val nowMedia = StoragePermissions.hasMediaAccess(getApplication())
        _hasAllFilesAccess.value = nowAll
        lastMediaAccess = nowMedia

        val newlyGranted = (!prevAll && nowAll) || (!prevMedia && nowMedia)
        if (newlyGranted || ((nowAll || nowMedia) && uiState.value.files.isEmpty())) {
            storageWatcher.restartFileObservers()
            performManualScan(silent = !newlyGranted, force = newlyGranted)
        }
    }

    fun performManualScan(silent: Boolean = false, force: Boolean = false) {
        if (_isScanning.value) {
            if (force) {
                pendingRescanAfterActive = true
                pendingRescanSilent = pendingRescanSilent && silent
            }
            return
        }
        viewModelScope.launch {
            _isScanning.value = true
            try {
                val count = fileRepository.performBackgroundScan()
                if (!silent) {
                    _events.emit("Indexed $count file(s) · Live watchers active")
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                val reason = t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName
                _events.emit("Storage scan failed: $reason")
            } finally {
                runCatching { storageWatcher.restartFileObservers() }
                _isScanning.value = false
                if (pendingRescanAfterActive) {
                    val nextSilent = pendingRescanSilent
                    pendingRescanAfterActive = false
                    pendingRescanSilent = true
                    performManualScan(silent = nextSilent)
                }
            }
        }
    }

    fun listInternalDirectories(relativePath: String): List<FolderItem> {
        return fileRepository.listInternalDirectories(relativePath)
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSortOption(option: SortOption) {
        _sortOption.value = option
    }

    fun toggleSelection(fileId: String) {
        val current = _selectedIds.value
        _selectedIds.value = if (current.contains(fileId)) current - fileId else current + fileId
    }

    fun clearSelection() {
        _selectedIds.value = emptySet()
    }

    fun selectAll(files: List<ManagedFile>) {
        _selectedIds.value = files.map { it.id }.toSet()
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun cycleThemeMode() {
        val next = when (uiState.value.themeMode) {
            AppThemeMode.DARK -> AppThemeMode.LIGHT
            AppThemeMode.LIGHT -> AppThemeMode.SYSTEM
            AppThemeMode.SYSTEM -> AppThemeMode.DARK
        }
        setThemeMode(next)
    }

    /**
     * Deletes one or more files directly from disk/MediaStore and removes ONLY their cached rows.
     * Guaranteed NO full-storage rescan.
     */
    fun deleteFiles(files: List<ManagedFile>) {
        viewModelScope.launch {
            val deleted = fileRepository.deleteFilesWithoutRescan(files)
            _selectedIds.value = _selectedIds.value - files.map { it.id }.toSet()
            if (deleted > 0) {
                _events.emit("Deleted $deleted file(s) · Instant update (no rescan)")
            } else {
                _events.emit("Could not delete selected file(s)")
            }
        }
    }

    fun toggleStar(file: ManagedFile) {
        viewModelScope.launch {
            fileRepository.toggleStarred(file)
            _events.emit(if (!file.isStarred) "Added to Starred" else "Removed from Starred")
        }
    }

    fun renameFile(file: ManagedFile, newName: String) {
        viewModelScope.launch {
            fileRepository.renameFile(file, newName)
                .onSuccess { _events.emit("Renamed to ${it.name}") }
                .onFailure { _events.emit(it.message ?: "Rename failed") }
        }
    }

    fun moveToSafeFolder(file: ManagedFile) {
        viewModelScope.launch {
            fileRepository.moveToSafeFolder(file)
                .onSuccess { _events.emit("Moved ${it.name} to Safe folder") }
                .onFailure { _events.emit(it.message ?: "Failed to move to Safe folder") }
        }
    }

    fun removeFromSafeFolder(file: ManagedFile) {
        viewModelScope.launch {
            fileRepository.removeFromSafeFolder(file)
                .onSuccess { _events.emit("Restored ${it.name} out of Safe folder") }
                .onFailure { _events.emit(it.message ?: "Failed to restore file") }
        }
    }

    fun setupSafePin(pin: String) {
        viewModelScope.launch {
            prefsRepo.setSafePin(pin)
            _isSafeUnlocked.value = true
            _events.emit("Safe folder PIN created")
        }
    }

    suspend fun unlockSafeFolder(pin: String): Boolean {
        val hash = prefsRepo.safePinHash.first()
        val ok = prefsRepo.verifyPin(pin, hash)
        if (ok) _isSafeUnlocked.value = true
        return ok
    }

    fun lockSafeFolder() {
        _isSafeUnlocked.value = false
    }

    fun createQuickDocument(fileName: String, content: String, folderName: String = "Documents") {
        viewModelScope.launch {
            fileRepository.createQuickTextDocument(fileName, content, folderName)
                .onSuccess { _events.emit("Created ${it.name}") }
                .onFailure { _events.emit(it.message ?: "Failed to create file") }
        }
    }

    fun registerEditedFile(file: File, message: String) {
        viewModelScope.launch {
            fileRepository.upsertSingleFileFromPath(file)
            _events.emit(message)
        }
    }

    fun createSubfolder(parentRelativePath: String, name: String, onCreated: () -> Unit = {}) {
        viewModelScope.launch {
            fileRepository.createFolder(parentRelativePath, name)
                .onSuccess {
                    storageWatcher.restartFileObservers()
                    onCreated()
                    _events.emit("Folder '${it.name}' created")
                }
                .onFailure { _events.emit(it.message ?: "Failed to create folder") }
        }
    }

    fun exportToDownloads(file: ManagedFile) {
        viewModelScope.launch {
            fileRepository.exportToPublicDownloads(file)
                .onSuccess { _events.emit(it) }
                .onFailure { _events.emit(it.message ?: "Export failed") }
        }
    }

    // --- Converter Actions ---
    fun selectFileForConverter(file: ManagedFile?) {
        _conversionState.value = _conversionState.value.copy(
            selectedSourceFile = file,
            selectedBatchFiles = emptyList(),
            latestOutputs = emptyList(),
            lastSummary = null,
            errorMessage = null
        )
    }

    fun selectBatchForConverter(files: List<ManagedFile>) {
        _conversionState.value = _conversionState.value.copy(
            selectedSourceFile = null,
            selectedBatchFiles = files,
            latestOutputs = emptyList(),
            lastSummary = null,
            errorMessage = null
        )
    }

    fun availableOptionsFor(file: ManagedFile): List<ConversionOption> {
        return ConversionCatalog.availableTargetsFor(file.extension)
    }

    fun runSingleConversion(
        source: ManagedFile,
        target: ConversionFormat,
        pdfToDocxMode: PdfToDocxMode = PdfToDocxMode.SMART_HYBRID,
        imageQuality: Int = 90
    ) {
        viewModelScope.launch {
            _conversionState.value = _conversionState.value.copy(
                isConverting = true,
                progress = 0.05f,
                statusMessage = "Starting conversion…",
                latestOutputs = emptyList(),
                lastSummary = null,
                errorMessage = null
            )

            val result = converterEngine.convertSingleFile(
                source = source,
                targetFormat = target,
                pdfToDocxMode = pdfToDocxMode,
                imageQuality = imageQuality
            ) { progress, msg ->
                _conversionState.value = _conversionState.value.copy(
                    progress = progress,
                    statusMessage = msg
                )
            }

            result.onSuccess { conv ->
                val registered = registerAllOutputs(conv.outputFiles, source.name, source.extension, target.ext, conv.summary)
                _conversionState.value = _conversionState.value.copy(
                    isConverting = false,
                    progress = 1f,
                    statusMessage = "Completed",
                    latestOutputs = registered,
                    lastSummary = conv.summary
                )
                _events.emit(conv.summary)
            }.onFailure { err ->
                _conversionState.value = _conversionState.value.copy(
                    isConverting = false,
                    progress = 0f,
                    statusMessage = "",
                    errorMessage = err.message ?: "Conversion failed"
                )
                _events.emit(err.message ?: "Conversion failed")
            }
        }
    }

    fun runBatchImagesToPdf(sources: List<ManagedFile>, outputName: String) {
        if (sources.isEmpty()) return
        viewModelScope.launch {
            _conversionState.value = _conversionState.value.copy(
                isConverting = true,
                progress = 0.1f,
                statusMessage = "Combining ${sources.size} images…",
                latestOutputs = emptyList(),
                lastSummary = null,
                errorMessage = null
            )
            converterEngine.convertBatchImagesToPdf(sources, outputName) { p, m ->
                _conversionState.value = _conversionState.value.copy(progress = p, statusMessage = m)
            }.onSuccess { conv ->
                val registered = registerAllOutputs(conv.outputFiles, "${sources.size} images", "IMG", "PDF", conv.summary)
                _conversionState.value = _conversionState.value.copy(
                    isConverting = false,
                    progress = 1f,
                    latestOutputs = registered,
                    lastSummary = conv.summary
                )
                _events.emit(conv.summary)
            }.onFailure { err ->
                _conversionState.value = _conversionState.value.copy(
                    isConverting = false,
                    errorMessage = err.message ?: "Batch PDF creation failed"
                )
            }
        }
    }

    fun runBatchZip(sources: List<ManagedFile>, outputName: String) {
        if (sources.isEmpty()) return
        viewModelScope.launch {
            _conversionState.value = _conversionState.value.copy(
                isConverting = true,
                progress = 0.1f,
                statusMessage = "Archiving ${sources.size} files…",
                latestOutputs = emptyList(),
                lastSummary = null,
                errorMessage = null
            )
            converterEngine.compressBatchToZip(sources, outputName) { p, m ->
                _conversionState.value = _conversionState.value.copy(progress = p, statusMessage = m)
            }.onSuccess { conv ->
                val registered = registerAllOutputs(conv.outputFiles, "${sources.size} files", "MULTI", "ZIP", conv.summary)
                _conversionState.value = _conversionState.value.copy(
                    isConverting = false,
                    progress = 1f,
                    latestOutputs = registered,
                    lastSummary = conv.summary
                )
                _events.emit(conv.summary)
            }.onFailure { err ->
                _conversionState.value = _conversionState.value.copy(
                    isConverting = false,
                    errorMessage = err.message ?: "ZIP creation failed"
                )
            }
        }
    }

    private suspend fun registerAllOutputs(
        files: List<File>,
        sourceName: String,
        sourceExt: String,
        targetExt: String,
        summary: String
    ): List<ManagedFile> {
        val list = mutableListOf<ManagedFile>()
        for (f in files) {
            if (f.isFile) {
                list.add(fileRepository.registerConvertedFile(f, sourceName, sourceExt, targetExt, summary))
            }
        }
        return list
    }

    private fun applySort(list: List<ManagedFile>, option: SortOption): List<ManagedFile> {
        return when (option) {
            SortOption.DATE_DESC -> list.sortedByDescending { it.lastModified }
            SortOption.NAME_ASC -> list.sortedBy { it.name.lowercase() }
            SortOption.SIZE_DESC -> list.sortedByDescending { it.sizeBytes }
            SortOption.TYPE_ASC -> list.sortedWith(compareBy({ it.extension.lowercase() }, { it.name.lowercase() }))
        }
    }
}
