package com.example.imagex.ui.navigation

import android.net.Uri

object Routes {

    // ---------------- Bottom tabs ----------------
    const val PHOTOS = "photos"
    const val FOR_YOU = "for_you"

    // ---------------- Secure Space ----------------
    const val VAULT_LOGIN = "vault_login"
    const val VAULT_HOME = "vault_home"

    // Vault flow (PRIVATE STORAGE)
    const val VAULT_FOLDER = "vault_folder"
    const val VAULT_VIEWER = "vault_viewer"

    // ---------------- Device gallery flow ----------------
    const val FOLDER = "folder"
    const val VIEWER = "viewer"
    const val SELECTION = "selection"
    const val EDITOR = "editor"

    // =====================================================
    // ================= Route builders ====================
    // =====================================================

    /* -------- Device folders -------- */

    fun folderRoute(bucketId: Long, folderName: String): String {
        return "$FOLDER/$bucketId/${Uri.encode(folderName)}"
    }

    fun viewerRoute(
        bucketId: Long,
        folderName: String,
        startIndex: Int
    ): String {
        return "$VIEWER/$bucketId/${Uri.encode(folderName)}/$startIndex"
    }

    fun selectionRoute(
        bucketId: Long,
        folderName: String,
        startIndex: Int
    ): String {
        return "$SELECTION/$bucketId/${Uri.encode(folderName)}/$startIndex"
    }

    fun editorRoute(
        bucketId: Long,
        folderName: String,
        index: Int
    ): String {
        return "$EDITOR/$bucketId/${Uri.encode(folderName)}/$index"
    }

    /* -------- Vault (Secure Space) -------- */

    fun vaultFolderRoute(folderName: String): String {
        return "$VAULT_FOLDER/${Uri.encode(folderName)}"
    }

    fun vaultViewerRoute(
        folderName: String,
        startIndex: Int
    ): String {
        return "$VAULT_VIEWER/${Uri.encode(folderName)}/$startIndex"
    }
}
