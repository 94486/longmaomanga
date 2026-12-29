package com.manga.translate.settings.ui

import android.os.Bundle
import android.text.method.LinkMovementMethod
import androidx.appcompat.app.AppCompatActivity
import androidx.core.text.HtmlCompat
import com.manga.translate.R
import com.manga.translate.app.VersionInfo
import com.manga.translate.databinding.ActivityAboutBinding

/**
 * 关于与鸣谢页：展示软件名称、作者、开源地址、开源协议与第三方开源模块鸣谢。
 */
class AboutActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAboutBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.aboutBackButton.setOnClickListener { finish() }
        bindAboutContent(binding, this)
    }
}

internal fun bindAboutContent(binding: ActivityAboutBinding, activity: AppCompatActivity) {
    binding.aboutVersion.text = activity.getString(
        R.string.about_version_format,
        VersionInfo.versionName(activity)
    )
    binding.aboutInfo.text = HtmlCompat.fromHtml(
        activity.getString(R.string.about_info),
        HtmlCompat.FROM_HTML_MODE_LEGACY
    )
    binding.aboutInfo.movementMethod = LinkMovementMethod.getInstance()
    binding.aboutAckModels.text = activity.getString(R.string.about_ack_models)
    binding.aboutAckDetection.text = activity.getString(R.string.about_ack_detection)
    binding.aboutAckComponents.text = activity.getString(R.string.about_ack_components)
}