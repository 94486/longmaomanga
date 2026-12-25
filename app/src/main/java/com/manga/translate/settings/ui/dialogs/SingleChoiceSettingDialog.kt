package com.manga.translate.settings.ui.dialogs

import android.content.Context
import android.content.DialogInterface
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog

/**
 * 设置页共享的单选弹窗。
 *
 * 用于语言、主题、阅读显示与翻页动画等选项列表：高亮 [current]，点选后回调
 * [onSelected]；取消按钮不修改设置。
 */
internal fun <T> showSingleChoiceSettingDialog(
    context: Context,
    @StringRes titleRes: Int,
    options: List<T>,
    current: T,
    labelRes: (T) -> Int,
    onSelected: (dialog: DialogInterface, selected: T) -> Unit
) {
    val labels = options.map { context.getString(labelRes(it)) }.toTypedArray()
    val checkedIndex = options.indexOf(current).coerceAtLeast(0)
    AlertDialog.Builder(context)
        .setTitle(titleRes)
        .setSingleChoiceItems(labels, checkedIndex) { dialog, which ->
            onSelected(dialog, options[which])
        }
        .setNegativeButton(android.R.string.cancel, null)
        .show()
}
