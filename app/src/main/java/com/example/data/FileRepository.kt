package com.example.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import com.example.data.local.CachedFileDao
import com.example.data.local.CachedFileEntity
import com.example.data.local.ConversionHistoryDao
import com.example.data.local.ConversionRecordEntity
import com.example.data.local.UserPreferencesRepository
import com.example.model.FileCategory
import com.example.model.FileOrigin
import com.example.model.FolderItem
import com.example.model.ManagedFile
import com.example.model.StorageStats
import com.example.util.FileUtils
import com.example.util.StoragePermissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

class FileRepository(
    private val context: Context,
    private val cachedFileDao: CachedFileDao,
    private val conversionHistoryDao: ConversionHistoryDao,
    private val prefsRepository: UserPreferencesRepository
) {

    val vaultRoot: File by lazy {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        File(base, "VioletVault").apply {
            if (!exists()) mkdirs()
            listOf("Downloads", "Documents", "Converted", "Images", "Audio", "Videos", "Archives").forEach { sub ->
                File(this, sub).apply { if (!exists()) mkdirs() }
            }
        }
    }

    val safeVaultDir: File by lazy {
        File(context.filesDir, "safe_vault").apply { if (!exists()) mkdirs() }
    }

    fun getPrimaryStorageRoot(): File {
        return if (StoragePermissions.hasAllFilesAccess(context)) {
            Environment.getExternalStorageDirectory()
        } else {
            vaultRoot
        }
    }

    val convertedDir: File
        get() {
            return if (StoragePermissions.hasAllFilesAccess(context)) {
                File(Environment.getExternalStorageDirectory(), "NANTEZFILES/Converted").apply {
                    if (!exists()) mkdirs()
                }
            } else {
                File(vaultRoot, "Converted").apply { if (!exists()) mkdirs() }
            }
        }

    val allFilesFlow: Flow<List<ManagedFile>> = cachedFileDao.observeAllFiles().map { list ->
        list.map { it.toDomain() }
    }

    val recentConversionsFlow: Flow<List<ConversionRecordEntity>> = conversionHistoryDao.observeRecentConversions()

    fun getStorageStats(indexedBytes: Long): StorageStats {
        val root = getPrimaryStorageRoot()
        val statFs = StatFs(root.absolutePath)
        return StorageStats(
            totalBytes = statFs.totalBytes,
            freeBytes = statFs.availableBytes,
            indexedBytes = indexedBytes
        )
    }

    /**
     * Background automatic scan:
     * 1. Queries MediaStore API for Images, Videos, Audio.
     * 2. Uses direct java.io.File traversal for Documents, Downloads, ZIPs, and internal storage directories.
     * Only runs on startup / permission grant / explicit manual refresh — NEVER on file delete.
     */
    suspend fun performBackgroundScan(): Int = withContext(Dispatchers.IO) {
        val previousSnapshot = cachedFileDao.getAllSnapshot()
        val starredIds = HashSet<String>().apply {
            previousSnapshot.filter { it.isStarred }.forEach { entity ->
                add(entity.id)
                if (entity.mediaContentUri.isNotBlank()) add(entity.mediaContentUri)
                if (!entity.id.startsWith("content://")) {
                    runCatching { File(entity.id).canonicalPath }.getOrNull()?.let { add(it) }
                }
            }
        }

        val discoveredMap = LinkedHashMap<String, CachedFileEntity>()
        val seenCanonicalPaths = HashSet<String>()
        val seenMediaUris = HashSet<String>()

        // 1. MediaStore scan for Images, Videos, Audio, Downloads, and Files
        scanMediaStoreCollection(
            collectionUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            fixedCategory = FileCategory.IMAGES,
            starredIds = starredIds,
            seenCanonicalPaths = seenCanonicalPaths,
            seenMediaUris = seenMediaUris,
            out = discoveredMap
        )
        scanMediaStoreCollection(
            collectionUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            fixedCategory = FileCategory.VIDEOS,
            starredIds = starredIds,
            seenCanonicalPaths = seenCanonicalPaths,
            seenMediaUris = seenMediaUris,
            out = discoveredMap
        )
        scanMediaStoreCollection(
            collectionUri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            fixedCategory = FileCategory.AUDIO,
            starredIds = starredIds,
            seenCanonicalPaths = seenCanonicalPaths,
            seenMediaUris = seenMediaUris,
            out = discoveredMap
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            scanMediaStoreCollection(
                collectionUri = MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                fixedCategory = null,
                starredIds = starredIds,
                seenCanonicalPaths = seenCanonicalPaths,
                seenMediaUris = seenMediaUris,
                out = discoveredMap
            )
        }
        scanMediaStoreCollection(
            collectionUri = MediaStore.Files.getContentUri("external"),
            fixedCategory = null,
            starredIds = starredIds,
            seenCanonicalPaths = seenCanonicalPaths,
            seenMediaUris = seenMediaUris,
            out = discoveredMap
        )

        // 2. Direct File API traversal across primary external storage and any SD/external volumes
        if (StoragePermissions.hasAllFilesAccess(context)) {
            val storageRoots = getAllMountedStorageRoots()
            val visitedDirs = HashSet<String>()
            for (rootDir in storageRoots) {
                traverseExternalDirectory(
                    dir = rootDir,
                    root = rootDir,
                    starredIds = starredIds,
                    seenCanonicalPaths = seenCanonicalPaths,
                    visitedDirs = visitedDirs,
                    out = discoveredMap
                )
            }
        }

        // 3. Also scan app-private vaultRoot & Safe Folder
        val vaultVisitedDirs = HashSet<String>()
        traverseAppVaultDirectory(
            dir = vaultRoot,
            root = vaultRoot,
            origin = FileOrigin.APP_VAULT,
            isSafe = false,
            starredIds = starredIds,
            seenCanonicalPaths = seenCanonicalPaths,
            visitedDirs = vaultVisitedDirs,
            out = discoveredMap
        )
        traverseAppVaultDirectory(
            dir = safeVaultDir,
            root = safeVaultDir,
            origin = FileOrigin.SAFE_FOLDER,
            isSafe = true,
            starredIds = starredIds,
            seenCanonicalPaths = seenCanonicalPaths,
            visitedDirs = vaultVisitedDirs,
            out = discoveredMap
        )

        val entries = discoveredMap.values.toList()
        val nonSafeEntries = entries.filter { !it.isInSafeFolder }
        val safeEntries = entries.filter { it.isInSafeFolder }

        // Only clear and refresh the non-safe index when the scan discovered non-safe files
        if (nonSafeEntries.isNotEmpty()) {
            cachedFileDao.clearNonSafeFiles()
            // Upsert in chunks to stay well under SQLite bind limits
            nonSafeEntries.chunked(400).forEach { chunk ->
                cachedFileDao.upsertAll(chunk)
            }
        }
        if (safeEntries.isNotEmpty()) {
            safeEntries.chunked(400).forEach { chunk ->
                cachedFileDao.upsertAll(chunk)
            }
        }
        prefsRepository.markScanCompleted(System.currentTimeMillis())
        entries.size
    }

    private fun getAllMountedStorageRoots(): List<File> {
        val roots = linkedSetOf<File>()
        val seenRoots = HashSet<String>()
        fun addRootIfValid(dir: File?) {
            if (dir != null && dir.exists() && dir.isDirectory && dir.canRead()) {
                val canon = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
                if (seenRoots.add(canon)) {
                    roots.add(dir)
                }
            }
        }
        addRootIfValid(Environment.getExternalStorageDirectory())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val sm = context.getSystemService(Context.STORAGE_SERVICE) as? android.os.storage.StorageManager
                sm?.storageVolumes?.forEach { vol ->
                    addRootIfValid(vol.directory)
                }
            }
        }
        return roots.toList()
    }

    /**
     * Surgical delete: removes file(s) from disk / MediaStore and deletes ONLY their rows from Room.
     * ZERO full-storage rescan!
     */
    suspend fun deleteFilesWithoutRescan(files: List<ManagedFile>): Int = withContext(Dispatchers.IO) {
        if (files.isEmpty()) return@withContext 0
        val deletedIds = mutableListOf<String>()

        for (file in files) {
            val removed = deletePhysicalFile(file)
            if (removed) {
                deletedIds.add(file.id)
            }
        }

        if (deletedIds.isNotEmpty()) {
            cachedFileDao.deleteByIds(deletedIds)
        }
        deletedIds.size
    }

    private fun deletePhysicalFile(file: ManagedFile): Boolean {
        return try {
            var fileDeleted = true
            val diskPath = when {
                !file.id.startsWith("content://") -> file.id
                !file.uriString.startsWith("content://") -> file.uriString.removePrefix("file://")
                else -> null
            }

            if (diskPath != null) {
                val target = File(diskPath)
                if (target.exists()) {
                    fileDeleted = target.delete()
                }
            }

            // Also remove MediaStore row if backed by MediaStore
            if (file.mediaContentUri.startsWith("content://")) {
                runCatching {
                    context.contentResolver.delete(Uri.parse(file.mediaContentUri), null, null)
                }
            } else if (file.uriString.startsWith("content://")) {
                val count = runCatching {
                    context.contentResolver.delete(Uri.parse(file.uriString), null, null)
                }.getOrDefault(0)
                if (diskPath == null) fileDeleted = count > 0
            }

            fileDeleted
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Called by FileObserver on CREATE / CLOSE_WRITE / MOVED_TO for a single file.
     * Indexes ONLY that single item with zero full rescan.
     */
    suspend fun upsertSingleFileFromPath(file: File) = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.isFile || !file.canRead()) return@withContext
        if (isIgnoredSystemPath(file.absolutePath)) return@withContext

        val existing = cachedFileDao.getById(file.absolutePath)
        val root = getPrimaryStorageRoot()
        val entity = buildEntityFromFile(
            file = file,
            root = if (file.absolutePath.startsWith(root.absolutePath)) root else vaultRoot,
            origin = if (file.absolutePath.startsWith(vaultRoot.absolutePath)) FileOrigin.APP_VAULT else FileOrigin.EXTERNAL_STORAGE,
            isSafe = false,
            isStarred = existing?.isStarred ?: false,
            existingMediaUri = existing?.mediaContentUri ?: ""
        )
        cachedFileDao.upsert(entity)
    }

    /**
     * Called by FileObserver on DELETE / MOVED_FROM for a single file path.
     * Deletes ONLY that single item from Room with zero full rescan.
     */
    suspend fun deleteSingleFileByPath(path: String) = withContext(Dispatchers.IO) {
        cachedFileDao.deleteById(path)
    }

    /**
     * Called by ContentObserver on MediaStore change for a specific item URI.
     * Queries ONLY that URI and either upserts or deletes that single entry.
     */
    suspend fun syncSingleMediaUri(uri: Uri) = withContext(Dispatchers.IO) {
        val uriStr = uri.toString()
        val fixedCategory: FileCategory? = when {
            uriStr.contains("/images/") -> FileCategory.IMAGES
            uriStr.contains("/video/") -> FileCategory.VIDEOS
            uriStr.contains("/audio/") -> FileCategory.AUDIO
            uriStr.contains("/downloads/") || uriStr.contains("/file/") -> null
            else -> return@withContext
        }

        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED
        )

        var foundEntity: CachedFileEntity? = null
        runCatching {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)) ?: return@use
                    val dataIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                    val dataPath = if (dataIdx >= 0) cursor.getString(dataIdx) ?: "" else ""
                    val mime = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE))
                        ?: FileUtils.inferMimeType(name)
                    val size = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE))
                    val modSec = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED))

                    val realSize = when {
                        size > 0L -> size
                        dataPath.isNotBlank() -> File(dataPath).length().coerceAtLeast(0L)
                        else -> 0L
                    }
                    val diskFile = if (dataPath.isNotBlank()) File(dataPath) else null
                    val notDirectory = diskFile == null || !diskFile.isDirectory
                    if (realSize >= 0L && notDirectory && (dataPath.isBlank() || !isIgnoredSystemPath(dataPath))) {
                        val canonicalId = dataPath.ifBlank { uriStr }
                        val existing = cachedFileDao.getById(canonicalId)
                        val ext = FileUtils.getExtension(name)
                        val parentName = if (dataPath.isNotBlank()) File(dataPath).parentFile?.name ?: "" else ""
                        val resolvedCategory = fixedCategory ?: FileUtils.classifyCategory(ext, mime, parentName)
                        foundEntity = buildMediaStoreEntity(
                            id = canonicalId,
                            name = name,
                            dataPath = dataPath,
                            contentUriStr = uriStr,
                            mimeType = mime,
                            sizeBytes = realSize,
                            lastModified = if (modSec > 0L) modSec * 1000L else System.currentTimeMillis(),
                            category = resolvedCategory,
                            isStarred = existing?.isStarred ?: false
                        )
                    }
                }
            }
        }

        if (foundEntity != null) {
            cachedFileDao.upsert(foundEntity!!)
        } else {
            // Item no longer exists in MediaStore -> remove just this item!
            cachedFileDao.deleteByMediaUri(uriStr)
        }
    }

    suspend fun toggleStarred(file: ManagedFile) = withContext(Dispatchers.IO) {
        cachedFileDao.setStarred(file.id, !file.isStarred)
    }

    suspend fun moveToSafeFolder(file: ManagedFile): Result<ManagedFile> = withContext(Dispatchers.IO) {
        runCatching {
            val destFile = uniqueTargetFile(safeVaultDir, file.name)
            openInputStream(file)?.use { input ->
                destFile.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Cannot read source file")

            deletePhysicalFile(file)
            cachedFileDao.deleteById(file.id)

            val newEntity = CachedFileEntity(
                id = destFile.absolutePath,
                name = destFile.name,
                extension = FileUtils.getExtension(destFile.name),
                mimeType = file.mimeType,
                sizeBytes = destFile.length(),
                lastModified = destFile.lastModified(),
                uriString = Uri.fromFile(destFile).toString(),
                mediaContentUri = "",
                parentFolder = "Safe folder",
                relativePath = "Safe folder/${destFile.name}",
                categoryName = file.category.name,
                originName = FileOrigin.SAFE_FOLDER.name,
                isInDownloads = false,
                isStarred = file.isStarred,
                isInSafeFolder = true,
                sourceTag = "Safe Folder"
            )
            cachedFileDao.upsert(newEntity)
            newEntity.toDomain()
        }
    }

    suspend fun removeFromSafeFolder(file: ManagedFile): Result<ManagedFile> = withContext(Dispatchers.IO) {
        runCatching {
            val targetSubfolder = when (file.category) {
                FileCategory.IMAGES -> "Pictures"
                FileCategory.VIDEOS -> "Movies"
                FileCategory.AUDIO -> "Music"
                FileCategory.DOWNLOADS -> "Download"
                FileCategory.ARCHIVES -> "NANTEZFILES/Converted"
                FileCategory.DOCUMENTS -> "Documents"
            }
            val baseRoot = getPrimaryStorageRoot()
            val destDir = File(baseRoot, targetSubfolder).apply { mkdirs() }
            val destFile = uniqueTargetFile(destDir, file.name)

            openInputStream(file)?.use { input ->
                destFile.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Cannot read safe file")

            deletePhysicalFile(file)
            cachedFileDao.deleteById(file.id)

            val newEntity = buildEntityFromFile(
                file = destFile,
                root = baseRoot,
                origin = if (StoragePermissions.hasAllFilesAccess(context)) FileOrigin.EXTERNAL_STORAGE else FileOrigin.APP_VAULT,
                isSafe = false,
                isStarred = file.isStarred,
                existingMediaUri = ""
            )
            cachedFileDao.upsert(newEntity)
            newEntity.toDomain()
        }
    }

    suspend fun renameFile(file: ManagedFile, newNameRaw: String): Result<ManagedFile> = withContext(Dispatchers.IO) {
        runCatching {
            val sanitized = newNameRaw.trim().replace("/", "_")
            require(sanitized.isNotBlank()) { "Filename cannot be empty" }
            val finalName = if (FileUtils.getExtension(sanitized).isEmpty() && file.extension.isNotEmpty()) {
                "$sanitized.${file.extension}"
            } else {
                sanitized
            }

            val oldPath = if (!file.id.startsWith("content://")) file.id else file.uriString.removePrefix("file://")
            val oldFile = File(oldPath)
            require(oldFile.exists()) { "Source file no longer exists on disk" }
            val target = File(oldFile.parentFile, finalName)
            require(!target.exists()) { "A file named '$finalName' already exists" }
            require(oldFile.renameTo(target)) { "Failed to rename file" }

            cachedFileDao.deleteById(file.id)
            val updated = buildEntityFromFile(
                file = target,
                root = getPrimaryStorageRoot(),
                origin = file.origin,
                isSafe = file.isInSafeFolder,
                isStarred = file.isStarred,
                existingMediaUri = ""
            )
            cachedFileDao.upsert(updated)
            updated.toDomain()
        }
    }

    suspend fun createQuickTextDocument(
        fileName: String,
        content: String,
        folderName: String = "Documents"
    ): Result<ManagedFile> = withContext(Dispatchers.IO) {
        runCatching {
            val root = getPrimaryStorageRoot()
            val destDir = File(root, folderName).apply { mkdirs() }
            val destFile = uniqueTargetFile(destDir, fileName)
            destFile.writeText(content)
            val entity = buildEntityFromFile(
                file = destFile,
                root = root,
                origin = if (StoragePermissions.hasAllFilesAccess(context)) FileOrigin.EXTERNAL_STORAGE else FileOrigin.APP_VAULT,
                isSafe = false,
                isStarred = false,
                existingMediaUri = ""
            )
            cachedFileDao.upsert(entity)
            entity.toDomain()
        }
    }

    suspend fun createFolder(parentRelativePath: String, folderName: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = folderName.trim().replace("/", "_")
            require(cleanName.isNotBlank()) { "Folder name cannot be empty" }
            val root = getPrimaryStorageRoot()
            val base = if (parentRelativePath.isBlank()) root else File(root, parentRelativePath)
            val newDir = File(base, cleanName)
            require(!newDir.exists()) { "Folder '$cleanName' already exists" }
            require(newDir.mkdirs()) { "Unable to create folder" }
            newDir
        }
    }

    fun listInternalDirectories(relativePath: String): List<FolderItem> {
        val root = getPrimaryStorageRoot()
        val dir = if (relativePath.isBlank()) root else File(root, relativePath)
        if (!dir.exists() || !dir.isDirectory || !dir.canRead()) return emptyList()
        return runCatching { dir.listFiles() }.getOrNull()
            ?.filter { it.isDirectory && it.canRead() && !isIgnoredSystemPath(it.absolutePath) }
            ?.map { sub ->
                val rel = runCatching { sub.relativeTo(root).path }.getOrDefault(sub.name)
                val count = runCatching {
                    sub.listFiles()?.count { child -> !isIgnoredSystemPath(child.absolutePath) } ?: 0
                }.getOrDefault(0)
                FolderItem(
                    name = sub.name,
                    relativePath = rel,
                    absolutePath = sub.absolutePath,
                    childCount = count
                )
            }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()
    }

    suspend fun registerConvertedFile(
        outputFile: File,
        sourceName: String,
        sourceExt: String,
        targetExt: String,
        notes: String
    ): ManagedFile = withContext(Dispatchers.IO) {
        val root = getPrimaryStorageRoot()
        val entity = buildEntityFromFile(
            file = outputFile,
            root = if (outputFile.absolutePath.startsWith(root.absolutePath)) root else vaultRoot,
            origin = if (StoragePermissions.hasAllFilesAccess(context)) FileOrigin.EXTERNAL_STORAGE else FileOrigin.APP_VAULT,
            isSafe = false,
            isStarred = false,
            existingMediaUri = "",
            overrideSourceTag = "Converted · ${sourceExt.uppercase()}→${targetExt.uppercase()}"
        )
        cachedFileDao.upsert(entity)
        conversionHistoryDao.insertRecord(
            ConversionRecordEntity(
                sourceName = sourceName,
                sourceFormat = sourceExt.uppercase(),
                targetFormat = targetExt.uppercase(),
                outputName = outputFile.name,
                outputUriString = entity.uriString,
                outputSizeBytes = outputFile.length(),
                timestamp = System.currentTimeMillis(),
                notes = notes
            )
        )
        entity.toDomain()
    }

    suspend fun exportToPublicDownloads(file: ManagedFile): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (StoragePermissions.hasAllFilesAccess(context)) {
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val targetDir = File(downloadsDir, "NANTEZFILES").apply { mkdirs() }
                val destFile = uniqueTargetFile(targetDir, file.name)
                openInputStream(file)?.use { input ->
                    destFile.outputStream().use { out -> input.copyTo(out) }
                } ?: error("Failed to read source file")
                upsertSingleFileFromPath(destFile)
                "Saved to Download/NANTEZFILES/${destFile.name}"
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                    put(MediaStore.Downloads.MIME_TYPE, file.mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/NANTEZFILES")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val destUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("Failed to create entry in Downloads")
                resolver.openOutputStream(destUri)?.use { out ->
                    openInputStream(file)?.use { input -> input.copyTo(out) }
                        ?: error("Failed to read source file")
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(destUri, values, null, null)
                "Saved to Downloads/NANTEZFILES/${file.name}"
            } else {
                val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val targetDir = File(downloads, "NANTEZFILES").apply { mkdirs() }
                val destFile = uniqueTargetFile(targetDir, file.name)
                openInputStream(file)?.use { input ->
                    destFile.outputStream().use { out -> input.copyTo(out) }
                } ?: error("Failed to read source file")
                "Saved to ${destFile.absolutePath}"
            }
        }
    }

    fun openInputStream(file: ManagedFile): InputStream? {
        return try {
            val diskPath = if (!file.id.startsWith("content://")) File(file.id) else null
            if (diskPath != null && diskPath.exists() && diskPath.canRead()) {
                diskPath.inputStream()
            } else if (file.uriString.startsWith("content://")) {
                context.contentResolver.openInputStream(Uri.parse(file.uriString))
            } else {
                File(file.uriString.removePrefix("file://")).inputStream()
            }
        } catch (_: Exception) {
            null
        }
    }

    fun resolveLocalTempCopy(file: ManagedFile): File {
        if (!file.id.startsWith("content://")) {
            val direct = File(file.id)
            if (direct.exists() && direct.canRead()) return direct
        }
        if (!file.uriString.startsWith("content://")) {
            val direct = File(file.uriString.removePrefix("file://"))
            if (direct.exists() && direct.canRead()) return direct
        }
        val cacheDir = File(context.cacheDir, "converter_tmp").apply { mkdirs() }
        val temp = File(cacheDir, file.name)
        openInputStream(file)?.use { input ->
            temp.outputStream().use { out -> input.copyTo(out) }
        } ?: error("Unable to open ${file.name}")
        return temp
    }

    fun uniqueTargetFile(directory: File, desiredName: String): File {
        val base = desiredName.substringBeforeLast('.', desiredName)
        val ext = FileUtils.getExtension(desiredName)
        var candidate = File(directory, desiredName)
        var counter = 1
        while (candidate.exists()) {
            val nextName = if (ext.isNotEmpty()) "${base}_($counter).$ext" else "${base}_($counter)"
            candidate = File(directory, nextName)
            counter++
        }
        return candidate
    }

    // --- MediaStore Scanner (Images, Videos, Audio, Downloads & Files) ---
    private fun scanMediaStoreCollection(
        collectionUri: Uri,
        fixedCategory: FileCategory?,
        starredIds: Set<String>,
        seenCanonicalPaths: MutableSet<String>,
        seenMediaUris: MutableSet<String>,
        out: MutableMap<String, CachedFileEntity>
    ) {
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.DATA)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.MediaColumns.IS_PENDING)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.MediaColumns.IS_TRASHED)
            }
        }.toTypedArray()

        val hasAllFiles = StoragePermissions.hasAllFilesAccess(context)

        try {
            context.contentResolver.query(
                collectionUri,
                projection,
                null,
                null,
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val modCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val pendingCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
                } else -1
                val trashedCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
                } else -1

                while (cursor.moveToNext()) {
                    if (idCol < 0 || nameCol < 0) continue
                    val rowId = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: continue
                    if (name.isBlank()) continue
                    if (pendingCol >= 0 && cursor.getInt(pendingCol) == 1) continue
                    if (trashedCol >= 0 && cursor.getInt(trashedCol) == 1) continue

                    val dataPath = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                    if (dataPath.isNotBlank() && isIgnoredSystemPath(dataPath)) continue

                    // Skip directory rows when querying MediaStore.Files
                    val fileOnDisk = if (dataPath.isNotBlank()) File(dataPath) else null
                    if (fileOnDisk != null && fileOnDisk.isDirectory) continue
                    if (fileOnDisk != null && hasAllFiles && !fileOnDisk.exists()) continue

                    val rawSize = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    val size = if (rawSize > 0L) rawSize else (fileOnDisk?.length() ?: 0L).coerceAtLeast(0L)
                    if (size < 0L) continue

                    val modSec = if (modCol >= 0) cursor.getLong(modCol) else 0L
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) ?: FileUtils.inferMimeType(name)
                    else FileUtils.inferMimeType(name)

                    val contentUriStr = ContentUris.withAppendedId(collectionUri, rowId).toString()
                    val canonPath = if (fileOnDisk != null) {
                        runCatching { fileOnDisk.canonicalPath }.getOrDefault(dataPath)
                    } else ""
                    val canonicalId = dataPath.ifBlank { contentUriStr }

                    // Avoid duplicate entries across MediaStore collections or symlink paths
                    if (!seenMediaUris.add(contentUriStr)) continue
                    if (canonPath.isNotBlank() && !seenCanonicalPaths.add(canonPath)) continue
                    if (out.containsKey(canonicalId)) continue

                    val ext = FileUtils.getExtension(name)
                    val parentName = fileOnDisk?.parentFile?.name ?: ""
                    val resolvedCategory = fixedCategory ?: FileUtils.classifyCategory(ext, mime, parentName)
                    val starred = starredIds.contains(canonicalId) ||
                        starredIds.contains(contentUriStr) ||
                        (canonPath.isNotBlank() && starredIds.contains(canonPath))

                    val entity = buildMediaStoreEntity(
                        id = canonicalId,
                        name = name,
                        dataPath = dataPath,
                        contentUriStr = contentUriStr,
                        mimeType = mime,
                        sizeBytes = size,
                        lastModified = if (modSec > 0L) modSec * 1000L else (fileOnDisk?.lastModified() ?: System.currentTimeMillis()),
                        category = resolvedCategory,
                        isStarred = starred
                    )
                    out[entity.id] = entity
                }
            }
        } catch (_: SecurityException) {
            // Respect scoped storage permissions; continue scanning other accessible collections
        }
    }

    private fun buildMediaStoreEntity(
        id: String,
        name: String,
        dataPath: String,
        contentUriStr: String,
        mimeType: String,
        sizeBytes: Long,
        lastModified: Long,
        category: FileCategory,
        isStarred: Boolean
    ): CachedFileEntity {
        val ext = FileUtils.getExtension(name)
        val root = Environment.getExternalStorageDirectory().absolutePath
        val fileObj = if (dataPath.isNotBlank()) File(dataPath) else null
        val parent = fileObj?.parentFile?.name ?: category.label
        val rel = if (dataPath.startsWith(root)) dataPath.removePrefix("$root/") else "$parent/$name"
        val inDownloads = dataPath.contains("/Download/", ignoreCase = true)
        val playableUri = if (fileObj != null && fileObj.exists() && fileObj.canRead()) {
            Uri.fromFile(fileObj).toString()
        } else {
            contentUriStr
        }

        return CachedFileEntity(
            id = id,
            name = name,
            extension = ext,
            mimeType = FileUtils.inferMimeType(name, mimeType),
            sizeBytes = sizeBytes,
            lastModified = lastModified,
            uriString = playableUri,
            mediaContentUri = contentUriStr,
            parentFolder = parent,
            relativePath = rel,
            categoryName = category.name,
            originName = FileOrigin.MEDIA_STORE.name,
            isInDownloads = inDownloads,
            isStarred = isStarred,
            isInSafeFolder = false,
            sourceTag = parent
        )
    }

    // --- Direct File API Traversal (All device folders, Documents, Downloads, Media & Archives) ---
    private fun traverseExternalDirectory(
        dir: File,
        root: File,
        starredIds: Set<String>,
        seenCanonicalPaths: MutableSet<String>,
        visitedDirs: MutableSet<String>,
        out: MutableMap<String, CachedFileEntity>,
        depth: Int = 0
    ) {
        if (depth > 32 || !dir.exists() || !dir.isDirectory || !dir.canRead()) return
        if (isIgnoredSystemPath(dir.absolutePath)) return

        val dirCanon = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
        if (!visitedDirs.add(dirCanon)) return

        val children = runCatching { dir.listFiles() }.getOrNull() ?: return
        for (child in children) {
            runCatching {
                if (child.isDirectory) {
                    traverseExternalDirectory(
                        dir = child,
                        root = root,
                        starredIds = starredIds,
                        seenCanonicalPaths = seenCanonicalPaths,
                        visitedDirs = visitedDirs,
                        out = out,
                        depth = depth + 1
                    )
                } else if (child.isFile && child.canRead() && !isIgnoredSystemPath(child.absolutePath)) {
                    val canon = runCatching { child.canonicalPath }.getOrDefault(child.absolutePath)
                    if (!seenCanonicalPaths.add(canon) || out.containsKey(child.absolutePath)) {
                        return@runCatching
                    }

                    val entity = buildEntityFromFile(
                        file = child,
                        root = root,
                        origin = FileOrigin.EXTERNAL_STORAGE,
                        isSafe = false,
                        isStarred = starredIds.contains(child.absolutePath) || starredIds.contains(canon),
                        existingMediaUri = ""
                    )
                    out[entity.id] = entity
                }
            }
        }
    }

    private fun traverseAppVaultDirectory(
        dir: File,
        root: File,
        origin: FileOrigin,
        isSafe: Boolean,
        starredIds: Set<String>,
        seenCanonicalPaths: MutableSet<String>,
        visitedDirs: MutableSet<String>,
        out: MutableMap<String, CachedFileEntity>,
        depth: Int = 0
    ) {
        if (depth > 32 || !dir.exists() || !dir.isDirectory || !dir.canRead()) return
        if (isIgnoredSystemPath(dir.absolutePath)) return

        val dirCanon = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
        if (!visitedDirs.add(dirCanon)) return

        val children = runCatching { dir.listFiles() }.getOrNull() ?: return
        for (child in children) {
            runCatching {
                if (child.isDirectory) {
                    traverseAppVaultDirectory(
                        dir = child,
                        root = root,
                        origin = origin,
                        isSafe = isSafe,
                        starredIds = starredIds,
                        seenCanonicalPaths = seenCanonicalPaths,
                        visitedDirs = visitedDirs,
                        out = out,
                        depth = depth + 1
                    )
                } else if (child.isFile && child.canRead() && !isIgnoredSystemPath(child.absolutePath)) {
                    val canon = runCatching { child.canonicalPath }.getOrDefault(child.absolutePath)
                    if (!seenCanonicalPaths.add(canon) || out.containsKey(child.absolutePath)) {
                        return@runCatching
                    }

                    val entity = buildEntityFromFile(
                        file = child,
                        root = root,
                        origin = origin,
                        isSafe = isSafe,
                        isStarred = starredIds.contains(child.absolutePath) || starredIds.contains(canon),
                        existingMediaUri = ""
                    )
                    out[entity.id] = entity
                }
            }
        }
    }

    private fun buildEntityFromFile(
        file: File,
        root: File,
        origin: FileOrigin,
        isSafe: Boolean,
        isStarred: Boolean,
        existingMediaUri: String,
        overrideSourceTag: String? = null
    ): CachedFileEntity {
        val ext = FileUtils.getExtension(file.name)
        val mime = FileUtils.inferMimeType(file.name)
        val parentName = if (isSafe) "Safe folder" else (file.parentFile?.name ?: "Internal")
        val rel = if (isSafe) {
            "Safe folder/${file.name}"
        } else {
            runCatching { file.relativeTo(root).path }.getOrDefault(file.name)
        }
        val inDownloads = !isSafe && (
            file.absolutePath.contains("/Download/", ignoreCase = true) ||
                parentName.equals("Download", ignoreCase = true) ||
                parentName.equals("Downloads", ignoreCase = true)
            )
        val category = FileUtils.classifyCategory(ext, mime, parentName)

        return CachedFileEntity(
            id = file.absolutePath,
            name = file.name,
            extension = ext,
            mimeType = mime,
            sizeBytes = file.length(),
            lastModified = file.lastModified(),
            uriString = Uri.fromFile(file).toString(),
            mediaContentUri = existingMediaUri,
            parentFolder = parentName,
            relativePath = rel,
            categoryName = category.name,
            originName = origin.name,
            isInDownloads = inDownloads,
            isStarred = isStarred,
            isInSafeFolder = isSafe,
            sourceTag = overrideSourceTag ?: parentName
        )
    }

    private fun isIgnoredSystemPath(path: String): Boolean {
        val lower = path.replace('\\', '/').lowercase()
        return lower.contains("/android/data") ||
            lower.contains("/android/obb") ||
            lower.contains("/.thumbnails") ||
            lower.contains("/.trash") ||
            lower.contains("/.android_secure") ||
            lower.contains("/lost+found")
    }

    private fun CachedFileEntity.toDomain(): ManagedFile = ManagedFile(
        id = id,
        name = name,
        extension = extension,
        mimeType = mimeType,
        sizeBytes = sizeBytes,
        lastModified = lastModified,
        uriString = uriString,
        mediaContentUri = mediaContentUri,
        parentFolder = parentFolder,
        relativePath = relativePath,
        category = runCatching { FileCategory.valueOf(categoryName) }.getOrDefault(FileCategory.DOCUMENTS),
        origin = runCatching { FileOrigin.valueOf(originName) }.getOrDefault(FileOrigin.EXTERNAL_STORAGE),
        isInDownloads = isInDownloads,
        isStarred = isStarred,
        isInSafeFolder = isInSafeFolder,
        sourceTag = sourceTag
    )

    companion object {
        private val DOC_AND_ARCHIVE_EXTS = setOf(
            "pdf", "doc", "docx", "txt", "md", "markdown", "html", "htm",
            "csv", "tsv", "json", "xml", "rtf", "xlsx", "xls", "pptx", "ppt", "log",
            "zip", "rar", "7z", "tar", "gz", "apk"
        )
    }
}
