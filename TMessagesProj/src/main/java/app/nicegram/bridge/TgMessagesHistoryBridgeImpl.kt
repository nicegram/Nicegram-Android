package app.nicegram.bridge

import com.appvillis.core_domain.bridge.TgMessagesHistoryBridge
import com.appvillis.core_domain.entry.archetype.UserMessageEntry
import com.appvillis.core_domain.entry.archetype.UserMessagesDialogEntry
import com.appvillis.core_domain.entry.archetype.UserMessagesDialogType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.telegram.messenger.ContactsController
import org.telegram.messenger.MessageObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import timber.log.Timber
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class TgMessagesHistoryBridgeImpl @Inject constructor() : TgMessagesHistoryBridge {

    override suspend fun fetchOwnMessages(period: Duration): List<UserMessagesDialogEntry> {
        val account = UserConfig.selectedAccount
        val connectionsManager = ConnectionsManager.getInstance(account)
        val minDate = connectionsManager.currentTime - period.inWholeSeconds.toInt()
        val contactIds = fetchContactIds(account, connectionsManager)
        val dialogs = fetchDialogs(connectionsManager, contactIds)
        var skippedDialogs = 0
        var firstSkipError: String? = null
        val result = dialogs.mapNotNull { (inputPeer, dialog) ->
            val messages = try {
                fetchDialogOwnMessages(connectionsManager, inputPeer, minDate)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Skipping dialog after a failed messages search")
                skippedDialogs++
                if (firstSkipError == null) firstSkipError = e.message
                return@mapNotNull null
            }
            delay(REQUEST_INTERVAL)
            dialog.copy(messages = messages).takeIf { messages.isNotEmpty() }
        }
        Timber.d(
            "Own messages history: dialogs fetched %d, skipped %d (first error: %s), with own messages %d, own messages %d",
            dialogs.size,
            skippedDialogs,
            firstSkipError,
            result.size,
            result.sumOf { it.messages.size },
        )
        return result
    }

    private suspend fun fetchContactIds(account: Int, connectionsManager: ConnectionsManager): Set<Long> {
        val contactsController = ContactsController.getInstance(account)
        if (contactsController.contactsLoaded) return contactsController.contactsDict.keys.toSet()
        val response = request(connectionsManager, TLRPC.TL_contacts_getContacts()) as? TLRPC.contacts_Contacts
            ?: error("Unexpected contacts response")
        return response.contacts.map { it.user_id }.toSet()
    }

    private suspend fun fetchDialogs(
        connectionsManager: ConnectionsManager,
        contactIds: Set<Long>,
    ): List<Pair<TLRPC.InputPeer, UserMessagesDialogEntry>> {
        val result = LinkedHashMap<Long, Pair<TLRPC.InputPeer, UserMessagesDialogEntry>>()
        var offsetDate = 0
        var offsetId = 0
        var offsetPeer: TLRPC.InputPeer = TLRPC.TL_inputPeerEmpty()
        while (true) {
            val dialogsRequest = TLRPC.TL_messages_getDialogs().apply {
                flags = flags or FOLDER_ID_FLAG
                folder_id = MAIN_FOLDER_ID
                offset_date = offsetDate
                offset_id = offsetId
                offset_peer = offsetPeer
                limit = PAGE_SIZE
                hash = 0
            }
            val response = request(connectionsManager, dialogsRequest) as? TLRPC.messages_Dialogs
                ?: error("Unexpected dialogs response")
            if (response is TLRPC.TL_messages_dialogsNotModified) break
            val users = response.users.associateBy { it.id }
            val chats = response.chats.associateBy { it.id }
            val sizeBefore = result.size
            response.dialogs.forEach { dialog ->
                val peerId = MessageObject.getPeerId(dialog.peer)
                if (peerId in result) return@forEach
                dialogEntry(peerId, users, chats, contactIds)?.let { result[peerId] = it }
            }
            if (response is TLRPC.TL_messages_dialogs || response.dialogs.size < PAGE_SIZE) break
            val lastDialog = response.dialogs.last()
            val lastPeerId = MessageObject.getPeerId(lastDialog.peer)
            val lastMessage = response.messages.firstOrNull {
                it.id == lastDialog.top_message && MessageObject.getPeerId(it.peer_id) == lastPeerId
            }
            val lastInputPeer = inputPeer(lastPeerId, users, chats)
            if (lastMessage == null || lastInputPeer == null || result.size == sizeBefore) break
            offsetDate = lastMessage.date
            offsetId = lastDialog.top_message
            offsetPeer = lastInputPeer
            delay(REQUEST_INTERVAL)
        }
        return result.values.toList()
    }

    private fun dialogEntry(
        peerId: Long,
        users: Map<Long, TLRPC.User>,
        chats: Map<Long, TLRPC.Chat>,
        contactIds: Set<Long>,
    ): Pair<TLRPC.InputPeer, UserMessagesDialogEntry>? =
        if (peerId > 0) {
            users[peerId]?.takeIf { !it.bot }?.let { user ->
                val name = listOfNotNull(user.first_name, user.last_name).filter { it.isNotEmpty() }.joinToString(" ")
                val type = if (user.id in contactIds) UserMessagesDialogType.CONTACT else UserMessagesDialogType.USER
                MessagesController.getInputPeer(user) to UserMessagesDialogEntry(name, type, emptyList())
            }
        } else {
            chats[-peerId]?.let { chat ->
                MessagesController.getInputPeer(chat) to UserMessagesDialogEntry(chat.title, UserMessagesDialogType.GROUP, emptyList())
            }
        }

    private fun inputPeer(peerId: Long, users: Map<Long, TLRPC.User>, chats: Map<Long, TLRPC.Chat>): TLRPC.InputPeer? =
        if (peerId > 0) {
            users[peerId]?.let { MessagesController.getInputPeer(it) }
        } else {
            chats[-peerId]?.let { MessagesController.getInputPeer(it) }
        }

    private suspend fun fetchDialogOwnMessages(
        connectionsManager: ConnectionsManager,
        inputPeer: TLRPC.InputPeer,
        minDate: Int,
    ): List<UserMessageEntry> {
        val result = mutableListOf<UserMessageEntry>()
        var offsetId = 0
        while (true) {
            val searchRequest = TLRPC.TL_messages_search().apply {
                peer = inputPeer
                q = ""
                from_id = TLRPC.TL_inputPeerSelf()
                filter = TLRPC.TL_inputMessagesFilterEmpty()
                min_date = minDate
                offset_id = offsetId
                limit = PAGE_SIZE
            }
            val response = request(connectionsManager, searchRequest) as? TLRPC.messages_Messages
                ?: error("Unexpected messages response")
            if (response is TLRPC.TL_messages_messagesNotModified) break
            response.messages
                .filter { it !is TLRPC.TL_messageService && !it.message.isNullOrEmpty() }
                .mapTo(result) { UserMessageEntry(date = it.date.toLong(), text = it.message) }
            if (response.messages.size < PAGE_SIZE) break
            offsetId = response.messages.last().id
            delay(REQUEST_INTERVAL)
        }
        return result
    }

    private suspend fun request(connectionsManager: ConnectionsManager, request: TLObject): TLObject {
        var floodRetries = 0
        while (true) {
            val (response, tlError) = withTimeoutOrNull(REQUEST_TIMEOUT) { send(connectionsManager, request) }
                ?: error("Request timed out")
            if (response != null && tlError == null) return response
            val floodWait = tlError?.floodWait()
            if (floodWait == null || floodWait > MAX_FLOOD_WAIT || floodRetries >= MAX_FLOOD_RETRIES) {
                error(tlError?.text ?: "Request failed")
            }
            floodRetries++
            delay(floodWait)
        }
    }

    private suspend fun send(
        connectionsManager: ConnectionsManager,
        request: TLObject,
    ): Pair<TLObject?, TLRPC.TL_error?> = suspendCancellableCoroutine { cont ->
        val token = connectionsManager.sendRequest(request) { response, tlError ->
            if (cont.isActive) cont.resume(response to tlError)
        }
        cont.invokeOnCancellation { connectionsManager.cancelRequest(token, true) }
    }

    private fun TLRPC.TL_error.floodWait(): Duration? =
        text?.takeIf { it.startsWith(FLOOD_WAIT_PREFIX) }
            ?.removePrefix(FLOOD_WAIT_PREFIX)
            ?.toIntOrNull()
            ?.seconds

    private companion object {
        const val PAGE_SIZE = 100
        const val MAIN_FOLDER_ID = 0
        const val FOLDER_ID_FLAG = 1 shl 1
        const val MAX_FLOOD_RETRIES = 3
        const val FLOOD_WAIT_PREFIX = "FLOOD_WAIT_"
        val REQUEST_INTERVAL = 100.milliseconds
        val MAX_FLOOD_WAIT = 60.seconds
        val REQUEST_TIMEOUT = 30.seconds
    }
}
