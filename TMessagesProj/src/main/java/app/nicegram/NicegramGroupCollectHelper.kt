package app.nicegram

import android.graphics.drawable.Drawable
import com.appvillis.feature_nicegram_client.domain.collector.CollectedMessage
import com.appvillis.feature_nicegram_client.NicegramClientHelper
import com.appvillis.feature_nicegram_client.domain.CollectGroupInfoUseCase.Geo
import com.appvillis.feature_nicegram_client.domain.CollectGroupInfoUseCase.GroupCollectInfoData
import com.appvillis.feature_nicegram_client.domain.CollectGroupInfoUseCase.InviteLink
import com.appvillis.feature_nicegram_client.domain.CollectGroupInfoUseCase.Restriction
import com.appvillis.feature_nicegram_client.domain.collector.ChannelParseOutcome
import com.appvillis.feature_nicegram_client.domain.collector.HistoryWindow
import com.appvillis.feature_nicegram_client.domain.collector.MessageSelector
import com.appvillis.core_domain.usecase.call
import com.appvillis.nicegram.NicegramAssistantEntryPoint
import dagger.hilt.EntryPoints
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.ChatObject
import org.telegram.messenger.LanguageDetector
import org.telegram.messenger.MessageObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import org.telegram.tgnet.TLRPC.Chat
import org.telegram.tgnet.TLRPC.ChatFull
import org.telegram.tgnet.TLRPC.TL_channelLocation
import org.telegram.tgnet.TLRPC.TL_chat
import org.telegram.tgnet.TLRPC.TL_chatInviteExported
import org.telegram.tgnet.TLRPC.TL_error
import org.telegram.tgnet.TLRPC.TL_messages_exportedChatInvites
import org.telegram.tgnet.TLRPC.TL_messages_getExportedChatInvites
import org.telegram.tgnet.TLRPC.User
import org.telegram.ui.ChatActivity
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration.Companion.seconds

internal fun reportChannelCollectionFailure(error: Exception) {
    val origin = generateSequence<Throwable>(error) { it.cause }.take(8).last()
    val report = Exception("Channel collection: ${origin.javaClass.name}")
    report.stackTrace = origin.stackTrace
    Timber.tag("ChannelInfo").e(report)
}

object NicegramGroupCollectHelper {
    private const val GROUP_MESSAGES_FETCH_LIMIT = 50
    private val LANGUAGE_DETECT_TIMEOUT = 5.seconds
    private val RECOMMENDATIONS_RETRY_DELAY = 1.5.seconds
    private const val MIN_TEXT_LENGTH_FOR_LANG_DETECT = 16

    private fun entryPoint() =
        EntryPoints.get(ApplicationLoader.applicationContext, NicegramAssistantEntryPoint::class.java)

