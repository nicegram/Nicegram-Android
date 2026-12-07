package app.nicegram.bridge

import com.appvillis.core_common.DispatchersProvider
import com.appvillis.core_domain.bridge.TgDataSharingBridge
import com.appvillis.core_domain.entry.datasharing.DataSharingBotEntry
import com.appvillis.core_domain.entry.datasharing.DataSharingBotResultEntry
import com.appvillis.core_domain.entry.datasharing.DataSharingStickerSetEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LanguageDetector
import org.telegram.messenger.MediaDataController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ChatActivity
import timber.log.Timber
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration.Companion.seconds

class TgDataSharingBridgeImpl @Inject constructor(
    private val dispatchersProvider: DispatchersProvider,
) : TgDataSharingBridge {

    override suspend fun getBot(botId: Long): DataSharingBotEntry? {
        val account = UserConfig.selectedAccount
        val messagesController = MessagesController.getInstance(account)
        val user = messagesController.getUser(botId) ?: return null
        if (!user.bot) return null

        val userFull = messagesController.getUserFull(botId)
            ?: runCatching { fetchUserFull(account, user) }.onFailure { Timber.e(it) }.getOrNull()
        val langCode = runCatching { detectLanguage(loadLatestMessagesTexts(account, botId)) }
            .onFailure { Timber.e(it) }
            .getOrNull()

        return user.toBotEntry(description = userFull?.bot_info?.description, langCode = langCode)
    }

    override suspend fun resolveBot(username: String): DataSharingBotResultEntry {
        val account = UserConfig.selectedAccount
        return try {
            val user = resolveUser(account, username)
            if (!user.bot) throw IllegalStateException(ERROR_NOT_A_BOT)

            val userFull = runCatching { fetchUserFull(account, user) }
                .onFailure { if (it.isFloodWait()) throw it else Timber.e(it) }
                .getOrNull()
            DataSharingBotResultEntry.Success(
                user.toBotEntry(description = userFull?.bot_info?.description, langCode = null)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DataSharingBotResultEntry.Error(username = username, error = e.message ?: ERROR_UNKNOWN)
        }
    }

    override suspend fun getInstalledStickerSets(): List<DataSharingStickerSetEntry> {
        val account = UserConfig.selectedAccount
        val mediaDataController = MediaDataController.getInstance(account)
        if (!mediaDataController.areStickersLoaded(MediaDataController.TYPE_IMAGE)) {
            withTimeoutOrNull(STICKERS_LOAD_TIMEOUT) { loadStickerSets(account, MediaDataController.TYPE_IMAGE) }
        }
        check(mediaDataController.areStickersLoaded(MediaDataController.TYPE_IMAGE)) { ERROR_STICKERS_NOT_LOADED }

        return ArrayList(mediaDataController.getStickerSets(MediaDataController.TYPE_IMAGE))
            .mapNotNull { it?.set?.toStickerSetEntry() }
    }

    private suspend fun loadStickerSets(account: Int, type: Int) {
        val mediaDataController = MediaDataController.getInstance(account)
        val notificationCenter = NotificationCenter.getInstance(account)
        var observer: NotificationCenter.NotificationCenterDelegate? = null
        try {
            suspendCancellableCoroutine { continuation ->
                val delegate = NotificationCenter.NotificationCenterDelegate { id, _, args ->
                    if (id == NotificationCenter.stickersDidLoad &&
                        args.firstOrNull() == type &&
                        mediaDataController.areStickersLoaded(type) &&
                        continuation.isActive
                    ) {
                        continuation.resume(Unit)
                    }
                }
                observer = delegate
                AndroidUtilities.runOnUIThread {
                    if (!continuation.isActive) return@runOnUIThread
                    notificationCenter.addObserver(delegate, NotificationCenter.stickersDidLoad)
                    if (mediaDataController.areStickersLoaded(type)) {
                        continuation.resume(Unit)
                    } else {
                        mediaDataController.checkStickers(type)
                    }
                }
            }
        } finally {
            observer?.let { delegate ->
                AndroidUtilities.runOnUIThread {
                    notificationCenter.removeObserver(delegate, NotificationCenter.stickersDidLoad)
                }
            }
        }
    }

    private suspend fun resolveUser(account: Int, username: String): TLRPC.User {
        val request = TLRPC.TL_contacts_resolveUsername().apply { this.username = username }
        val response = sendRequest(account, request) as? TLRPC.TL_contacts_resolvedPeer
            ?: throw IllegalStateException(ERROR_NO_RESOLVED_DATA)
        val userId = (response.peer as? TLRPC.TL_peerUser)?.user_id
            ?: throw IllegalStateException(ERROR_NOT_A_USER)

        return response.users.firstOrNull { it.id == userId } ?: throw IllegalStateException(ERROR_NOT_A_USER)
    }

    private suspend fun fetchUserFull(account: Int, user: TLRPC.User): TLRPC.UserFull? {
        val request = TLRPC.TL_users_getFullUser().apply {
            id = MessagesController.getInstance(account).getInputUser(user)
        }
        return (sendRequest(account, request) as? TLRPC.TL_users_userFull)?.full_user
    }

    private suspend fun sendRequest(account: Int, request: TLObject): TLObject? =
        suspendCancellableCoroutine { continuation ->
            ConnectionsManager.getInstance(account).sendRequest(request) { response, error ->
                if (!continuation.isActive) return@sendRequest
                if (error != null) {
                    continuation.resumeWithException(IllegalStateException(error.text))
                } else {
                    continuation.resume(response)
                }
            }
        }

    private suspend fun loadLatestMessagesTexts(account: Int, dialogId: Long): List<String> =
        withContext(dispatchersProvider.io()) {
            suspendCancellableCoroutine { continuation ->
                MessagesStorage.getInstance(account).getMessagesInternal(
                    dialogId,
                    0,
                    MESSAGES_COUNT,
                    0,
                    0,
                    0,
                    0,
                    0,
                    ChatActivity.MODE_DEFAULT,
                    0,
                    0,
                    true,
                    false,
                    null,
                ) { result ->
                    val texts = result.messages
                        .sortedByDescending { it.date }
                        .mapNotNull { it.message?.takeIf { text -> text.isNotEmpty() } }
                    if (continuation.isActive) continuation.resume(texts)
                }
            }
        }

    private suspend fun detectLanguage(texts: List<String>): String? {
        val text = texts.firstOrNull { it.length >= LANG_DETECT_MIN_LENGTH } ?: texts.firstOrNull() ?: return null
        return suspendCancellableCoroutine { continuation ->
            LanguageDetector.detectLanguage(
                text,
                { lang -> if (continuation.isActive) continuation.resume(lang?.takeIf { it != UNDETERMINED_LANG }) },
                { if (continuation.isActive) continuation.resume(null) },
            )
        }
    }

    private fun Throwable.isFloodWait() = message?.startsWith(FLOOD_ERROR_PREFIX) == true

    private fun TLRPC.User.toBotEntry(description: String?, langCode: String?) = DataSharingBotEntry(
        id = id,
        deleted = deleted,
        botChatHistory = bot_chat_history,
        botNochats = bot_nochats,
        verified = verified,
        restricted = restricted,
        botInlineGeo = bot_inline_geo,
        support = support,
        scam = scam,
        fake = fake,
        botAttachMenu = bot_attach_menu,
        premium = premium,
        botCanEdit = bot_can_edit,
        firstName = first_name,
        lastName = last_name,
        username = username,
        phone = phone,
        photo = (photo as? TLRPC.TL_userProfilePhoto)?.let {
            DataSharingBotEntry.Photo(
                dcId = it.dc_id,
                hasVideo = it.has_video,
                personal = it.personal,
                photoId = it.photo_id,
                strippedThumb = it.stripped_thumb ?: ByteArray(0),
            )
        },
        restrictions = restriction_reason.orEmpty().map {
            DataSharingBotEntry.Restriction(platform = it.platform, reason = it.reason, text = it.text)
        },
        botInlinePlaceholder = bot_inline_placeholder,
        langCode = langCode,
        usernames = usernames.orEmpty().map {
            DataSharingBotEntry.Username(editable = it.editable, active = it.active, username = it.username)
        },
        description = description,
        subscriberCount = bot_active_users.takeIf { it > 0 },
    )

    private fun TLRPC.StickerSet.toStickerSetEntry(): DataSharingStickerSetEntry {
        val hasThumb = thumbs.orEmpty().isNotEmpty()
        return DataSharingStickerSetEntry(
            channelEmojiStatus = channel_emoji_status,
            official = official,
            masks = masks,
            emojis = emojis,
            id = id,
            title = title.orEmpty(),
            shortName = short_name.orEmpty(),
            thumbDcId = thumb_dc_id.takeIf { hasThumb },
            thumbVersion = thumb_version.takeIf { hasThumb },
            thumbDocumentId = thumb_document_id.takeIf { it != 0L },
            count = count,
        )
    }

    private companion object {
        const val MESSAGES_COUNT = 50
        const val LANG_DETECT_MIN_LENGTH = 16
        const val UNDETERMINED_LANG = "und"
        const val ERROR_UNKNOWN = "Unknown error"
        const val ERROR_NOT_A_BOT = "Not a bot"
        const val ERROR_NOT_A_USER = "Not a user"
        const val ERROR_NO_RESOLVED_DATA = "No resolved data"
        val STICKERS_LOAD_TIMEOUT = 15.seconds
        const val ERROR_STICKERS_NOT_LOADED = "Stickers are not loaded"
        const val FLOOD_ERROR_PREFIX = "FLOOD_"
    }
}
