package io.legado.app.ui.main.rss

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.SubMenu
import android.view.View
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.appcompat.widget.SearchView
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.legado.app.R
import io.legado.app.base.VMBaseFragment
import io.legado.app.base.adapter.ItemViewHolder
import io.legado.app.constant.AppLog
import io.legado.app.data.AppDatabase
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssSource
import io.legado.app.databinding.FragmentRssBinding
import io.legado.app.databinding.ItemYejianBuiltinSourceBinding
import io.legado.app.databinding.ViewYejianSubscriptionSectionsBinding
import io.legado.app.help.DefaultData
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.theme.primaryColor
import io.legado.app.lib.theme.primaryTextColor
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.main.MainFragmentInterface
import io.legado.app.ui.rss.article.ReadRecordDialog
import io.legado.app.ui.rss.article.RssSortActivity
import io.legado.app.ui.rss.favorites.RssFavoritesActivity
import io.legado.app.ui.rss.read.ReadRssActivity
import io.legado.app.ui.rss.source.edit.RssSourceEditActivity
import io.legado.app.ui.rss.source.manage.RssSourceActivity
import io.legado.app.ui.rss.subscription.RuleSubActivity
import io.legado.app.utils.applyTint
import io.legado.app.utils.flowWithLifecycleAndDatabaseChange
import io.legado.app.utils.openUrl
import io.legado.app.utils.setEdgeEffectColor
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.transaction
import io.legado.app.utils.viewbindingdelegate.viewBinding
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

private const val TELEGRAM_SOURCE_URL = "https://t.me/voyla"

/**
 * 订阅界面
 */
