package com.manga.translate.app

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.manga.translate.R
import com.manga.translate.library.LibraryFragment
import com.manga.translate.settings.ui.SettingsFragment

class MainPagerAdapter(activity: FragmentActivity) : FragmentStateAdapter(activity) {
    override fun getItemCount(): Int = 2

    override fun createFragment(position: Int): Fragment {
        return when (position) {
            LIBRARY_INDEX -> LibraryFragment()
            else -> SettingsFragment()
        }
    }

    @StringRes
    fun getTitleRes(position: Int): Int {
        return when (position) {
            LIBRARY_INDEX -> R.string.tab_library
            else -> R.string.tab_settings
        }
    }

    @DrawableRes
    fun getIconRes(position: Int): Int {
        return when (position) {
            LIBRARY_INDEX -> R.drawable.ic_tab_library
            else -> R.drawable.ic_tab_settings
        }
    }

    companion object {
        const val LIBRARY_INDEX = 0
        const val SETTINGS_INDEX = 1
    }
}