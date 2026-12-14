package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayCircleFilled
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.FileCategory
import com.example.model.ManagedFile
import com.example.ui.theme.AccentArchive
import com.example.ui.theme.AccentAudio
import com.example.ui.theme.AccentCode
import com.example.ui.theme.AccentDocx
import com.example.ui.theme.AccentImage
import com.example.ui.theme.AccentPdf
import com.example.ui.theme.AccentSheet
import com.example.ui.theme.AccentVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

fun fileAccentColor(extension: String): Color {
    return when (extension.lowercase()) {
        "pdf" -> AccentPdf
        "docx", "doc", "rtf", "txt", "md" -> AccentDocx
        "xlsx", "csv", "tsv" -> AccentSheet
        "png", "jpg", "jpeg", "webp", "gif", "bmp", "svg" -> AccentImage
        "mp4", "mkv", "mov", "webm", "3gp" -> AccentVideo
        "mp3", "m4a", "aac", "wav", "ogg", "flac" -> AccentAudio
        "zip", "gz", "tar", "7z" -> AccentArchive
        "json", "xml", "html", "htm" -> AccentCode
        else -> Color(0xFF8B5CF6)
    }
}

fun fileTypeIcon(extension: String, category: FileCategory): ImageVector {
    return when (extension.lowercase()) {
        "pdf" -> Icons.Rounded.PictureAsPdf
        "docx", "doc", "txt", "md", "rtf" -> Icons.Rounded.Description
        "xlsx", "csv", "tsv" -> Icons.Rounded.TableChart
        "json", "xml", "html", "htm" -> Icons.Rounded.Code
        "zip", "gz", "tar", "7z" -> Icons.Rounded.FolderZip
        "mp4", "mkv", "mov", "webm", "3gp" -> Icons.Rounded.VideoFile
        "mp3", "m4a", "aac", "wav", "ogg", "flac" -> Icons.Rounded.AudioFile
        "png", "jpg", "jpeg", "webp", "gif", "bmp", "svg" -> Icons.Rounded.Image
        else -> when (category) {
            FileCategory.IMAGES -> Icons.Rounded.Image
            FileCategory.VIDEOS -> Icons.Rounded.VideoFile
            FileCategory.AUDIO -> Icons.Rounded.AudioFile
            FileCategory.ARCHIVES -> Icons.Rounded.FolderZip
            else -> Icons.Rounded.InsertDriveFile
        }
    }
}

@Composable
fun FileTypeBadgeIcon(
    file: ManagedFile,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    val accent = fileAccentColor(file.extension)
    val context = LocalContext.current
    val isImage = file.extension.lowercase() in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")

    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.16f)
    ) {
        if (isImage) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(Uri.parse(file.uriString))
                    .crossfade(true)
                    .build(),
                contentDescription = file.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))
            )
        } else {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = fileTypeIcon(file.extension, file.category),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(size * 0.54f)
                )
            }
        }
    }
}

@Composable
fun RecentCardPreview(
    file: ManagedFile,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = file.extension.lowercase()
    val accent = fileAccentColor(ext)
    val isImage = ext in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")
    val isVideo = ext in setOf("mp4", "mkv", "mov", "webm", "3gp")

    var pdfPreview by remember(file.id) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(file.id) {
        if (ext == "pdf" && !file.uriString.startsWith("content://")) {
            pdfPreview = withContext(Dispatchers.IO) {
                runCatching {
                    val javaFile = File(file.uriString.removePrefix("file://"))
                    ParcelFileDescriptor.open(javaFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            if (renderer.pageCount > 0) {
                                renderer.openPage(0).use { page ->
                                    val bmp = Bitmap.createBitmap(320, 420, Bitmap.Config.ARGB_8888)
                                    bmp.eraseColor(android.graphics.Color.WHITE)
                                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    bmp
                                }
                            } else null
                        }
                    }
                }.getOrNull()
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        when {
            isImage -> {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(Uri.parse(file.uriString))
                        .crossfade(true)
                        .build(),
                    contentDescription = file.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            pdfPreview != null -> {
                Image(
                    bitmap = pdfPreview!!.asImageBitmap(),
                    contentDescription = file.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    accent.copy(alpha = 0.28f),
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = if (isVideo) Icons.Rounded.PlayCircleFilled else fileTypeIcon(ext, file.category),
                            contentDescription = null,
                            tint = if (isVideo) Color.White.copy(alpha = 0.92f) else accent,
                            modifier = Modifier.size(44.dp)
                        )
                        if (ext.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = accent.copy(alpha = 0.22f)
                            ) {
                                Text(
                                    text = ext.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
