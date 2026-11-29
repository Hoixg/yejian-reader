package io.legado.app.ui.rss.subscription

import android.content.DialogInterface
import android.net.Uri
import android.os.Bundle
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.legado.app.R
import io.legado.app.base.BaseActivity
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.RuleSub
import io.legado.app.databinding.ActivityRuleSubBinding
import io.legado.app.databinding.DialogRuleSubEditBinding
import io.legado.app.lib.dialogs.alert
import io.legado.app.ui.association.ImportBookSourceDialog
import io.legado.app.ui.association.ImportReplaceRuleDialog
import io.legado.app.ui.association.ImportRssSourceDialog
import io.legado.app.ui.widget.recycler.ItemTouchCallback
import io.legado.app.utils.applyNavigationBarPadding
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.viewbindingdelegate.viewBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 规则订阅界面
 */
class RuleSubActivity : BaseActivity<ActivityRuleSubBinding>(),
    RuleSubAdapter.Callback {

    override val binding by viewBinding(ActivityRuleSubBinding::inflate)
    private val adapter by lazy { RuleSubAdapter(this, this) }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        initView()
        initData()
    }

    private fun initView() {
        binding.addSubscription.setOnClickListener { showSubscriptionEditor() }
        binding.recyclerView.adapter = adapter
        binding.recyclerView.applyNavigationBarPadding()
        val itemTouchCallback = ItemTouchCallback(adapter)
        itemTouchCallback.isCanDrag = true
        ItemTouchHelper(itemTouchCallback).attachToRecyclerView(binding.recyclerView)
    }

    private fun initData() {
        lifecycleScope.launch {
            appDb.ruleSubDao.flowAll().catch {
                AppLog.put("规则订阅界面获取数据失败\n${it.localizedMessage}", it)
            }.flowOn(IO).conflate().collect {
                binding.tvEmptyMsg.isGone = it.isNotEmpty()
                adapter.setItems(it)
            }
        }
    }

    override fun openSubscription(ruleSub: RuleSub) {
        when (ruleSub.type) {
            0 -> showDialogFragment(
                ImportBookSourceDialog(ruleSub.url)
            )
            1 -> showDialogFragment(
                ImportRssSourceDialog(ruleSub.url)
            )
            2 -> showDialogFragment(
                ImportReplaceRuleDialog(ruleSub.url)
            )
        }
    }

    override fun editSubscription(ruleSub: RuleSub) {
        showSubscriptionEditor(ruleSub)
    }

    private fun showSubscriptionEditor(original: RuleSub? = null) {
        val draft = original?.copy() ?: RuleSub()
        val form = DialogRuleSubEditBinding.inflate(layoutInflater)
        with(form) {
            spType.setSelection(draft.type.takeIf { it in 0 until spType.count } ?: 0)
            etName.setText(draft.name)
            etUrl.setText(draft.url)
            autoUpdate.isChecked = draft.autoUpdate
            silentUpdate.isChecked = draft.silentUpdate
            etUpdateInterval.setText(draft.updateInterval.takeIf { it > 0 }?.toString() ?: "24")
            updateSchedule.isVisible = draft.autoUpdate
            autoUpdate.setOnCheckedChangeListener { _, enabled -> updateSchedule.isVisible = enabled }
            toggleUpdateOptions.setOnClickListener {
                updateOptions.isVisible = !updateOptions.isVisible
                toggleUpdateOptions.setIconResource(
                    if (updateOptions.isVisible) R.drawable.ic_expand_less else R.drawable.ic_expand_more
                )
            }
        }

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(if (original == null) R.string.yejian_add_rule_subscription else R.string.edit)
            .setView(form.root)
            .setPositiveButton(if (original == null) R.string.yejian_save_and_import else R.string.ok, null)
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.setOnShowListener {
            val save = dialog.getButton(DialogInterface.BUTTON_POSITIVE)
            save.setOnClickListener {
                val url = form.etUrl.text.toString().trim()
                form.tilUrl.error = null
                form.tilUpdateInterval.error = null
                if (url.isEmpty()) {
                    form.tilUrl.error = getString(R.string.null_url)
                    form.etUrl.requestFocus()
                    return@setOnClickListener
                }

                val auto = form.autoUpdate.isChecked
                val interval = form.etUpdateInterval.text.toString().toIntOrNull()
                if (auto && (interval == null || interval < 1)) {
                    form.updateOptions.isVisible = true
                    form.toggleUpdateOptions.setIconResource(R.drawable.ic_expand_less)
                    form.tilUpdateInterval.error = getString(R.string.yejian_subscription_interval_error)
                    form.etUpdateInterval.requestFocus()
                    return@setOnClickListener
                }

                draft.url = url
                draft.name = form.etName.text.toString().trim().ifEmpty {
                    Uri.parse(url).host ?: getString(R.string.rule_subscription)
                }
                draft.type = form.spType.selectedItemPosition
                draft.autoUpdate = auto
                draft.silentUpdate = auto && form.silentUpdate.isChecked
                draft.updateInterval = if (auto) interval ?: 0 else 0

                save.isEnabled = false
                lifecycleScope.launch {
                    try {
                        val conflict = withContext(IO) { saveSubscription(draft, original == null) }
                        if (!dialog.isShowing) return@launch
                        if (conflict != null) {
                            form.tilUrl.error = "${getString(R.string.url_already)} (${conflict.name})"
                            form.etUrl.requestFocus()
                            return@launch
                        }
                        dialog.dismiss()
                        if (original == null) openSubscription(draft)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        AppLog.put(getString(R.string.yejian_subscription_save_error), error)
                        toastOnUi(R.string.yejian_subscription_save_error)
                    } finally {
                        save.isEnabled = true
                    }
                }
            }
        }
        dialog.show()
    }

    private fun saveSubscription(draft: RuleSub, isNew: Boolean): RuleSub? =
        appDb.runInTransaction<RuleSub?> {
            val dao = appDb.ruleSubDao
            val conflict = dao.findByUrl(draft.url)?.takeUnless { it.id == draft.id }
            if (conflict == null) {
                if (isNew) draft.customOrder = dao.maxOrder + 1
                dao.insert(draft)
            }
            conflict
        }

    override fun delSubscription(ruleSub: RuleSub) {
        alert(R.string.delete) {
            setMessage(ruleSub.name.ifBlank { ruleSub.url })
            noButton()
            yesButton {
                lifecycleScope.launch(IO) { appDb.ruleSubDao.delete(ruleSub) }
            }
        }
    }

    override fun updateSourceSub(vararg ruleSub: RuleSub) {
        lifecycleScope.launch(IO) {
            appDb.ruleSubDao.update(*ruleSub)
        }
    }

    override fun upOrder() {
        lifecycleScope.launch(IO) {
            val sourceSubs = appDb.ruleSubDao.all
            for ((index: Int, ruleSub: RuleSub) in sourceSubs.withIndex()) {
                ruleSub.customOrder = index + 1
            }
            appDb.ruleSubDao.update(*sourceSubs.toTypedArray())
        }
    }

}