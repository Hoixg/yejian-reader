package io.legado.app.ui.book.read.config

import android.content.DialogInterface
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.github.liuyueyi.quick.transfer.constants.TransType
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.base.adapter.ItemViewHolder
import io.legado.app.base.adapter.RecyclerAdapter
import io.legado.app.constant.EventBus
import io.legado.app.databinding.DialogReadBookStyleBinding
import io.legado.app.databinding.ItemReadStyleBinding
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.theme.accentColor
import io.legado.app.lib.theme.bottomBackground
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.font.FontSelectDialog
import io.legado.app.utils.ChineseUtils
import io.legado.app.utils.dpToPx
import io.legado.app.utils.postEvent
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.viewbindingdelegate.viewBinding

class ReadStyleDialog : BaseDialogFragment(R.layout.dialog_read_book_style),
    FontSelectDialog.CallBack {

    private val binding by viewBinding(DialogReadBookStyleBinding::bind)
    private val callBack get() = activity as? ReadBookActivity
    private lateinit var styleAdapter: StyleAdapter
    private val pageTurnModes by lazy {
        arrayOf(
            getString(R.string.page_anim_cover),
            getString(R.string.page_anim_slide),
            getString(R.string.page_anim_simulation),
            getString(R.string.page_anim_scroll),
            getString(R.string.page_anim_none)
        )
    }
    private val fontWeights by lazy { resources.getStringArray(R.array.text_font_weight) }
    private val indents by lazy { resources.getStringArray(R.array.indent) }
    private val lineSpacingRange = ReadBookConfig.MIN_LINE_SPACING..20

    override fun onStart() {
        super.onStart()
        dialog?.window?.run {
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setBackgroundDrawableResource(android.R.color.transparent)
            decorView.setPadding(0, 0, 0, 0)
            val attr = attributes
            attr.dimAmount = 0.0f
            attr.gravity = Gravity.BOTTOM
            attributes = attr
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) = binding.run {
        (activity as ReadBookActivity).bottomDialog++
        initReaderSettingsHeader(panelHeader, R.string.reader_settings)
        settingsTabs.addOnButtonCheckedListener { _, checkedId, checked ->
            if (checked) showTab(checkedId)
        }
        showTab(settingsTabs.checkedButtonId)
        initView()
        shareLayout.isChecked = ReadBookConfig.shareLayout
        upView()
        styleAdapter.setItems(ReadBookConfig.configList)
        initViewEvent()
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        ReadBookConfig.save()
        (activity as ReadBookActivity).bottomDialog--
    }

    private fun initView() = binding.run {
        rootView.background = GradientDrawable().apply {
            setColor(requireContext().bottomBackground)
            val radius = 26f.dpToPx()
            cornerRadii = floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
        }
        rootView.clipToOutline = true
        letterSpacing.valueFormat = { ((it - 50) / 100f).toString() }
        paragraphSpacing.valueFormat = { (it / 10f).toString() }
        styleAdapter = StyleAdapter()
        styleAdapter.addFooterView { parent ->
            ItemReadStyleBinding.inflate(layoutInflater, parent, false).apply {
                name.setText(R.string.reader_add_colors)
                name.setTextColor(requireContext().accentColor)
                preview.setImageResource(R.drawable.ic_add)
                preview.imageTintList = ColorStateList.valueOf(requireContext().accentColor)
                preview.scaleType = ImageView.ScaleType.CENTER
                preview.setPadding(0, 0, 0, 16.dpToPx())
                root.setOnClickListener {
                    ReadBookConfig.configList.add(ReadBookConfig.Config())
                    showBgTextConfig(ReadBookConfig.configList.lastIndex)
                }
            }
        }
        rvStyle.adapter = styleAdapter
        if (ReadBookConfig.styleSelect in ReadBookConfig.configList.indices) {
            rvStyle.scrollToPosition(ReadBookConfig.styleSelect)
        }
    }

    private fun initViewEvent() = binding.run {
        toggleTypeDetails.setOnClickListener {
            typeDetails.isVisible = !typeDetails.isVisible
            toggleTypeDetails.setIconResource(
                if (typeDetails.isVisible) R.drawable.ic_expand_less else R.drawable.ic_expand_more
            )
        }
        editPalette.setOnClickListener {
            showBgTextConfig(ReadBookConfig.styleSelect.coerceAtLeast(0))
        }
        pageTurn.setOnClickListener {
            choose(R.string.reader_page_turn, pageTurnModes, ReadBook.pageAnim()) { index ->
                ReadBook.book?.setPageAnim(-1)
                ReadBookConfig.pageAnim = index
                pageTurnValue.text = pageTurnModes[index]
                callBack?.upPageAnim()
                ReadBook.loadContent(false)
            }
        }
        textSizeDecrease.setOnClickListener { changeTextSize(-1) }
        textSizeIncrease.setOnClickListener { changeTextSize(1) }
        lineSpacingDecrease.setOnClickListener { changeLineSpacing(-1) }
        lineSpacingIncrease.setOnClickListener { changeLineSpacing(1) }
        textFont.setOnClickListener { showDialogFragment<FontSelectDialog>() }
        fontWeight.setOnClickListener {
            choose(R.string.reader_font_weight, fontWeights, ReadBookConfig.textBold) { index ->
                ReadBookConfig.textBold = index
                fontWeightValue.text = fontWeights[index]
                postEvent(EventBus.UP_CONFIG, arrayListOf(8, 9, 6))
            }
        }
        chineseConverter.setOnClickListener {
            choose(
                R.string.chinese_converter, resources.getStringArray(R.array.chinese_mode),
                AppConfig.chineseConverterType
            ) { index ->
                AppConfig.chineseConverterType = index
                ChineseUtils.unLoad(*TransType.entries.toTypedArray())
                postEvent(EventBus.UP_CONFIG, arrayListOf(5))
            }
        }
        textIndent.setOnClickListener {
            choose(R.string.text_indent, indents, ReadBookConfig.paragraphIndent.length) { index ->
                ReadBookConfig.paragraphIndent = "　".repeat(index)
                textIndentValue.text = indents[index]
                postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
            }
        }
        padding.setOnClickListener {
            dismissAllowingStateLoss()
            callBack?.showPaddingConfig()
        }
        pageInformation.setOnClickListener {
            TipConfigDialog().show(childFragmentManager, "tipConfigDialog")
        }
        shareLayout.setOnCheckedChangeListener { _, checked ->
            val previousMode = ReadBook.pageAnim()
            ReadBookConfig.shareLayout = checked
            upView()
            updateReadingStyle(previousMode)
        }
        letterSpacing.onChanged = {
            ReadBookConfig.letterSpacing = (it - 50) / 100f
            postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
        }
        paragraphSpacing.onChanged = {
            ReadBookConfig.paragraphSpacing = it
            postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
        }
    }

    private fun showTab(checkedId: Int) = binding.run {
        typePanel.isVisible = checkedId == R.id.tab_type
        colorsPanel.isVisible = checkedId == R.id.tab_colors
        pagePanel.isVisible = checkedId == R.id.tab_page
        panelScroll.scrollTo(0, 0)
    }

    private fun choose(title: Int, items: Array<String>, selection: Int, onSelect: (Int) -> Unit) {
        requireContext().alert(titleResource = title) {
            singleChoiceItems(items, selection) { dialog, index ->
                dialog.dismiss()
                onSelect(index)
            }
        }
    }

    private fun changeTextSize(step: Int) {
        ReadBookConfig.textSize = (ReadBookConfig.textSize.coerceIn(5, 50) + step).coerceIn(5, 50)
        updateSteppers()
        postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
    }

    private fun changeLineSpacing(step: Int) {
        ReadBookConfig.lineSpacingExtra =
            (ReadBookConfig.lineSpacingExtra.coerceIn(lineSpacingRange) + step).coerceIn(lineSpacingRange)
        updateSteppers()
        postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
    }

    private fun updateSteppers() = binding.run {
        val size = ReadBookConfig.textSize
        val spacing = ReadBookConfig.lineSpacingExtra
        textSizeValue.text = size.toString()
        lineSpacingValue.text = ((spacing - lineSpacingRange.first) / lineSpacingRange.first.toFloat()).toString()
        textSizeDecrease.setStepEnabled(size > 5)
        textSizeIncrease.setStepEnabled(size < 50)
        lineSpacingDecrease.setStepEnabled(spacing > lineSpacingRange.first)
        lineSpacingIncrease.setStepEnabled(spacing < lineSpacingRange.last)
    }

    private fun TextView.setStepEnabled(enabled: Boolean) {
        isEnabled = enabled
        alpha = if (enabled) 1f else 0.35f
    }

    private fun changeBgTextConfig(index: Int) {
        val oldIndex = ReadBookConfig.styleSelect
        if (index == oldIndex) return
        val previousMode = ReadBook.pageAnim()
        ReadBookConfig.styleSelect = index
        upView()
        if (oldIndex >= 0 && oldIndex < styleAdapter.itemCount) {
            styleAdapter.notifyItemChanged(oldIndex)
        }
        if (index < styleAdapter.itemCount) {
            styleAdapter.notifyItemChanged(index)
        }
        updateReadingStyle(previousMode)
        if (AppConfig.readBarStyleFollowPage) {
            postEvent(EventBus.UPDATE_READ_ACTION_BAR, true)
        }
    }

    private fun updateReadingStyle(previousMode: Int) {
        if (ReadBook.pageAnim() != previousMode) {
            callBack?.upPageAnim()
        }
        postEvent(EventBus.UP_CONFIG, arrayListOf(1, 2, 5))
    }

    private fun showBgTextConfig(index: Int) {
        changeBgTextConfig(index)
        dismissAllowingStateLoss()
        callBack?.showBgTextConfig()
    }

    private fun upView() = binding.run {
        updateSteppers()
        pageTurnValue.text = pageTurnModes.getOrNull(ReadBook.pageAnim()).orEmpty()
        fontWeightValue.text = fontWeights.getOrNull(ReadBookConfig.textBold).orEmpty()
        textIndentValue.text = indents.getOrNull(ReadBookConfig.paragraphIndent.length).orEmpty()
        letterSpacing.progress = (ReadBookConfig.letterSpacing * 100).toInt() + 50
        paragraphSpacing.progress = ReadBookConfig.paragraphSpacing
    }

    override val curFontPath: String
        get() = ReadBookConfig.textFont

    override fun selectFont(path: String) {
        if (path != ReadBookConfig.textFont || path.isEmpty()) {
            ReadBookConfig.textFont = path
            postEvent(EventBus.UP_CONFIG, arrayListOf(2, 5))
        }
    }

    private inner class StyleAdapter :
        RecyclerAdapter<ReadBookConfig.Config, ItemReadStyleBinding>(requireContext()) {

        override fun getViewBinding(parent: ViewGroup): ItemReadStyleBinding {
            return ItemReadStyleBinding.inflate(inflater, parent, false)
        }

        override fun convert(
            holder: ItemViewHolder,
            binding: ItemReadStyleBinding,
            item: ReadBookConfig.Config,
            payloads: MutableList<Any>
        ) = binding.run {
            val selected = ReadBookConfig.styleSelect == holder.layoutPosition
            root.isSelected = selected
            val border = if (selected) context.accentColor else ContextCompat.getColor(context, R.color.divider)
            (root.background.mutate() as GradientDrawable).setStroke(
                (if (selected) 2 else 1).dpToPx(), border
            )
            indicator.isVisible = selected
            name.text = item.name.ifBlank { context.getString(R.string.text) }
            name.setTextColor(item.curTextColor())
            preview.setImageDrawable(item.curBgDrawable(104, 64))
        }

        override fun registerListener(holder: ItemViewHolder, binding: ItemReadStyleBinding) {
            binding.root.setOnClickListener {
                val position = holder.bindingAdapterPosition
                if (position in ReadBookConfig.configList.indices) changeBgTextConfig(position)
            }
            binding.root.setOnLongClickListener {
                val position = holder.bindingAdapterPosition
                if (position !in ReadBookConfig.configList.indices) return@setOnLongClickListener false
                showBgTextConfig(position)
                true
            }
        }
    }
}
