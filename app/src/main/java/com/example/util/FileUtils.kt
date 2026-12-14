package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.model.FileCategory
import com.example.model.ManagedFile
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

object FileUtils {

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val digitGroups = (log10(bytes.toDouble()) / log10(1024.0)).toInt().coerceIn(0, units.lastIndex)
        val value = bytes / 1024.0.pow(digitGroups.toDouble())
        return if (digitGroups == 0) {
            "$bytes B"
        } else {
            String.format(Locale.US, "%.1f %s", value, units[digitGroups])
        }
    }

    fun formatCompactStorage(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
        return if (gb >= 1.0) {
            String.format(Locale.US, "%.1f GB", gb)
        } else {
            val mb = bytes / (1024.0 * 1024.0)
            if (mb >= 1.0) {
                String.format(Locale.US, "%.0f MB", mb)
            } else {
                formatFileSize(bytes)
            }
        }
    }

    fun formatDate(timestamp: Long): String {
        if (timestamp <= 0L) return "Unknown"
        val sdf = SimpleDateFormat("MMM dd, yyyy · HH:mm", Locale.getDefault())
        return sdf.format(Date(timestamp))
    }

    fun getExtension(fileName: String): String {
        val dotIndex = fileName.lastIndexOf('.')
        return if (dotIndex > 0 && dotIndex < fileName.length - 1) {
            fileName.substring(dotIndex + 1).lowercase(Locale.ROOT)
        } else ""
    }

    fun inferMimeType(fileName: String, fallback: String? = null): String {
        val ext = getExtension(fileName)
        return when (ext) {
            "pdf" -> "application/pdf"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "doc" -> "application/msword"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "xls" -> "application/vnd.ms-excel"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "ppt" -> "application/vnd.ms-powerpoint"
            "txt" -> "text/plain"
            "md", "markdown" -> "text/markdown"
            "html", "htm" -> "text/html"
            "csv" -> "text/csv"
            "tsv" -> "text/tab-separated-values"
            "json" -> "application/json"
            "xml" -> "application/xml"
            "rtf" -> "application/rtf"
            "svg" -> "image/svg+xml"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "bmp" -> "image/bmp"
            "heic", "heif" -> "image/heic"
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "3gp" -> "video/3gpp"
            "mov" -> "video/quicktime"
            "avi" -> "video/x-msvideo"
            "ts" -> "video/mp2t"
            "flv" -> "video/x-flv"
            "mp3" -> "audio/mpeg"
            "m4a", "aac", "3ga" -> "audio/mp4"
            "wav" -> "audio/wav"
            "ogg" -> "audio/ogg"
            "opus" -> "audio/opus"
            "flac" -> "audio/flac"
            "amr" -> "audio/amr"
            "wma" -> "audio/x-ms-wma"
            "mid", "midi" -> "audio/midi"
            "zip" -> "application/zip"
            "gz", "gzip" -> "application/gzip"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: fallback
                ?: "application/octet-stream"
        }
    }

    fun classifyCategory(extension: String, mimeType: String, parentFolder: String): FileCategory {
        val ext = extension.lowercase(Locale.ROOT)
        val folderLower = parentFolder.lowercase(Locale.ROOT)
        return when {
            ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "svg") ||
                mimeType.startsWith("image/") -> FileCategory.IMAGES
            ext in setOf("mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v", "ts", "flv") ||
                mimeType.startsWith("video/") -> FileCategory.VIDEOS
            ext in setOf("mp3", "m4a", "aac", "wav", "ogg", "flac", "opus", "amr", "wma", "mid", "midi", "3ga") ||
                mimeType.startsWith("audio/") -> FileCategory.AUDIO
            ext in setOf("zip", "gz", "tar", "7z", "rar") ||
                folderLower.contains("converted") -> FileCategory.ARCHIVES
            ext in setOf("pdf", "doc", "docx", "txt", "md", "markdown", "html", "htm", "csv", "tsv", "json", "xml", "rtf", "xlsx", "xls", "pptx", "ppt", "log") ->
                FileCategory.DOCUMENTS
            folderLower.contains("download") -> FileCategory.DOWNLOADS
            else -> FileCategory.DOCUMENTS
        }
    }

    fun resolveSharableUri(context: Context, file: ManagedFile): Uri {
        return if (file.uriString.startsWith("content://")) {
            Uri.parse(file.uriString)
        } else {
            val rawPath = file.uriString.removePrefix("file://")
            val javaFile = File(rawPath)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", javaFile)
        }
    }

    fun openExternally(context: Context, file: ManagedFile): Result<Unit> = runCatching {
        val uri = resolveSharableUri(context, file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, file.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Open ${file.name}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    fun shareFile(context: Context, file: ManagedFile): Result<Unit> = runCatching {
        val uri = resolveSharableUri(context, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = file.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share ${file.name}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}