class RssFragment() : VMBaseFragment<RssViewModel>(R.layout.fragment_rss), MainFragmentInterface,
    RssAdapter.CallBack {

    constructor(position: Int) : this() {
        val bundle = Bundle()
        bundle.putInt("position", position)
        arguments = bundle
    }

    override val position: Int? get() = arguments?.getInt("position")

    private val binding by viewBinding(FragmentRssBinding::bind)
    override val viewModel by viewModels<RssViewModel>()
    private lateinit var adapter: RssAdapter
    private lateinit var sections: SubscriptionSectionsAdapter
    private val builtInSourceIcons by lazy {
        DefaultData.rssSources.associate { source ->
            source.sourceUrl to when (source.sourceName) {
                "源仓库" -> R.drawable.ic_folder_outline
                "导入" -> R.drawable.ic_import
                "Meow云" -> R.drawable.ic_cfg_backup
                else -> R.drawable.ic_bottom_rss_feed
            }
        }
    }
    private val searchView: SearchView get() = binding.sourceSearch.root
    private var groupsFlowJob: Job? = null
    private var rssFlowJob: Job? = null
    private val groups = linkedSetOf<String>()
    private var groupsMenu: SubMenu? = null

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        setSupportToolbar(binding.titleBar.toolbar)
        binding.openRuleSubscription.setOnClickListener { startActivity<RuleSubActivity>() }
        initSearchView()
        initRecyclerView()
        initGroupData()
        upRssFlowJob(searchView.query.toString())
    }

    override fun onCompatCreateOptionsMenu(menu: Menu) {
        menuInflater.inflate(R.menu.main_rss, menu)
        groupsMenu = menu.findItem(R.id.menu_group)?.subMenu
        upGroupsMenu()
    }

    override fun onCompatOptionsItemSelected(item: MenuItem) {
        super.onCompatOptionsItemSelected(item)
        when (item.itemId) {
            R.id.menu_read_record -> showDialogFragment<ReadRecordDialog>()
            R.id.menu_rss_star -> startActivity<RssFavoritesActivity>()
            R.id.menu_subscriptions_manage -> startActivity<RssSourceActivity>()
            else -> if (item.groupId == R.id.menu_group_text) {
                searchView.setQuery("group:${item.title}", true)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        searchView.clearFocus()
    }

    override fun onDestroyView() {
        groupsMenu = null
        binding.recyclerView.adapter = null
        super.onDestroyView()
    }

    private fun upGroupsMenu() = groupsMenu?.transaction { subMenu ->
        subMenu.removeGroup(R.id.menu_group_text)
        groups.forEach {
            subMenu.add(R.id.menu_group_text, Menu.NONE, Menu.NONE, it)
        }
    }

    private fun initSearchView() {
        searchView.applyTint(primaryTextColor)
        searchView.queryHint = getString(R.string.search_rss_source)
        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean {
                searchView.clearFocus()
                return true
            }

            override fun onQueryTextChange(newText: String?): Boolean {
                upRssFlowJob(newText)
                return false
            }
        })
    }

    private fun initRecyclerView() {
        adapter = RssAdapter(requireContext(), this, this, viewLifecycleOwner.lifecycle)
        binding.recyclerView.setEdgeEffectColor(primaryColor)
        sections = SubscriptionSectionsAdapter()
        val manager = binding.recyclerView.layoutManager as GridLayoutManager
        manager.spanCount = (resources.configuration.screenWidthDp / 220).coerceIn(1, 4)
        binding.recyclerView.adapter = ConcatAdapter(sections, adapter)
        manager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int) = if (position == 0) manager.spanCount else 1
        }
    }

    private fun initGroupData() {
        groupsFlowJob?.cancel()
        groupsFlowJob = viewLifecycleOwner.lifecycleScope.launch {
            appDb.rssSourceDao.flowEnabledGroups().catch {
                AppLog.put("订阅界面获取分组数据失败\n${it.localizedMessage}", it)
            }.flowWithLifecycleAndDatabaseChange(
                viewLifecycleOwner.lifecycle,
                Lifecycle.State.RESUMED,
                AppDatabase.RSS_SOURCE_TABLE_NAME
            ).conflate().collect {
                groups.clear()
                groups.addAll(it)
                upGroupsMenu()
            }
        }
    }

    private fun upRssFlowJob(searchKey: String? = null) {
        rssFlowJob?.cancel()
        rssFlowJob = viewLifecycleOwner.lifecycleScope.launch {
            when {
                searchKey.isNullOrEmpty() -> appDb.rssSourceDao.flowEnabled()
                searchKey.startsWith("group:") -> {
                    val key = searchKey.substringAfter("group:")
                    appDb.rssSourceDao.flowEnabledByGroup(key)
                }

                else -> appDb.rssSourceDao.flowEnabled(searchKey)
            }.flowWithLifecycleAndDatabaseChange(
                viewLifecycleOwner.lifecycle,
                Lifecycle.State.RESUMED,
                AppDatabase.RSS_SOURCE_TABLE_NAME
            ).catch {
                AppLog.put("订阅界面更新数据出错", it)
            }.flowOn(IO).collect { sources ->
                val (builtIn, custom) = sources.partition { it.sourceUrl in builtInSourceIcons }
                sections.update(builtIn, custom.isNotEmpty(), searchKey)
                adapter.setItems(custom)
            }
        }
    }

    private inner class SubscriptionSectionsAdapter : RecyclerView.Adapter<ItemViewHolder>() {
        private var sources: List<RssSource> = emptyList()
        private var hasCustom = false
        private var unfiltered = true
        private var showTelegram = true

        override fun getItemCount() = 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            ItemViewHolder(ViewYejianSubscriptionSectionsBinding.inflate(layoutInflater, parent, false))

        override fun onBindViewHolder(holder: ItemViewHolder, position: Int) {
            val header = holder.binding as ViewYejianSubscriptionSectionsBinding
            val hasBuiltIn = sources.isNotEmpty() || showTelegram
            header.builtInSection.isVisible = hasBuiltIn
            header.mySubscriptions.isVisible = unfiltered || hasCustom
            header.tvEmptyMsg.isVisible = !hasCustom && (unfiltered || !hasBuiltIn)
            header.tvEmptyMsg.setText(
                if (unfiltered) R.string.library_no_subscriptions
                else R.string.library_no_matching_sources
            )
            header.importSubscriptions.isVisible = unfiltered && !hasCustom
            header.importSubscriptions.setOnClickListener {
                startActivity<RssSourceActivity> { putExtra(RssSourceActivity.EXTRA_IMPORT_LINK, true) }
            }
            renderBuiltInSources(header.builtInSources, sources, showTelegram)
        }

        fun update(builtIn: List<RssSource>, hasCustomSources: Boolean, searchKey: String?) {
            sources = builtIn
            hasCustom = hasCustomSources
            unfiltered = searchKey.isNullOrBlank()
            val query = searchKey.orEmpty().trim()
            showTelegram = unfiltered || (!query.startsWith("group:") &&
                (getString(R.string.yejian_telegram_sources).contains(query, ignoreCase = true) ||
                    "Telegram".contains(query, ignoreCase = true) ||
                    TELEGRAM_SOURCE_URL.contains(query, ignoreCase = true)))
            notifyItemChanged(0)
        }
    }

    private fun renderBuiltInSources(
        container: ViewGroup,
        sources: List<RssSource>,
        showTelegram: Boolean
    ) {
        container.removeAllViews()
        sources.forEach { source ->
            val tile = addBuiltInTile(
                container, source.sourceName, builtInSourceIcons.getValue(source.sourceUrl)
            ) { openRss(source) }
            tile.setOnLongClickListener {
                adapter.showMenu(tile, source)
                true
            }
        }
        if (showTelegram) {
            addBuiltInTile(
                container, getString(R.string.yejian_telegram_sources), R.drawable.ic_paper_plane
            ) { context?.openUrl(TELEGRAM_SOURCE_URL) }
        }
    }

    private fun addBuiltInTile(
        container: ViewGroup,
        name: String,
        @DrawableRes icon: Int,
        onClick: () -> Unit
    ): View {
        val tile = ItemYejianBuiltinSourceBinding.inflate(layoutInflater, container, false)
        tile.sourceName.text = name
        tile.sourceIcon.setImageResource(icon)
        tile.root.setOnClickListener { onClick() }
        container.addView(tile.root)
        return tile.root
    }

    override fun openRss(rssSource: RssSource) {
        if (rssSource.singleUrl) {
            viewModel.getSingleUrl(rssSource) { url ->
                if (url.startsWith("http", true)) {
                    ReadRssActivity.start(
                        requireContext(),
                        true,
                        rssSource.sourceUrl,
                        rssSource.sourceName,
                        url
                    )
                } else {
                    context?.openUrl(url)
                }
            }
        } else {
            viewModel.launchRssWithHtml(rssSource, {
                startActivity<RssSortActivity> {
                    putExtra("sourceUrl", rssSource.sourceUrl)
                }
            }) { html ->
                ReadRssActivity.start(
                    requireContext(),
                    true,
                    rssSource.sourceUrl,
                    rssSource.sourceName,
                    startHtml = html
                )
            }
        }
    }

    override fun toTop(rssSource: RssSource) {
        viewModel.topSource(rssSource)
    }

    override fun login(rssSource: RssSource) {
        startActivity<SourceLoginActivity> {
            putExtra("type", "rssSource")
            putExtra("key", rssSource.sourceUrl)
        }
    }

    override fun edit(rssSource: RssSource) {
        startActivity<RssSourceEditActivity> {
            putExtra("sourceUrl", rssSource.sourceUrl)
        }
    }

    override fun del(rssSource: RssSource) {
        alert(R.string.delete_source) {
            setMessage(getString(R.string.sure_del) + "\n" + rssSource.sourceName)
            noButton()
            yesButton {
                viewModel.del(rssSource)
            }
        }
    }

    override fun disable(rssSource: RssSource) {
        viewModel.disable(rssSource)
    }
}
