package io.legado.app.ui.book.read.config

import androidx.annotation.StringRes
import androidx.core.view.ViewCompat
import androidx.fragment.app.DialogFragment
import io.legado.app.databinding.ReaderSettingsPanelHeaderBinding
import io.legado.app.lib.theme.bottomBackground
import io.legado.app.lib.theme.getPrimaryTextColor
import io.legado.app.utils.ColorUtils

internal fun DialogFragment.initReaderSettingsHeader(
    header: ReaderSettingsPanelHeaderBinding,
    @StringRes title: Int
) {
    val context = requireContext()
    val primaryColor = context.getPrimaryTextColor(ColorUtils.isColorLight(context.bottomBackground))
    header.title.setTextColor(primaryColor)
    header.title.setText(title)
    header.close.setColorFilter(primaryColor)
    header.options.setColorFilter(primaryColor)
    ViewCompat.setAccessibilityHeading(header.title, true)
    header.close.setOnClickListener { dismissAllowingStateLoss() }
}
