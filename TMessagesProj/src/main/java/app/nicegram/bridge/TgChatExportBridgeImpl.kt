package app.nicegram.bridge

import com.appvillis.core_domain.bridge.TgChatExportBridge
import com.appvillis.core_domain.entry.chatexport.TgHistoryMediaType
import com.appvillis.core_domain.entry.chatexport.TgHistoryMessageEntry
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ChatObject
import org.telegram.messenger.ContactsController
import org.telegram.messenger.MessageObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.SendMessagesHelper
import org.telegram.messenger.UserConfig
import org.telegram.messenger.UserObject
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.TLRPC
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration.Companion.seconds

class TgChatExportBridgeImpl @Inject constructor() : TgChatExportBridge {

    override suspend fun loadHistoryPage(dialogId: Long, offsetId: Int, limit: Int): List<TgHistoryMessageEntry> {
        val account = UserConfig.selectedAccount
        val response = withTimeoutOrNull(PAGE_TIMEOUT) { requestHistory(account, dialogId, offsetId, limit) }
            ?: error("History page request timed out")
        val messagesController = MessagesController.getInstance(account)
        messagesController.putUsers(response.users, false)
        messagesController.putChats(response.chats, false)
        val selfId = UserConfig.getInstance(account).clientUserId
        return response.messages.map { it.toEntry(messagesController, selfId) }
    }

    override fun peerDisplayName(dialogId: Long): String =
        peerOf(MessagesController.getInstance(UserConfig.selectedAccount), dialogId)?.second.orEmpty()

    override suspend fun sendFileToSavedMessages(path: String, mimeType: String) {
        val account = UserConfig.selectedAccount
        suspendCancellableCoroutine { cont ->
            AndroidUtilities.runOnUIThread {
                SendMessagesHelper.prepareSendingDocument(
                    AccountInstance.getInstance(account),
                    path,
                    path,
                    null,
                    null,
                    mimeType,
                    UserConfig.getInstance(account).clientUserId,
                    null,
                    null,
                    null,
                    null,
                    null,
                    true,
                    0,
                    null,
                    null,
                    false,
                )
                if (cont.isActive) cont.resume(Unit)
            }
        }
    }

    private suspend fun requestHistory(
        account: Int,
        dialogId: Long,
        offsetId: Int,
        limit: Int,
    ): TLRPC.messages_Messages = suspendCancellableCoroutine { cont ->
        val connectionsManager = ConnectionsManager.getInstance(account)
        val req = TLRPC.TL_messages_getHistory().apply {
            peer = MessagesController.getInstance(account).getInputPeer(dialogId)
            offset_id = offsetId
            this.limit = limit
        }
        val token = connectionsManager.sendRequest(req) { response, error ->
            if (!cont.isActive) return@sendRequest
            if (response is TLRPC.messages_Messages) {
                cont.resume(response)
            } else {
                cont.resumeWithException(IllegalStateException(error?.text ?: "History request failed"))
            }
        }
        cont.invokeOnCancellation { connectionsManager.cancelRequest(token, true) }
    }

    private fun TLRPC.Message.toEntry(messagesController: MessagesController, selfId: Long): TgHistoryMessageEntry {
        val authorId = when {
            from_id != null -> MessageObject.getPeerId(from_id)
            out -> selfId
            else -> MessageObject.getPeerId(peer_id)
        }
        val author = peerOf(messagesController, authorId)
        val forwardAuthor = fwd_from?.from_id?.let { peerOf(messagesController, MessageObject.getPeerId(it)) }
        return TgHistoryMessageEntry(
            id = id,
            timestamp = date.toLong(),
            authorUsername = author?.first,
            authorName = author?.second,
            text = message.orEmpty(),
            replyToId = reply_to?.reply_to_msg_id?.takeIf { it != 0 },
            forwardedFromUsername = forwardAuthor?.first,
            forwardedFromName = forwardAuthor?.second,
            media = listOfNotNull(media?.toMediaType()),
        )
    }

    private fun peerOf(messagesController: MessagesController, peerId: Long): Pair<String?, String>? =
        if (peerId > 0) {
            messagesController.getUser(peerId)?.let { user ->
                val name = if (UserObject.isDeleted(user)) {
                    UserObject.getUserName(user)
                } else {
                    ContactsController.formatName(user.first_name, user.last_name)
                }
                UserObject.getPublicUsername(user) to name
            }
        } else if (peerId < 0) {
            messagesController.getChat(-peerId)?.let { chat -> ChatObject.getPublicUsername(chat) to chat.title.orEmpty() }
        } else {
            null
        }

    private fun TLRPC.MessageMedia.toMediaType(): TgHistoryMediaType? = when (this) {
        is TLRPC.TL_messageMediaPhoto -> TgHistoryMediaType.IMAGE.takeIf { photo != null }
        is TLRPC.TL_messageMediaDocument -> document?.let { document ->
            if (document.attributes.any { it is TLRPC.TL_documentAttributeVideo }) {
                TgHistoryMediaType.VIDEO
            } else {
                TgHistoryMediaType.FILE
            }
        }
        else -> null
    }

    private companion object {
        val PAGE_TIMEOUT = 5.seconds
    }
}
