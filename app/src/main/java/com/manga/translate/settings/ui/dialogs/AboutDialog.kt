package com.manga.translate.settings.ui.dialogs

import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.manga.translate.R
import com.manga.translate.app.VersionInfo
import com.manga.translate.settings.ui.SettingsFragment

/** Offline about dialog: app version and bundled offline engine name. */
internal class AboutDialog(
    private val fragment: SettingsFragment
) {
    fun show() {
        val context = fragment.requireContext()
        val versionName = VersionInfo.versionName(context)
        val dialogView = fragment.layoutInflater.inflate(R.layout.dialog_about, null)
        dialogView.findViewById<TextView>(R.id.about_dialog_message).text = listOf(
            fragment.getString(R.string.about_dialog_message, versionName),
            fragment.getString(R.string.about_offline_engine)
        ).joinToString("\n\n")
        val dialog = AlertDialog.Builder(context)
            .setTitle(R.string.about_dialog_title)
            .setView(dialogView)
            .create()
        dialogView.findViewById<View>(R.id.about_dialog_close).setOnClickListener {
            dialog.dismiss()
        }
        dialog.show()
    }
}