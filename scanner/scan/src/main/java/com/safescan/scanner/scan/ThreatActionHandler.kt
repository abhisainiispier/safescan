package com.safescan.scanner.scan

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.system.ErrnoException
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.FileNotFoundException
import javax.inject.Inject

/** Performs only actions explicitly initiated by the user from a confirmed finding. */
class ThreatActionHandler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    /** Launches Android's own uninstall confirmation UI; it does not uninstall silently. */
    fun requestUninstall(packageName: String) {
        require(AndroidPackageName.isValid(packageName)) {
            "A valid Android application ID is required."
        }
        require(packageName != context.packageName) {
            "SafeScan cannot request its own uninstall from a scan finding."
        }
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /**
     * Deletes only when the selected provider granted write access. A true result
     * is returned only after a follow-up provider query confirms the document is gone.
     */
    fun deleteSelectedDocument(documentUri: Uri): Boolean {
        require(DocumentsContract.isDocumentUri(context, documentUri)) {
            "A document URI from the selected document provider is required."
        }
        val hasPersistedWrite = context.contentResolver.persistedUriPermissions.any {
            it.uri == documentUri && it.isWritePermission
        }
        val hasTransientWrite = context.checkUriPermission(
            documentUri,
            android.os.Process.myPid(),
            android.os.Process.myUid(),
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!hasPersistedWrite && !hasTransientWrite) {
            throw SecurityException("This provider granted read access only. Choose a file or folder provider that grants write access to delete it.")
        }
        val accepted = DocumentsContract.deleteDocument(context.contentResolver, documentUri)
        if (!accepted) return false
        return isConfirmedGone(documentUri)
    }

    private fun isConfirmedGone(uri: Uri): Boolean {
        return try {
            val cursor = context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )
            if (cursor != null) {
                cursor.use { !it.moveToFirst() }
            } else {
                false
            }
        } catch (_: FileNotFoundException) {
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }
}
