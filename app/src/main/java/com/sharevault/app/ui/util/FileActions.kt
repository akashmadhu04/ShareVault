package com.sharevault.app.ui.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.sharevault.app.data.model.VaultItemEntity
import com.sharevault.app.engine.MediaStoreExporter
import java.io.File

object FileActions {
    fun getClipboardText(context: Context): String? {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        return cm.primaryClip?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)?.coerceToText(context)?.toString()
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    fun openFile(context: Context, item: VaultItemEntity) {
        val path = item.mediaLocalPath ?: return openUrl(context, item.url)
        val file = File(path)
        if (!file.exists()) {
            Toast.makeText(context, "File not found on device", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, item.mimeType ?: "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Open with"))
        }.onFailure {
            Toast.makeText(context, "No app available to open this file", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareItem(context: Context, item: VaultItemEntity) {
        val path = item.mediaLocalPath
        if (!path.isNullOrBlank() && File(path).exists()) {
            runCatching {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(path))
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = item.mimeType ?: "*/*"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, item.title)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Share media"))
            }
        } else if (!item.url.isNullOrBlank()) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, item.url)
            }
            context.startActivity(Intent.createChooser(intent, "Share link"))
        }
    }

    fun openUrl(context: Context, url: String?) {
        if (url.isNullOrBlank()) return
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    fun exportToGallery(context: Context, item: VaultItemEntity): String? {
        val path = item.mediaLocalPath ?: return null
        val file = File(path)
        if (!file.exists()) return null
        val uri = MediaStoreExporter.exportToGallery(
            context = context,
            sourceFile = file,
            displayName = item.title,
            mimeType = item.mimeType ?: "application/octet-stream",
            itemType = item.typeEnum,
        )
        Toast.makeText(
            context,
            if (uri != null) "Saved to device Gallery / Music / Downloads" else "Export failed",
            Toast.LENGTH_SHORT,
        ).show()
        return uri
    }
}
