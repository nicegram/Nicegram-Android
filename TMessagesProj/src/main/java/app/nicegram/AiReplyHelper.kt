package app.nicegram

import android.app.Activity
import com.appvillis.assistant_core.navigation.telegram.ResultCallback
import com.appvillis.core_analytics.AnalyticsHelper
import com.appvillis.core_analytics.AnalyticsTrackEvent
import com.appvillis.core_domain.usecase.call
import com.appvillis.core_navigation.AiReplyRoute
import com.appvillis.core_navigation.args.AiReplyArgs
import com.appvillis.core_navigation.args.AiReplyMessageArgs
import com.appvillis.core_navigation.args.AiReplyResult
import com.appvillis.feature_ai_reply.api.AiReplyEntryPoint
import dagger.hilt.EntryPoints
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.MessageObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.UserObject
import org.telegram.tgnet.TLRPC
import timber.log.Timber

object AiReplyHelper {

    private const val CONTEXT_MESSAGES_LIMIT = 8
    private const val EVENT_TAPPED = "ai_reply_tapped"

    private fun entryPoint(): AiReplyEntryPoint =
        EntryPoints.get(ApplicationLoader.applicationContext, AiReplyEntryPoint::class.java)

    @JvmStatic
    fun isEnabled(): Boolean = try {
        entryPoint().isAiReplyEnabledUseCase().call()
    } catch (e: Exception) {
        Timber.e(e)
        false
    }

    @JvmStatic
    fun canShowButton(replyingMessage: MessageObject?): Boolean =
        replyingMessage != null && !replyingMessage.isOut && !replyingMessage.isSponsored && isEnabled()

    @JvmStatic
    fun canShowMenuItem(message: MessageObject?, isSingleMessage: Boolean, canSendMessages: Boolean): Boolean =
        message != null &&
            isSingleMessage &&
            canSendMessages &&
            !message.isOut &&
            !message.isSponsored &&
            message.getId() > 0 &&
            message.textForAi().isNotBlank() &&
            isEnabled()

    @JvmStatic
    fun shouldShowTooltip(): Boolean = try {
        entryPoint().shouldShowAiReplyTooltipUseCase().call()
    } catch (e: Exception) {
        Timber.e(e)
        false
    }

    @JvmStatic
    fun setTooltipShown() {
        entryPoint().setAiReplyTooltipShownUseCase().call()
    }

    @JvmStatic
    fun open(
        activity: Activity?,
        currentAccount: Int,
        target: MessageObject,
        loadedMessages: List<MessageObject>?,
        draftText: CharSequence?,
        onReply: ResultCallback<String>,
    ) {
        if (activity == null) return
        AnalyticsHelper.logEvent(activity, AnalyticsTrackEvent(EVENT_TAPPED))
        val args = AiReplyArgs(
            dialogId = target.dialogId,
            targetMessage = target.toArgs(),
            contextMessages = contextMessages(target, loadedMessages.orEmpty()),
            draftText = draftText?.toString()?.takeIf { it.isNotBlank() },
            replyAuthorName = authorName(currentAccount, target),
        )
        val entryPoint = entryPoint()
        if (entryPoint.isAiReplyPreviewSeenUseCase().call()) {
            openEditor(activity, args, onReply)
        } else {
            entryPoint.setAiReplyPreviewSeenUseCase().call()
            NgNavigation.openForResult(
                activity,
                AiReplyRoute.Preview(),
                AiReplyResult::class.java,
                { result ->
                    if (result is AiReplyResult.Start) {
                        NgNavigation.afterPopupClosed(activity) { openEditor(activity, args, onReply) }
                    }
                },
            )
        }
    }

    private fun openEditor(activity: Activity, args: AiReplyArgs, onReply: ResultCallback<String>) {
        NgNavigation.openForResult(
            activity,
            AiReplyRoute.Editor(args),
            AiReplyResult::class.java,
            { result ->
                if (result is AiReplyResult.Reply) onReply.onResult(result.text)
            },
        )
    }

    private fun contextMessages(target: MessageObject, loaded: List<MessageObject>): List<AiReplyMessageArgs> =
        loaded.asSequence()
            .filter { it.dialogId == target.dialogId && it.getId() > 0 && it.getId() < target.getId() }
            .filterNot { it.isDateObject || it.isSponsored || it.isServiceMessage() }
            .filter { it.textForAi().isNotBlank() }
            .distinctBy { it.getId() }
            .sortedByDescending { it.getId() }
            .take(CONTEXT_MESSAGES_LIMIT)
            .sortedBy { it.getId() }
            .map { it.toArgs() }
            .toList()

    private fun MessageObject.toArgs() = AiReplyMessageArgs(
        id = getId(),
        replyToId = replyMsgId.takeIf { it != 0 },
        isOut = isOut,
        text = textForAi(),
    )

    private fun MessageObject.textForAi(): String =
        messageOwner?.message?.takeIf { it.isNotBlank() } ?: ""

    private fun MessageObject.isServiceMessage(): Boolean {
        val owner = messageOwner ?: return true
        return owner is TLRPC.TL_messageService ||
            owner.action != null && owner.action !is TLRPC.TL_messageActionEmpty
    }

    private fun authorName(currentAccount: Int, message: MessageObject): String {
        val controller = MessagesController.getInstance(currentAccount)
        val fromId = message.fromChatId
        return when {
            fromId > 0 -> controller.getUser(fromId)?.let { UserObject.getUserName(it) }
            fromId < 0 -> controller.getChat(-fromId)?.title
            else -> null
        }.orEmpty()
    }
}
