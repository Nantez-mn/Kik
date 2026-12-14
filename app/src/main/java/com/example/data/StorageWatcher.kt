package com.example.data

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.FileObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.example.util.StoragePermissions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

/**
 * Watches storage for single-file additions and deletions using BOTH:
 * 1. ContentObserver on MediaStore (Images, Videos, Audio)
 * 2. FileObserver on Downloads, Documents, Converted, and root storage directories
 *
 * Every change updates ONLY the affected item in Room — zero full rescans.
 */
class StorageWatcher(
    private val context: Context,
    private val fileRepository: FileRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val fileObservers = mutableListOf<FileObserver>()
    private var mediaObserver: ContentObserver? = null
    private var isStarted = false

    fun start() {
        if (isStarted) return
        isStarted = true
        registerMediaContentObserver()
        registerFileObservers()
    }

    fun restartFileObservers() {
        stopFileObservers()
        registerFileObservers()
    }

    fun stop() {
        isStarted = false
        mediaObserver?.let {
            runCatching { context.contentResolver.unregisterContentObserver(it) }
        }
        mediaObserver = null
        stopFileObservers()
        scope.cancel()
    }

    private fun registerMediaContentObserver() {
        val observer = object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                if (uri == null) return
                // Only perform single-item sync when URI identifies a specific media row (ends with numeric ID)
                val lastSegment = uri.lastPathSegment
                if (lastSegment != null && lastSegment.all { it.isDigit() }) {
                    scope.launch {
                        fileRepository.syncSingleMediaUri(uri)
                    }
                }
            }
        }
        mediaObserver = observer

        val uris = buildList {
            add(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            add(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            add(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
            add(MediaStore.Files.getContentUri("external"))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Downloads.EXTERNAL_CONTENT_URI)
            }
        }
        uris.forEach { uri ->
            runCatching {
                context.contentResolver.registerContentObserver(uri, true, observer)
            }
        }
    }

    private fun registerFileObservers() {
        val dirsToWatch = linkedSetOf<File>()
        dirsToWatch.add(fileRepository.vaultRoot)
        fileRepository.vaultRoot.listFiles()?.filter { it.isDirectory }?.forEach { dirsToWatch.add(it) }

        if (StoragePermissions.hasAllFilesAccess(context)) {
            val extRoot = Environment.getExternalStorageDirectory()
            dirsToWatch.add(extRoot)
            listOf(
                Environment.DIRECTORY_DOWNLOADS,
                Environment.DIRECTORY_DOCUMENTS,
                Environment.DIRECTORY_PICTURES,
                Environment.DIRECTORY_DCIM,
                Environment.DIRECTORY_MOVIES,
                Environment.DIRECTORY_MUSIC,
                "Recordings",
                "NANTEZFILES",
                "NANTEZFILES/Converted",
                "Download/NANTEZFILES"
            ).forEach { rel ->
                val f = File(extRoot, rel)
                if (f.exists() && f.isDirectory) dirsToWatch.add(f)
            }
            // Watch top-level user directories inside Download & Documents too
            File(extRoot, Environment.DIRECTORY_DOWNLOADS).listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith(".") }
                ?.take(25)
                ?.forEach { dirsToWatch.add(it) }
            File(extRoot, Environment.DIRECTORY_DOCUMENTS).listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith(".") }
                ?.take(25)
                ?.forEach { dirsToWatch.add(it) }
        }

        val eventMask = FileObserver.CREATE or
            FileObserver.CLOSE_WRITE or
            FileObserver.DELETE or
            FileObserver.MOVED_FROM or
            FileObserver.MOVED_TO

        dirsToWatch.forEach { dir ->
            if (!dir.exists() || !dir.isDirectory) return@forEach
            val obs = createDirectoryObserver(dir, eventMask)
            runCatching {
                obs.startWatching()
                fileObservers.add(obs)
            }
        }
    }

    private fun createDirectoryObserver(dir: File, mask: Int): FileObserver {
        val handler: (Int, String?) -> Unit = { event, path ->
            if (!path.isNullOrBlank()) {
                val cleanEvent = event and FileObserver.ALL_EVENTS
                val targetFile = File(dir, path)
                scope.launch {
                    when {
                        (cleanEvent and (FileObserver.DELETE or FileObserver.MOVED_FROM)) != 0 || !targetFile.exists() -> {
                            fileRepository.deleteSingleFileByPath(targetFile.absolutePath)
                        }
                        (cleanEvent and (FileObserver.CREATE or FileObserver.CLOSE_WRITE or FileObserver.MOVED_TO)) != 0 -> {
                            if (targetFile.isFile) {
                                fileRepository.upsertSingleFileFromPath(targetFile)
                            }
                        }
                    }
                }
            }
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            object : FileObserver(dir, mask) {
                override fun onEvent(event: Int, path: String?) = handler(event, path)
            }
        } else {
            @Suppress("DEPRECATION")
            object : FileObserver(dir.absolutePath, mask) {
                override fun onEvent(event: Int, path: String?) = handler(event, path)
            }
        }
    }

    private fun stopFileObservers() {
        fileObservers.forEach { obs -> runCatching { obs.stopWatching() } }
        fileObservers.clear()
    }
}
