package io.legado.app.ui.main.bookshelf

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.SeekBar
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.LiveData
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import io.legado.app.R
import io.legado.app.base.VMBaseFragment
import io.legado.app.constant.EventBus
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.databinding.DialogBookshelfActionsBinding
import io.legado.app.databinding.DialogBookshelfConfigBinding
import io.legado.app.databinding.DialogEditTextBinding
import io.legado.app.help.DirectLinkUpload
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.dialogs.alert
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.book.cache.CacheActivity
import io.legado.app.ui.book.group.GroupManageDialog
import io.legado.app.ui.book.import.local.ImportBookActivity
import io.legado.app.ui.book.import.remote.RemoteBookActivity
import io.legado.app.ui.book.manage.BookshelfManageActivity
import io.legado.app.ui.book.search.SearchActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.main.MainFragmentInterface
import io.legado.app.ui.main.MainViewModel
import io.legado.app.ui.widget.dialog.WaitDialog
import io.legado.app.ui.widget.seekbar.SeekBarChangeListener
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.postEvent
import io.legado.app.utils.readText
import io.legado.app.utils.sendToClip
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi

abstract class BaseBookshelfFragment(layoutId: Int) : VMBaseFragment<BookshelfViewModel>(layoutId),
    MainFragmentInterface {

    override val position: Int? get() = arguments?.getInt("position")

    val activityViewModel by activityViewModels<MainViewModel>()
    override val viewModel by viewModels<BookshelfViewModel>()

    private val importBookshelf = registerForActivityResult(HandleFileContract()) {
        kotlin.runCatching {
            it.uri?.readText(requireContext())?.let { text ->
                viewModel.importBookshelf(text, groupId)
            }
        }.onFailure {
            toastOnUi(it.localizedMessage ?: "ERROR")
        }
    }
    private val exportResult = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            alert(R.string.export_success) {
                if (uri.toString().isAbsUrl()) {
                    setMessage(DirectLinkUpload.getSummary())
                }
                val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                    editView.hint = getString(R.string.path)
                    editView.setText(uri.toString())
                }
                customView { alertBinding.root }
                okButton {
                    requireContext().sendToClip(uri.toString())
                }
            }
        }
    }
    abstract val groupId: Long
    abstract val books: List<Book>
    abstract var onlyUpdateRead: Boolean
    private var groupsLiveData: LiveData<List<BookGroup>>? = null
    private var actionsDialog: BottomSheetDialog? = null
    private val waitDialog by lazy {
        WaitDialog(requireContext()).apply {
            setOnCancelListener {
                viewModel.addBookJob?.cancel()
            }
        }
    }

    abstract fun gotoTop()

    override fun onCompatCreateOptionsMenu(menu: Menu) {
        menuInflater.inflate(R.menu.main_bookshelf, menu)
    }

    override fun onCompatOptionsItemSelected(item: MenuItem) {
        super.onCompatOptionsItemSelected(item)
        when (item.itemId) {
            R.id.menu_search -> startActivity<SearchActivity>()
            R.id.menu_bookshelf_actions -> showBookshelfActions()
        }
    }

    override fun onDestroyView() {
        actionsDialog?.dismiss()
        super.onDestroyView()
    }

    private fun showBookshelfActions() {
        if (actionsDialog?.isShowing == true) return
        val dialog = BottomSheetDialog(requireContext())
        val binding = DialogBookshelfActionsBinding.inflate(dialog.layoutInflater)
        dialog.setContentView(binding.root)
        dialog.behavior.skipCollapsed = true
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            ?.setBackgroundColor(Color.TRANSPARENT)

        with(binding) {
            val actions = listOf(
                menuBookshelfLayout, menuUpdateToc, menuBookshelfManage, menuGroupManage,
                menuAddLocal, menuRemote, menuAddUrl, menuDownload,
                menuImportBookshelf, menuExportBookshelf, menuLog
            )
            actions.forEach { action ->
                action.setOnClickListener {
                    dialog.dismiss()
                    runBookshelfAction(it.id)
                }
            }
            closeActions.setOnClickListener { dialog.dismiss() }
            fun showSection(section: View) {
                val open = !section.isVisible
                addOptions.isVisible = open && section == addOptions
                secondaryActions.isVisible = open && section == secondaryActions
                moreActions.setCompoundDrawablesRelativeWithIntrinsicBounds(
                    R.drawable.ic_more, 0,
                    if (secondaryActions.isVisible) R.drawable.ic_expand_less else R.drawable.ic_expand_more,
                    0
                )
                if (open) root.post { root.smoothScrollTo(0, section.bottom - root.height) }
            }
            addBooks.setOnClickListener { showSection(addOptions) }
            moreActions.setOnClickListener { showSection(secondaryActions) }
        }
        actionsDialog = dialog
        dialog.setOnDismissListener { if (actionsDialog === dialog) actionsDialog = null }
        dialog.show()
    }

    private fun runBookshelfAction(action: Int) {
        when (action) {
            R.id.menu_remote -> startActivity<RemoteBookActivity>()
            R.id.menu_update_toc -> activityViewModel.upToc(books, onlyUpdateRead)
            R.id.menu_bookshelf_layout -> configBookshelf()
            R.id.menu_group_manage -> showDialogFragment<GroupManageDialog>()
            R.id.menu_add_local -> startActivity<ImportBookActivity>()
            R.id.menu_add_url -> showAddBookByUrlAlert()
            R.id.menu_bookshelf_manage -> startActivity<BookshelfManageActivity> {
                putExtra("groupId", groupId)
            }

            R.id.menu_download -> startActivity<CacheActivity> {
                putExtra("groupId", groupId)
            }

            R.id.menu_export_bookshelf -> viewModel.exportBookshelf(books) { file ->
                exportResult.launch {
                    mode = HandleFileContract.EXPORT
                    fileData =
                        HandleFileContract.FileData("bookshelf.json", file, "application/json")
                }
            }

            R.id.menu_import_bookshelf -> importBookshelfAlert(groupId)
            R.id.menu_log -> showDialogFragment<AppLogDialog>()
        }
    }

    protected fun initBookGroupData() {
        groupsLiveData?.removeObservers(viewLifecycleOwner)
        groupsLiveData = appDb.bookGroupDao.show.apply {
            observe(viewLifecycleOwner) {
                upGroup(it)
            }
        }
    }

    abstract fun upGroup(data: List<BookGroup>)

    abstract fun upSort()

    override fun observeLiveBus() {
        viewModel.addBookProgressLiveData.observe(this) { count ->
            if (count < 0) {
                waitDialog.dismiss()
            } else {
                waitDialog.setText("添加中... ($count)")
            }
        }
    }

    @SuppressLint("InflateParams")
    fun showAddBookByUrlAlert() {
        alert(titleResource = R.string.add_book_url) {
            val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                editView.hint = "url"
            }
            customView { alertBinding.root }
            okButton {
                alertBinding.editView.text?.toString()?.let {
                    waitDialog.setText("添加中...")
                    waitDialog.show()
                    viewModel.addBookByUrl(it)
                }
            }
            cancelButton()
        }
    }

    @SuppressLint("InflateParams")
    fun configBookshelf() {
        val binding = DialogBookshelfConfigBinding.inflate(layoutInflater)
        val sortOptions = arrayOf(
            R.string.bookshelf_px_0, R.string.bookshelf_px_1, R.string.bookshelf_px_2,
            R.string.bookshelf_px_3, R.string.bookshelf_px_4, R.string.bookshelf_px_5
        ).map(::getString).toTypedArray()
        val groupOptions = resources.getStringArray(R.array.group_style)
        val nameOptions = arrayOf(
            getString(R.string.show), getString(R.string.hide), getString(R.string.overlay)
        )
        var selectedSort = AppConfig.bookshelfSort.takeIf { it in sortOptions.indices } ?: 0
        var selectedGroupStyle = AppConfig.bookGroupStyle.takeIf { it in groupOptions.indices } ?: 0
        var selectedNameStyle = AppConfig.showBookname.takeIf { it in nameOptions.indices } ?: 0

        with(binding) {
            layoutPicker.selectedLayout = AppConfig.bookshelfLayout
            bookName.isVisible = layoutPicker.selectedLayout >= 2
            layoutPicker.onLayoutSelected = { bookName.isVisible = it >= 2 }
            swShowUnread.isChecked = AppConfig.showUnread
            swShowLastUpdateTime.isChecked = AppConfig.showLastUpdateTime
            swShowWaitUpBooks.isChecked = AppConfig.showWaitUpCount
            swShowBookshelfFastScroller.isChecked = AppConfig.showBookshelfFastScroller
            spacing.progress = AppConfig.bookshelfMargin

            fun updatePreview() {
                spacingValue.text = spacing.progress.toString()
                layoutPicker.updatePreviews(spacing.progress, selectedNameStyle, swShowUnread.isChecked)
            }
            updatePreview()

            spacing.setOnSeekBarChangeListener(object : SeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    updatePreview()
                }
            })
            swShowUnread.setOnCheckedChangeListener { _, _ -> updatePreview() }
            displayOptionsToggle.setOnClickListener {
                displayOptions.isVisible = !displayOptions.isVisible
                displayOptionsToggle.setCompoundDrawablesRelativeWithIntrinsicBounds(
                    0, 0,
                    if (displayOptions.isVisible) R.drawable.ic_expand_less else R.drawable.ic_expand_more,
                    0
                )
                if (displayOptions.isVisible) {
                    root.post { root.smoothScrollTo(0, displayOptions.bottom - root.height) }
                }
            }
            bindBookshelfChoice(sortOrder, sortOrderValue, R.string.sort, sortOptions, selectedSort) {
                selectedSort = it
            }
            bindBookshelfChoice(
                groupStyle, groupStyleValue, R.string.group_style, groupOptions, selectedGroupStyle
            ) {
                selectedGroupStyle = it
            }
            bindBookshelfChoice(bookName, bookNameValue, R.string.book_name, nameOptions, selectedNameStyle) {
                selectedNameStyle = it
                updatePreview()
            }
        }
        alert(titleResource = R.string.bookshelf_layout) {
            customView { binding.root }
            okButton {
                with(binding) {
                    var notifyMain = false
                    var recreate = false
                    if (AppConfig.bookGroupStyle != selectedGroupStyle) {
                        AppConfig.bookGroupStyle = selectedGroupStyle
                        notifyMain = true
                    }
                    if (AppConfig.showBookname != selectedNameStyle) {
                        AppConfig.showBookname = selectedNameStyle
                        recreate = true
                    }
                    if (AppConfig.bookshelfMargin != spacing.progress) {
                        AppConfig.bookshelfMargin = spacing.progress
                        recreate = true
                    }
                    if (AppConfig.showUnread != swShowUnread.isChecked) {
                        AppConfig.showUnread = swShowUnread.isChecked
                        postEvent(EventBus.BOOKSHELF_REFRESH, "")
                    }
                    if (AppConfig.showLastUpdateTime != swShowLastUpdateTime.isChecked) {
                        AppConfig.showLastUpdateTime = swShowLastUpdateTime.isChecked
                        postEvent(EventBus.BOOKSHELF_REFRESH, "")
                    }
                    if (AppConfig.showWaitUpCount != swShowWaitUpBooks.isChecked) {
                        AppConfig.showWaitUpCount = swShowWaitUpBooks.isChecked
                        activityViewModel.postUpBooksLiveData(true)
                    }
                    if (AppConfig.showBookshelfFastScroller != swShowBookshelfFastScroller.isChecked) {
                        AppConfig.showBookshelfFastScroller = swShowBookshelfFastScroller.isChecked
                        postEvent(EventBus.BOOKSHELF_REFRESH, "")
                    }
                    if (AppConfig.bookshelfSort != selectedSort) {
                        AppConfig.bookshelfSort = selectedSort
                        upSort()
                    }
                    if (AppConfig.bookshelfLayout != layoutPicker.selectedLayout) {
                        AppConfig.bookshelfLayout = layoutPicker.selectedLayout
                        if (AppConfig.bookshelfLayout < 2) {
                            activityViewModel.booksGridRecycledViewPool.clear()
                        } else {
                            activityViewModel.booksListRecycledViewPool.clear()
                        }
                        recreate = true
                    }
                    if (recreate) {
                        postEvent(EventBus.RECREATE, "")
                    } else if (notifyMain) {
                        postEvent(EventBus.NOTIFY_MAIN, false)
                    }
                }
            }
            cancelButton()
        }
    }

    private fun bindBookshelfChoice(
        row: View,
        value: TextView,
        @StringRes title: Int,
        options: Array<String>,
        initial: Int,
        onSelected: (Int) -> Unit
    ) {
        var selected = initial
        value.text = options[selected]
        row.setOnClickListener {
            alert(titleResource = title) {
                singleChoiceItems(options, selected) { dialog, index ->
                    selected = index
                    value.text = options[index]
                    onSelected(index)
                    dialog.dismiss()
                }
            }
        }
    }

    private fun importBookshelfAlert(groupId: Long) {
        alert(titleResource = R.string.import_bookshelf) {
            val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                editView.hint = "url/json"
            }
            customView { alertBinding.root }
            okButton {
                alertBinding.editView.text?.toString()?.let {
                    viewModel.importBookshelf(it, groupId)
                }
            }
            cancelButton()
            neutralButton(R.string.select_file) {
                importBookshelf.launch {
                    mode = HandleFileContract.FILE
                    allowExtensions = arrayOf("txt", "json")
                }
            }
        }
    }

}
