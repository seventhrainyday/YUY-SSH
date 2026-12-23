package com.yuy.ssh.ui.sftp

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

/**
 * 6D.1 本地栏：用假 DocumentsProvider 模拟 SAF 树，验证目录列表（目录优先 + 名称排序）、
 * 树根文档 URI 构造、displayName，以及同名改名规则。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocalBrowserTest {

    private data class Doc(val id: String, val name: String, val parent: String, val isDir: Boolean, val size: Long = 0, val modified: Long = 0)

    private class FakeDocsProvider : ContentProvider() {
        companion object {
            var docs: Map<String, Doc> = emptyMap()
        }

        override fun onCreate(): Boolean = true

        private fun row(entry: Doc): Array<Any?> = arrayOf(
            entry.id, entry.name, if (entry.isDir) DocumentsContract.Document.MIME_TYPE_DIR else "text/plain",
            entry.size, entry.modified,
        )

        override fun query(
            uri: Uri, projection: Array<out String>?, selection: String?,
            selectionArgs: Array<out String>?, sortOrder: String?,
        ): Cursor {
            val segs = uri.pathSegments
            val colNames = (projection ?: arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )).toList()
            val c = MatrixCursor(colNames.toTypedArray())
            if (segs.lastOrNull() == "children") {
                val parentId = segs[segs.indexOf("document") + 1]
                docs.values.filter { it.parent == parentId }.forEach { e ->
                    val full = row(e)
                    c.addRow(colNames.map { name ->
                        when (name) {
                            DocumentsContract.Document.COLUMN_DOCUMENT_ID -> full[0]
                            DocumentsContract.Document.COLUMN_DISPLAY_NAME -> full[1]
                            DocumentsContract.Document.COLUMN_MIME_TYPE -> full[2]
                            DocumentsContract.Document.COLUMN_SIZE -> full[3]
                            DocumentsContract.Document.COLUMN_LAST_MODIFIED -> full[4]
                            else -> null
                        }
                    }.toTypedArray())
                }
            } else if (segs.contains("document")) {
                val id = segs[segs.indexOf("document") + 1]
                docs[id]?.let { e ->
                    val full = row(e)
                    c.addRow(colNames.map { name ->
                        when (name) {
                            DocumentsContract.Document.COLUMN_DOCUMENT_ID -> full[0]
                            DocumentsContract.Document.COLUMN_DISPLAY_NAME -> full[1]
                            DocumentsContract.Document.COLUMN_MIME_TYPE -> full[2]
                            DocumentsContract.Document.COLUMN_SIZE -> full[3]
                            DocumentsContract.Document.COLUMN_LAST_MODIFIED -> full[4]
                            else -> null
                        }
                    }.toTypedArray())
                }
            }
            return c
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? = null
    }

    private val authority = "com.yuy.ssh.testdocs"
    private val docs = linkedMapOf(
        "root" to Doc("root", "Download", "none", true),
        "d1" to Doc("d1", "zdir", "root", true, 0, 100),
        "d2" to Doc("d2", "adir", "root", true, 0, 50),
        "f1" to Doc("f1", "b.txt", "root", false, 12, 90),
        "f2" to Doc("f2", "A.log", "root", false, 34, 80),
        "f3" to Doc("f3", "in-adir.txt", "d2", false, 5, 70),
    )

    @Before
    fun setup() {
        FakeDocsProvider.docs = docs
        val provider = Robolectric.buildContentProvider(FakeDocsProvider::class.java).create(authority).get()
        ShadowContentResolver.registerProviderInternal(authority, provider)
    }

    private val tree: Uri get() = Uri.parse("content://$authority/tree/root")
    private val cr get() = ApplicationProvider.getApplicationContext<android.content.Context>().contentResolver

    @Test
    fun root_uri_and_display_name() {
        val rootDoc = LocalBrowser.rootDocUri(tree)
        assertEquals("content://$authority/tree/root/document/root", rootDoc.toString())
        assertEquals("Download", LocalBrowser.displayName(cr, rootDoc))
    }

    @Test
    fun list_sorts_dirs_first_then_name_case_insensitive() {
        val rootDoc = LocalBrowser.rootDocUri(tree)
        val list = LocalBrowser.list(cr, tree, rootDoc)
        assertEquals(listOf("adir", "zdir", "A.log", "b.txt"), list.map { it.name })
        val file = list.first { it.name == "b.txt" }
        assertEquals(false, file.isDir)
        assertEquals(12L, file.size)
        assertEquals("content://$authority/tree/root/document/f1", file.uri)
        assertEquals(90L, file.modifiedAt)
        assertTrue(list.first().isDir)
    }

    @Test
    fun list_subdirectory_and_missing_document() {
        val sub = LocalBrowser.list(cr, tree, Uri.parse("content://$authority/tree/root/document/d2"))
        assertEquals(listOf("in-adir.txt"), sub.map { it.name })
        val empty = LocalBrowser.list(cr, tree, Uri.parse("content://$authority/tree/root/document/nope"))
        assertTrue(empty.isEmpty())
    }

    @Test
    fun unique_name_rule_matches_dual_pane() {
        assertEquals("a.txt", SftpFormat.uniqueName("a.txt", emptySet()))
        assertEquals("a (1).txt", SftpFormat.uniqueName("a.txt", setOf("a.txt")))
        assertEquals("a (2).txt", SftpFormat.uniqueName("a.txt", setOf("a.txt", "a (1).txt")))
        assertEquals("noext (1)", SftpFormat.uniqueName("noext", setOf("noext")))
    }
}
