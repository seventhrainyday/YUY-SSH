package com.yuy.ssh.ui.sftp

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract

/** 6D.1: SAF 本地目录里的一项。 */
data class LocalEntry(
    val name: String,
    val uri: String,
    val isDir: Boolean,
    val size: Long,
    val modifiedAt: Long,
)

/**
 * SAF（Storage Access Framework）本地目录浏览：只用 DocumentsContract 的树 URI + 文档 URI，
 * 不做全盘存储权限，也不需要 File 路径（这样 Android 10+ 分区存储下也稳定）。
 */
object LocalBrowser {
    /** 树 URI 的根目录文档 URI。 */
    fun rootDocUri(treeUri: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))

    /** 某个目录文档下的子项（目录在前，再按名称排序）。 */
    fun list(cr: ContentResolver, treeUri: Uri, dirUri: Uri): List<LocalEntry> {
        val parentId = DocumentsContract.getDocumentId(dirUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
        val out = ArrayList<LocalEntry>()
        cr.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            ),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: continue
                val mime = c.getString(2).orEmpty()
                out += LocalEntry(
                    name = name,
                    uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id).toString(),
                    isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                    size = if (c.isNull(3)) 0L else c.getLong(3),
                    modifiedAt = if (c.isNull(4)) 0L else c.getLong(4),
                )
            }
        }
        return out.sortedWith(compareByDescending<LocalEntry> { it.isDir }.thenBy { it.name.lowercase() })
    }

    /** 读取文档显示名（树根目录名等）。 */
    fun displayName(cr: ContentResolver, docUri: Uri): String {
        cr.query(docUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) return c.getString(0) ?: ""
        }
        return ""
    }

    /** 在 [dirUri] 里新建空文档，返回新文档 URI；失败返回 null。 */
    fun createDocument(cr: ContentResolver, treeUri: Uri, dirUri: Uri, name: String, mime: String = "application/octet-stream"): Uri? =
        runCatching {
            DocumentsContract.createDocument(
                cr,
                DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getDocumentId(dirUri)),
                mime,
                name,
            )
        }.getOrNull()

    fun delete(cr: ContentResolver, docUri: Uri): Boolean =
        runCatching { DocumentsContract.deleteDocument(cr, docUri) }.getOrDefault(false)
}
