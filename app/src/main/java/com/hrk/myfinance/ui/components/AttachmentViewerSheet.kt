package com.hrk.myfinance.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.ImageLoader
import coil.compose.AsyncImage
import com.hrk.myfinance.AppContainer
import com.hrk.myfinance.data.remote.dto.AccountAttachmentDto
import com.hrk.myfinance.data.remote.dto.AttachmentDto
import com.hrk.myfinance.ui.theme.JetBrainsMono
import com.hrk.myfinance.ui.theme.PlusJakartaSans
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

data class ViewerAttachmentItem(
    val filename: String,
    val cacheKey: String,
    val mimeType: String,
    val localFile: File?,
    val remotePath: String?,
    val pendingUpload: Boolean = false,
) {
    val isImage: Boolean
        get() = mimeType.startsWith("image/", ignoreCase = true) ||
            filename.lowercase(Locale.ROOT).let {
                it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".png") || it.endsWith(".webp") || it.endsWith(".gif")
            }

    val isPdf: Boolean
        get() = mimeType.equals("application/pdf", ignoreCase = true) ||
            filename.lowercase(Locale.ROOT).endsWith(".pdf")
}

fun AttachmentDto.toViewerItem(container: AppContainer, dbName: String): ViewerAttachmentItem {
    val resolvedRemote = path?.takeIf { it.isNotBlank() }
        ?: filename?.takeIf { it.isNotBlank() }?.let { "/attachments/entries/$it" }
    val name = originalName?.takeIf { it.isNotBlank() }
        ?: filename?.takeIf { it.isNotBlank() }
        ?: resolvedRemote?.substringAfterLast('/')?.substringBefore('?')
        ?: "attachment"
    val cacheKey = filename?.takeIf { it.isNotBlank() }
        ?: resolvedRemote?.substringAfterLast('/')?.substringBefore('?')
        ?: name
    val directLocal = localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
    val cachedRemote = directLocal ?: container.receiptRepository.getCachedAttachmentFile(dbName, cacheKey)
    val mime = container.receiptRepository.inferMimeType(name, mimeType)
    return ViewerAttachmentItem(
        filename = name,
        cacheKey = cacheKey,
        mimeType = mime,
        localFile = cachedRemote,
        remotePath = resolvedRemote,
        pendingUpload = pendingUpload,
    )
}

fun AccountAttachmentDto.toViewerItem(container: AppContainer, dbName: String): ViewerAttachmentItem {
    val cached = container.receiptRepository.getCachedAttachmentFile(dbName, filename)
    val mime = container.receiptRepository.inferMimeType(filename)
    return ViewerAttachmentItem(
        filename = filename,
        cacheKey = filename,
        mimeType = mime,
        localFile = cached,
        remotePath = url,
        pendingUpload = false,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachmentViewerSheet(
    title: String,
    items: List<ViewerAttachmentItem>,
    dbName: String,
    isOnline: Boolean,
    container: AppContainer,
    imageLoader: ImageLoader,
    onOpenLocalFile: (File, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var loadingIndex by remember { mutableStateOf<Int?>(null) }
    var statusError by remember { mutableStateOf<String?>(null) }
    var zoomImageFile by remember { mutableStateOf<Pair<String, File>?>(null) }
    var cachedOverrides by remember { mutableStateOf<Map<Int, File>>(emptyMap()) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontFamily = PlusJakartaSans,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${items.size} attachment${if (items.size == 1) "" else "s"}",
                        fontFamily = PlusJakartaSans,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            if (!statusError.isNullOrBlank()) {
                Text(
                    text = statusError.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 12.sp,
                )
            }

            if (items.isEmpty()) {
                Text(
                    text = "No attachments found.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    itemsIndexed(items) { index, item ->
                        val localFile = cachedOverrides[index] ?: item.localFile
                        val isCached = localFile != null && localFile.exists()
                        val isLoading = loadingIndex == index
                        val typeLabel = when {
                            item.isImage -> "IMAGE"
                            item.isPdf -> "PDF"
                            else -> "FILE"
                        }
                        val sizeLabel = if (isCached && localFile != null) {
                            formatReadableBytes(localFile.length())
                        } else if (item.pendingUpload) {
                            "Pending Upload"
                        } else if (isOnline) {
                            "Tap to download"
                        } else {
                            "Offline (not cached)"
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = loadingIndex == null) {
                                    statusError = null
                                    if (isCached && localFile != null) {
                                        if (item.isImage) {
                                            zoomImageFile = item.filename to localFile
                                        } else {
                                            container.receiptRepository.openFileSafely(localFile, item.mimeType)
                                                .onFailure { err ->
                                                    statusError = err.message ?: "No app available to open ${item.filename}"
                                                }
                                        }
                                    } else if (item.remotePath != null && isOnline) {
                                        val errHandler = CoroutineExceptionHandler { _, throwable ->
                                            loadingIndex = null
                                            statusError = throwable.message ?: "Download failed"
                                        }
                                        scope.launch(errHandler) {
                                            loadingIndex = index
                                            val res = try {
                                                container.receiptRepository.downloadAndCacheAttachment(
                                                    dbName = dbName,
                                                    api = container.apiService,
                                                    baseUrl = container.activeBaseUrlRef.get(),
                                                    remotePath = item.remotePath,
                                                    filename = item.cacheKey,
                                                )
                                            } catch (e: Exception) {
                                                Result.failure(e)
                                            }
                                            loadingIndex = null
                                            res.onSuccess { downloaded ->
                                                cachedOverrides = cachedOverrides + (index to downloaded)
                                                if (item.isImage) {
                                                    zoomImageFile = item.filename to downloaded
                                                } else {
                                                    container.receiptRepository.openFileSafely(downloaded, item.mimeType)
                                                        .onFailure { err ->
                                                            statusError = err.message ?: "No app available to open ${item.filename}"
                                                        }
                                                }
                                            }.onFailure { err ->
                                                statusError = err.message ?: "Unable to download file"
                                            }
                                        }
                                    } else {
                                        statusError = "Offline — connect to server to download ${item.filename}"
                                    }
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFD1FAE5),
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = when {
                                                item.isImage -> Icons.Rounded.Image
                                                item.isPdf -> Icons.Rounded.PictureAsPdf
                                                else -> Icons.Rounded.AttachFile
                                            },
                                            contentDescription = typeLabel,
                                            tint = Color(0xFF065F46),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.filename,
                                        fontFamily = PlusJakartaSans,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = typeLabel,
                                            fontFamily = JetBrainsMono,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF065F46),
                                        )
                                        Text(
                                            text = "• $sizeLabel",
                                            fontFamily = PlusJakartaSans,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }

                                if (isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = Color(0xFF065F46),
                                    )
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (isCached) Color(0xFFD1FAE5) else MaterialTheme.colorScheme.surfaceVariant,
                                    ) {
                                        Text(
                                            text = if (isCached) "Open" else "Fetch",
                                            fontFamily = PlusJakartaSans,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isCached) Color(0xFF065F46) else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    zoomImageFile?.let { (name, file) ->
        ZoomableImageDialog(
            title = name,
            file = file,
            imageLoader = imageLoader,
            onDismiss = { zoomImageFile = null },
        )
    }
}

@Composable
private fun ZoomableImageDialog(
    title: String,
    file: File,
    imageLoader: ImageLoader,
    onDismiss: () -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            AsyncImage(
                model = file,
                imageLoader = imageLoader,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 5f)
                            scale = newScale
                            offset = if (newScale > 1f) offset + pan else Offset.Zero
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.5f
                                }
                            },
                        )
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.18f),
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close preview",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun formatReadableBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.1f MB", mb)
}
