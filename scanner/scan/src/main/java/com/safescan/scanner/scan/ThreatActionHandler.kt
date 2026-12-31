package com.safescan.scanner.scan

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import dagger.hilt.android.qualifiers.ApplicationContext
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

    /** Requests deletion through the document provider for a user-selected SAF document. */
    fun deleteSelectedDocument(documentUri: Uri): Boolean {
        require(DocumentsContract.isDocumentUri(context, documentUri)) {
            "A document URI from the selected document provider is required."
        }
        return DocumentsContract.deleteDocument(context.contentResolver, documentUri)
    }
}
