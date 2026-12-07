package app.nicegram

import android.app.Activity
import android.widget.LinearLayout
import com.appvillis.core_domain.usecase.chatexport.ExportChatUseCase
import com.appvillis.feature_chat_export.api.ChatExportEntryPoint
import dagger.hilt.EntryPoints
import kotlinx.coroutines.launch
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.messenger.SavedMessagesController
import org.telegram.ui.ActionBar.ActionBarMenuSubItem
import org.telegram.ui.ActionBar.ActionBarPopupWindow
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.LayoutHelper
import timber.log.Timber
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import com.appvillis.feature_chat_export.R as ChatExportR

object ChatExportHelper {

    private val WEEK = 7.days
    private val MONTH = 31.days
    private const val MENU_MIN_WIDTH = 160

    @JvmStatic
    fun buttonTitle(activity: Activity): String = activity.getString(ChatExportR.string.NgChatExport_ExportBtn)

    @JvmStatic
    fun createSubmenu(
        activity: Activity,
        resourcesProvider: Theme.ResourcesProvider?,
        dialogId: Long,
        onBack: Runnable,
        onOptionSelected: Runnable,
    ): LinearLayout {
        val layout = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val backItem = ActionBarMenuSubItem(activity, true, false, resourcesProvider).apply {
            setTextAndIcon(LocaleController.getString(R.string.Back), R.drawable.ic_ab_back)
            setMinimumWidth(MENU_MIN_WIDTH)
            setOnClickListener { onBack.run() }
        }
        layout.addView(backItem)
        val gap = ActionBarPopupWindow.GapView(activity, resourcesProvider, Theme.key_actionBarDefaultSubmenuSeparator)
        gap.setTag(R.id.fit_width_tag, 1)
        layout.addView(gap, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 8))
        val options = options(activity)
        options.forEachIndexed { index, (title, lookback) ->
            val item = ActionBarMenuSubItem(activity, false, index == options.lastIndex, resourcesProvider).apply {
                setText(title)
                setMinimumWidth(MENU_MIN_WIDTH)
                setOnClickListener {
                    onOptionSelected.run()
                    export(activity, dialogId, lookback)
                }
            }
            layout.addView(item)
        }
        return layout
    }

    private fun options(activity: Activity): List<Pair<String, Duration>> {
        val resources = activity.resources
        return listOf(
            resources.getQuantityString(ChatExportR.plurals.NgChatExport_AllHistory, 6, 6) to MONTH * 6,
            resources.getQuantityString(ChatExportR.plurals.NgChatExport_LastMonths, 3, 3) to MONTH * 3,
            resources.getQuantityString(ChatExportR.plurals.NgChatExport_LastMonths, 1, 1) to MONTH,
            resources.getQuantityString(ChatExportR.plurals.NgChatExport_LastWeeks, 2, 2) to WEEK * 2,
            resources.getQuantityString(ChatExportR.plurals.NgChatExport_LastWeeks, 1, 1) to WEEK,
        )
    }

    private fun export(activity: Activity, dialogId: Long, lookback: Duration) {
        val entryPoint = EntryPoints.get(ApplicationLoader.applicationContext, ChatExportEntryPoint::class.java)
        val successText = activity.getString(ChatExportR.string.NgChatExport_ExportedToast)
        val errorText = LocaleController.getString(R.string.UnknownError)
        val progress = AlertDialog(activity, AlertDialog.ALERT_TYPE_SPINNER)
        val job = entryPoint.appScope().launch {
            val exported = try {
                entryPoint.exportChatUseCase()(ExportChatUseCase.Param(dialogId, lookback))
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e)
                false
            }
            AndroidUtilities.runOnUIThread {
                progress.dismiss()
                if (exported) showExported(successText) else showError(errorText)
            }
        }
        progress.setCanCancel(true)
        progress.setOnCancelListener { job.cancel() }
        progress.show()
    }

    private fun showExported(text: String) {
        val message = AndroidUtilities.replaceSingleTag(text, -1, AndroidUtilities.REPLACING_TAG_TYPE_LINKBOLD) {
            SavedMessagesController.openSavedMessages()
        }
        BulletinFactory.global().createSimpleBulletin(R.raw.saved_messages, message).show()
    }

    private fun showError(text: String) {
        BulletinFactory.global().createErrorBulletin(text).show()
    }
}