    fun tryToCollectChannelInfo(
        currentAccount: Int,
        currentChat: Chat?,
        currentUser: User?,
        isTopic: Boolean,
        messagesController: MessagesController,
        connectionsManager: ConnectionsManager,
        userConfig: UserConfig,
        chatInfo: ChatFull?,
        avatarDrawable: Drawable?,
        getTranslationTextCallback: (MessageObject) -> String?
    ) {
        entryPoint().appScope().launch(Dispatchers.IO) {
            try {
                tryToCollectChannelInfoSuspend(
                    currentAccount,
                    currentChat,
                    currentUser,
                    isTopic,
                    messagesController,
                    connectionsManager,
                    userConfig,
                    chatInfo,
                    getTranslationTextCallback
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reportChannelCollectionFailure(e)
            }
        }
    }

    private suspend fun tryToCollectChannelInfoSuspend(
        currentAccount: Int,
        currentChat: Chat?,
        currentUser: User?,
        isTopic: Boolean,
        messagesController: MessagesController,
        connectionsManager: ConnectionsManager,
        userConfig: UserConfig,
        chatInfo: ChatFull?,
        getTranslationTextCallback: (MessageObject) -> String?
    ) {
        val collectGroupInfoUseCase = entryPoint().collectGroupInfoUseCase()

        if (currentChat == null) {
            if (currentUser != null && currentUser.bot) {
                entryPoint().shareBotOnOpeningUseCase()(currentUser.id)
            }
            return
        }

        if (!ChatObject.isChannel(currentChat)) {
            if (currentChat is TL_chat) {
                var pplCount = currentChat.participants_count
                if (pplCount == 0 && chatInfo != null) pplCount = chatInfo.participants_count
                if (pplCount < 1000) return
            } else return
        }

        if (NicegramClientHelper.preferences?.canShareChannels != true) {
            return
        }
        if (!collectGroupInfoUseCase.canCollectGroup(currentChat.id)) {
            return
        }

        messagesController.getChannelRecommendations(-currentChat.id)

        val isBroadcast = ChatObject.isChannelAndNotMegaGroup(currentChat)
        val fetchLimit = if (isBroadcast) collectGroupInfoUseCase.historyWindow.limit else GROUP_MESSAGES_FETCH_LIMIT
        val messages = loadLatestMessagesInternal(currentAccount, -currentChat.id, isTopic, count = fetchLimit)
            .filter { it.messageOwner != null && it.messageOwner.id != 0 }

        val incoming = messages.filter { !it.isOut }
        val msgForLangDetect = incoming.firstNotNullOfOrNull { message ->
            getTranslationTextCallback(message)?.takeIf { it.length >= MIN_TEXT_LENGTH_FOR_LANG_DETECT }
        } ?: incoming.firstNotNullOfOrNull { getTranslationTextCallback(it) } ?: return

        val lang = detectLanguage(msgForLangDetect)
        val invites = getInviteLinks(currentChat, messagesController, connectionsManager, userConfig)
        val similarChannels = getSimilarChannelsWithRetry(currentChat, messagesController)

        collectChannelInfo(
            lang = lang,
            invites = invites,
            currentChat = currentChat,
            chatInfo = chatInfo,
            isBroadcast = isBroadcast,
            similarChannels = similarChannels,
            messages = messages,
        )
    }

    private suspend fun getInviteLinks(
        currentChat: Chat,
        messagesController: MessagesController,
        connectionsManager: ConnectionsManager,
        userConfig: UserConfig,
    ): List<InviteLink> {
        val req = TL_messages_getExportedChatInvites().apply {
            peer = messagesController.getInputPeer(-currentChat.id)
            limit = 50
            admin_id = messagesController.getInputUser(userConfig.currentUser)
        }

        return try {
            val response: TL_messages_exportedChatInvites = connectionsManager.call(req)
            response.invites.filterIsInstance<TL_chatInviteExported>().map { it.mapToData() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    private suspend fun getSimilarChannelsWithRetry(
        currentChat: Chat,
        messagesController: MessagesController
    ): List<Chat> {
        val dialogId = -currentChat.id
        var recommendations = messagesController.getChannelRecommendations(dialogId)

        if (recommendations == null) {
            delay(RECOMMENDATIONS_RETRY_DELAY)
            recommendations = messagesController.getChannelRecommendations(dialogId)
        }

        return recommendations?.chats?.filterIsInstance<Chat>() ?: emptyList()
    }

    private suspend fun collectChannelInfo(
        lang: String?,
        invites: List<InviteLink>,
        currentChat: Chat,
        chatInfo: ChatFull?,
        isBroadcast: Boolean,
        similarChannels: List<Chat>,
        messages: List<MessageObject>,
    ) = withContext(Dispatchers.IO) {
        val useCase = entryPoint().collectGroupInfoUseCase()
        val selected = MessageSelector.select(
            messages = messages.mapNotNull { it.messageOwner.toCollectedMessage() },
            isChannel = isBroadcast,
            window = useCase.historyWindow,
            minPosts = useCase.messagesLimit,
            nowSeconds = nowSeconds(),
        )

        useCase.collectInfo(
            GroupCollectInfoData.CollectInfoData(
                groupId = currentChat.id,
                inviteLinks = invites,
                restrictions = currentChat.restriction_reason.map { it.mapToData() },
                verified = currentChat.verified,
                about = chatInfo?.about ?: "",
                hasGeo = currentChat.has_geo,
                title = currentChat.title,
                fake = currentChat.fake,
                scam = currentChat.scam,
                date = currentChat.date.toLong(),
                username = currentChat.username,
                usernames = currentChat.getActiveUsernames(),
                gigagroup = currentChat.gigagroup,
                lastMessageLang = lang,
                participantsCount = getPplCount(currentChat, chatInfo),
                geoLocation = getGeo(chatInfo),
                type = getTypeKey(currentChat),
                similarChannels = similarChannels.mapToSimilarInfoRequestData(),
                messages = selected,
            )
        )
    }

    private val shareBotsPackInProgress = AtomicBoolean(false)
    private val shareStickersInProgress = AtomicBoolean(false)

    fun tryToShareBotsPackAndStickers() {
        launchExclusive(shareBotsPackInProgress) { entryPoint().shareBotsPackUseCase().call() }
        launchExclusive(shareStickersInProgress) { entryPoint().shareStickersUseCase().call() }
    }

    private fun launchExclusive(inProgress: AtomicBoolean, block: suspend () -> Unit) {
        if (!inProgress.compareAndSet(false, true)) return

        entryPoint().appScope().launch {
            try {
                block()
            } catch (e: Exception) {
                Timber.e(e)
            } finally {
                inProgress.set(false)
            }
        }
    }

    fun tryToCollectGroupPack(currentAccount: Int) {
        if (NicegramClientHelper.preferences?.canShareChannels != true) return

        val collectGroupInfoUseCase = entryPoint().collectGroupInfoUseCase()
        if (!collectGroupInfoUseCase.canCollectGroupPack()) return

        entryPoint().appScope().launch(Dispatchers.IO) {
            try {
                collectGroupInfoUseCase.collectGroupPack { username, window ->
                    parseChannel(currentAccount, username, window, collectGroupInfoUseCase.messagesLimit)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e)
            }
        }
    }

    private suspend fun parseChannel(
        currentAccount: Int,
        username: String,
        window: HistoryWindow,
        minPosts: Int,
    ): ChannelParseOutcome = try {
        val connections = ConnectionsManager.getInstance(currentAccount)
        val resolved: TLRPC.TL_contacts_resolvedPeer =
            connections.call(TLRPC.TL_contacts_resolveUsername().apply { this.username = username })
        val peer = resolved.peer as? TLRPC.TL_peerChannel
        val chat = peer?.let { resolved.chats.firstOrNull { it.id == peer.channel_id } }

        when {
            peer == null || chat == null -> ChannelParseOutcome.Failed(ChannelParseOutcome.NOT_A_CHANNEL)
            chat !is TLRPC.TL_channel -> ChannelParseOutcome.Skip
            else -> ChannelParseOutcome.Success(loadChannel(connections, chat, window, minPosts))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: TelegramRpcException) {
        Timber.e("Collect $username: ${e.message}")
        ChannelParseOutcome.fromTelegramError(e.code, e.text)
    } catch (e: Exception) {
        Timber.e(e)
        ChannelParseOutcome.Skip
    }

    private suspend fun loadChannel(
        connections: ConnectionsManager,
        channel: TLRPC.TL_channel,
        window: HistoryWindow,
        minPosts: Int,
    ): GroupCollectInfoData.CollectInfoData {
        val inputChannel = TLRPC.TL_inputChannel().apply {
            channel_id = channel.id
            access_hash = channel.access_hash
        }
        val chatFull: TLRPC.TL_messages_chatFull =
            connections.call(TLRPC.TL_channels_getFullChannel().apply { this.channel = inputChannel })

        val isBroadcast = !channel.megagroup
        val historyRequest = TLRPC.TL_messages_getHistory().apply {
            peer = TLRPC.TL_inputPeerChannel().apply {
                channel_id = channel.id
                access_hash = channel.access_hash
            }
            limit = if (isBroadcast) window.limit else GROUP_MESSAGES_FETCH_LIMIT
        }
        val messages = optionalCall {
            connections.call<TLRPC.messages_Messages>(historyRequest).messages
        }.orEmpty()
        val similarChannels = optionalCall {
            connections.call<TLRPC.messages_Chats>(
                TLRPC.TL_channels_getChannelRecommendations().apply { this.channel = inputChannel }
            ).chats
        }.orEmpty()

        val selected = MessageSelector.select(
            messages = messages.mapNotNull { it.toCollectedMessage() },
            isChannel = isBroadcast,
            window = window,
            minPosts = minPosts,
            nowSeconds = nowSeconds(),
        )

        return chatFull.mapToInfo(
            channel = channel,
            lang = detectLanguage(getSuitableTextForTranslate(messages)),
            channelRecommendations = similarChannels,
            messages = selected,
        )
    }

    private suspend fun <T> optionalCall(block: suspend () -> T): T? = try {
        block()
    } catch (e: TelegramRpcException) {
        if (ChannelParseOutcome.fromTelegramError(e.code, e.text) is ChannelParseOutcome.FloodWait) throw e
        Timber.e(e)
        null
    }

    private class TelegramRpcException(val code: Int, val text: String?) : Exception("$code: $text")

    private suspend inline fun <reified R : TLObject> ConnectionsManager.call(request: TLObject): R =
        suspendCancellableCoroutine { continuation ->
            val requestId = sendRequest(request) { response: TLObject?, error: TL_error? ->
                when {
                    error != null -> continuation.resumeWithException(TelegramRpcException(error.code, error.text))
                    response is R -> continuation.resume(response)
                    else -> continuation.resumeWithException(
                        IllegalStateException("Unexpected response ${response?.javaClass?.simpleName}")
                    )
                }
            }
            continuation.invokeOnCancellation { cancelRequest(requestId, true) }
        }

    private suspend fun detectLanguage(text: String): String? {
        if (text.isEmpty()) return null
        return withTimeoutOrNull(LANGUAGE_DETECT_TIMEOUT) {
            suspendCancellableCoroutine<String?> { continuation ->
                LanguageDetector.detectLanguage(
                    text,
                    { lang -> continuation.resumeIfActive(lang) },
                    { continuation.resumeIfActive(null) },
                )
            }
        }
    }

    private fun <T> CancellableContinuation<T>.resumeIfActive(value: T) {
        if (isActive) resume(value)
    }

    private suspend fun loadLatestMessagesInternal(
        currentAccount: Int,
        dialogId: Long,
        isTopic: Boolean,
        classGuid: Int = 0,
        count: Int,
    ): List<MessageObject> = suspendCancellableCoroutine { continuation ->
        MessagesStorage.getInstance(currentAccount).getMessagesInternal(
            dialogId,
            0,
            count,
            0,
            0,
            0,
            classGuid,
            0,
            ChatActivity.MODE_DEFAULT,
            0,
            0,
            true,
            isTopic,
            null,
        ) { result ->
            val messageObjects = result.messages.map { msg ->
                MessageObject(currentAccount, msg, false, false)
            }
            continuation.resumeIfActive(messageObjects)
        }
    }

    private fun nowSeconds(): Long = System.currentTimeMillis() / 1000

    private fun getTypeKey(currentChat: Chat): String {
        return try {
            val isChannel = ChatObject.isChannel(currentChat)
            val isMegagroup = isChannel && currentChat.megagroup

            if (isMegagroup) "group" else "channel"
        } catch (e: Exception) {
            "channel"
        }
    }

    private fun getPplCount(chat: Chat, chatInfo: ChatFull?): Int {
        var pplCount = chat.participants_count
        if (pplCount == 0 && chatInfo != null) pplCount = chatInfo.participants_count

        return pplCount
    }

    private fun getGeo(chatInfo: ChatFull?): Geo? {
        return if (chatInfo != null && chatInfo.location is TL_channelLocation) {
            val loc = chatInfo.location as TL_channelLocation
            Geo(loc.address, loc.geo_point._long, loc.geo_point.lat)
        } else null
    }

    private fun TLRPC.TL_messages_chatFull.mapToInfo(
        channel: TLRPC.TL_channel,
        lang: String?,
        channelRecommendations: List<Chat>,
        messages: List<CollectedMessage>,
    ): GroupCollectInfoData.CollectInfoData {
        val chatFull = this.full_chat

        return GroupCollectInfoData.CollectInfoData(
            groupId = chatFull.id,
            inviteLinks = chatFull.exported_invite?.let { listOf(it.mapToData()) } ?: emptyList(),
            restrictions = channel.restriction_reason.map { it.mapToData() },
            verified = channel.verified,
            about = chatFull.about,
            hasGeo = channel.has_geo,
            title = channel.title,
            fake = channel.fake,
            scam = channel.scam,
            date = channel.date.toLong(),
            username = channel.username,
            usernames = channel.getActiveUsernames(),
            gigagroup = channel.gigagroup,
            lastMessageLang = lang,
            participantsCount = getPplCount(channel, chatFull),
            geoLocation = getGeo(chatFull),
            type = getTypeKey(channel),
            similarChannels = channelRecommendations.mapToSimilarInfoRequestData(),
            messages = messages,
        )
    }

    private fun TLRPC.TL_chatInviteExported.mapToData() = InviteLink(
        date.toLong(),
        request_needed,
        admin_id,
        permanent,
        revoked,
        link
    )

    private fun TLRPC.RestrictionReason.mapToData() = Restriction(platform, text, reason)

    private fun getSuitableTextForTranslate(messages: List<TLRPC.Message>): String {
        val messagesText = messages.mapNotNull { it.message?.takeIf { msg -> msg.isNotBlank() } }
        val suitableMessages = messagesText.filter { it.length > MIN_TEXT_LENGTH_FOR_LANG_DETECT }

        return when {
            suitableMessages.isNotEmpty() -> suitableMessages.first()
            messagesText.isNotEmpty() -> messagesText.random()
            else -> ""
        }
    }

    private fun Chat.getActiveUsernames(): List<String> {
        return this.usernames.filter { it.active }.map { it.username }
    }

    private fun List<Chat>.mapToSimilarInfoRequestData(): List<GroupCollectInfoData.CollectInfoData> {
        return this.mapNotNull { chat ->
            try {
                GroupCollectInfoData.CollectInfoData(
                    groupId = chat.id,
                    inviteLinks = emptyList(),
                    restrictions = chat.restriction_reason.map { it.mapToData() },
                    verified = chat.verified,
                    about = null,
                    hasGeo = chat.has_geo,
                    title = chat.title,
                    fake = chat.fake,
                    scam = chat.scam,
                    date = chat.date.toLong(),
                    username = chat.username,
                    usernames = chat.getActiveUsernames(),
                    gigagroup = chat.gigagroup,
                    lastMessageLang = null,
                    participantsCount = chat.participants_count,
                    geoLocation = null,
                    type = getTypeKey(chat),
                )
            } catch (e: Exception) {
                Timber.e(e)
                null
            }
        }
    }
}
