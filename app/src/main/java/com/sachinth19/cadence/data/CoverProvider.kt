package com.sachinth19.cadence.data

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

/** Read-only access to album covers, so Android Auto can show them. */
class CoverProvider : ContentProvider() {
    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val key = uri.lastPathSegment.orEmpty()
        // Keys are MD5 hashes; anything else could point outside the artwork folder.
        if (mode != "r" || !KEY.matches(key)) throw FileNotFoundException(uri.toString())
        val file = File(File(requireNotNull(context).filesDir, "artwork"), key)
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri) = "image/*"

    override fun query(
        uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?,
    ): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0

    companion object {
        private val KEY = Regex("[0-9a-f]{32}")

        fun uri(context: Context, key: String): Uri = Uri.parse("content://${context.packageName}.covers/$key")
    }
}
