package io.legado.app.ui.main.my

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.legado.app.R
import io.legado.app.base.BaseFragment
import io.legado.app.constant.PreferKey
import io.legado.app.databinding.FragmentMyConfigBinding
import io.legado.app.databinding.FragmentYejianSettingsBinding
import io.legado.app.databinding.ItemYejianSettingsLinkBinding
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.ui.about.AboutActivity
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.about.ReadRecordActivity
import io.legado.app.ui.book.bookmark.AllBookmarkActivity
import io.legado.app.ui.book.source.manage.BookSourceActivity
import io.legado.app.ui.book.toc.rule.TxtTocRuleActivity
import io.legado.app.ui.config.ConfigActivity
import io.legado.app.ui.config.ConfigTag
import io.legado.app.ui.dict.rule.DictRuleActivity
import io.legado.app.ui.file.FileManageActivity
import io.legado.app.ui.main.MainFragmentInterface
import io.legado.app.ui.replace.ReplaceRuleActivity
import io.legado.app.ui.rss.source.manage.RssSourceActivity
import io.legado.app.ui.rss.subscription.RuleSubActivity
import io.legado.app.utils.putPrefString
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import io.legado.app.utils.startActivity
import io.legado.app.utils.viewbindingdelegate.viewBinding

class MyFragment() : BaseFragment(R.layout.fragment_my_config), MainFragmentInterface {

    constructor(position: Int) : this() {
        arguments = Bundle().apply { putInt("position", position) }
    }

    override val position: Int? get() = arguments?.getInt("position")
    private val binding by viewBinding(FragmentMyConfigBinding::bind)

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        setSupportToolbar(binding.titleBar.toolbar)
        val fragmentTag = "prefFragment"
        if (childFragmentManager.findFragmentByTag(fragmentTag) == null) {
            childFragmentManager.beginTransaction()
                .add(R.id.pre_fragment, MyPreferenceFragment(), fragmentTag)
                .commit()
        }
    }

    override fun onCompatCreateOptionsMenu(menu: Menu) {
        menuInflater.inflate(R.menu.main_my, menu)
    }

    override fun onCompatOptionsItemSelected(item: MenuItem) {
        if (item.itemId == R.id.menu_help) showHelp("appHelp")
    }

    class MyPreferenceFragment : BaseFragment(R.layout.fragment_yejian_settings) {

        private val binding by viewBinding(FragmentYejianSettingsBinding::bind)
        private val themeIds = listOf(R.id.theme_system, R.id.theme_light, R.id.theme_dark, R.id.theme_eink)

        override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
            initThemeSelection()
            with(binding) {
                addLink(readingLinks, R.string.read_record, R.drawable.ic_history) {
                    startActivity<ReadRecordActivity>()
                }
                addLink(readingLinks, R.string.bookmark, R.drawable.ic_bookmark) {
                    startActivity<AllBookmarkActivity>()
                }
                addLink(commonLinks, R.string.backup_restore, R.drawable.ic_cfg_backup, index = 0) {
                    startActivity<ConfigActivity> { putExtra("configTag", ConfigTag.BACKUP_CONFIG) }
                }
                setAdvancedExpanded(savedInstanceState?.getBoolean("advancedExpanded") == true)
                toggleAdvancedSettings.linkText.setText(R.string.yejian_advanced_settings)
                toggleAdvancedSettings.linkIcon.setImageResource(R.drawable.ic_cfg_other)
                toggleAdvancedSettings.root.setOnClickListener { setAdvancedExpanded(!advancedLinks.isVisible) }
                addLink(advancedLinks, R.string.theme_setting, R.drawable.ic_cfg_theme) {
                    startActivity<ConfigActivity> { putExtra("configTag", ConfigTag.THEME_CONFIG) }
                }
                addLink(advancedLinks, R.string.book_source_manage, R.drawable.ic_cfg_source) {
                    startActivity<BookSourceActivity>()
                }
                addLink(advancedLinks, R.string.library_manage_subscriptions, R.drawable.ic_bottom_rss_feed) {
                    startActivity<RssSourceActivity>()
                }
                addLink(advancedLinks, R.string.rule_subscription, R.drawable.ic_groups) {
                    startActivity<RuleSubActivity>()
                }
                addLink(advancedLinks, R.string.yejian_reader_tools, R.drawable.ic_cfg_replace, open = ::showReadingRules)
                addLink(advancedLinks, R.string.file_manage, R.drawable.ic_folder_outline) {
                    startActivity<FileManageActivity>()
                }
                addLink(advancedLinks, R.string.other_setting, R.drawable.ic_cfg_other) {
                    startActivity<ConfigActivity> { putExtra("configTag", ConfigTag.OTHER_CONFIG) }
                }
                addLink(advancedLinks, R.string.log, R.drawable.ic_cfg_about) {
                    showDialogFragment<AppLogDialog>()
                }
                addLink(advancedLinks, R.string.about, R.drawable.ic_cfg_about) {
                    startActivity<AboutActivity>()
                }
            }
        }

        override fun onSaveInstanceState(outState: Bundle) {
            super.onSaveInstanceState(outState)
            if (view != null) outState.putBoolean("advancedExpanded", binding.advancedLinks.isVisible)
        }

        private fun setAdvancedExpanded(expanded: Boolean) {
            binding.advancedLinks.isVisible = expanded
            binding.toggleAdvancedSettings.linkChevron.setImageResource(
                if (expanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more
            )
        }

        private fun initThemeSelection() {
            val mode = AppConfig.themeMode?.toIntOrNull() ?: 0
            binding.themeModes.check(themeIds.getOrElse(mode) { themeIds.first() })
            binding.themeModes.addOnButtonCheckedListener { _, checkedId, checked ->
                if (!checked) return@addOnButtonCheckedListener
                val next = themeIds.indexOf(checkedId).toString()
                if (next != AppConfig.themeMode) {
                    val context = requireContext()
                    context.putPrefString(PreferKey.themeMode, next)
                    ThemeConfig.applyDayNight(context)
                }
            }
        }

        private fun addLink(
            group: LinearLayout,
            @StringRes title: Int,
            @DrawableRes icon: Int,
            index: Int = group.childCount,
            open: () -> Unit
        ) {
            val link = ItemYejianSettingsLinkBinding.inflate(layoutInflater, group, false)
            link.linkIcon.setImageResource(icon)
            link.linkText.setText(title)
            link.root.setOnClickListener { open() }
            group.addView(link.root, index)
        }

        private fun showReadingRules() {
            val actions = listOf(
                R.string.replace_purify to { startActivity<ReplaceRuleActivity>() },
                R.string.dict_rule to { startActivity<DictRuleActivity>() },
                R.string.txt_toc_rule to { startActivity<TxtTocRuleActivity>() }
            )
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.yejian_reader_tools)
                .setItems(actions.map { getString(it.first) }.toTypedArray()) { _, index ->
                    actions[index].second.invoke()
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }
}
