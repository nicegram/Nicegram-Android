package app.nicegram

import com.appvillis.feature_nicegram_client.NicegramClientHelper
import com.appvillis.feature_nicegram_client.domain.collector.CollectedMessage
import org.telegram.tgnet.TLRPC
import timber.log.Timber

private const val FLAG_VIEWS_AND_FORWARDS = 1 shl 10

fun TLRPC.Message.toCollectedMessage(): CollectedMessage? {
    if (this !is TLRPC.TL_message || id == 0) return null

    return try {
        CollectedMessage(
            id = id,
            peerId = peer_id.toPeerId(),
            date = date,
            text = message.orEmpty(),
            groupedId = grouped_id,
            mediaType = media.toMediaType(),
            reactions = reactions?.results?.mapNotNull { it.toReaction() } ?: emptyList(),
            commentsCount = replies?.replies ?: 0,
            viewsCount = views,
            forwardsCount = forwards.takeIf { flags and FLAG_VIEWS_AND_FORWARDS != 0 },
            fwdFrom = fwd_from.toFwdFrom(),
        )
    } catch (e: Exception) {
        Timber.e(e)
        null
    }
}

private fun TLRPC.Peer?.toPeerId(): Long = when (this) {
    is TLRPC.TL_peerUser -> user_id
    is TLRPC.TL_peerChat -> chat_id
    is TLRPC.TL_peerChannel -> channel_id
    else -> 0L
}

private fun TLRPC.MessageFwdHeader?.toFwdFrom(): CollectedMessage.FwdFrom? {
    val source = this?.from_id as? TLRPC.TL_peerChannel ?: return null
    if (channel_post == 0) return null

    return CollectedMessage.FwdFrom(
        chatId = NicegramClientHelper.preparedChatId(source.channel_id),
        messageId = channel_post,
        date = date,
    )
}

private fun TLRPC.ReactionCount?.toReaction(): CollectedMessage.Reaction? {
    if (this !is TLRPC.TL_reactionCount) return null

    return when (val reaction = this.reaction) {
        is TLRPC.TL_reactionEmoji -> CollectedMessage.Reaction.Emoji(
            emoticon = reaction.emoticon,
            count = count
        )

        is TLRPC.TL_reactionCustomEmoji -> CollectedMessage.Reaction.CustomEmoji(
            documentId = reaction.document_id,
            count = count
        )

        is TLRPC.TL_reactionPaid -> CollectedMessage.Reaction.Paid(
            count = count
        )

        else -> null
    }
}

private fun TLRPC.MessageMedia?.toMediaType(): String? = when (this) {
    null, is TLRPC.TL_messageMediaEmpty -> null
    is TLRPC.TL_messageMediaPhoto -> "messageMediaPhoto"
    is TLRPC.TL_messageMediaDocument -> "messageMediaDocument"
    is TLRPC.TL_messageMediaWebPage -> "messageMediaWebPage"
    is TLRPC.TL_messageMediaPoll -> "messageMediaPoll"
    is TLRPC.TL_messageMediaGeoLive -> "messageMediaGeoLive"
    is TLRPC.TL_messageMediaVenue -> "messageMediaVenue"
    is TLRPC.TL_messageMediaGeo -> "messageMediaGeo"
    is TLRPC.TL_messageMediaContact -> "messageMediaContact"
    is TLRPC.TL_messageMediaDice -> "messageMediaDice"
    is TLRPC.TL_messageMediaGame -> "messageMediaGame"
    is TLRPC.TL_messageMediaInvoice -> "messageMediaInvoice"
    is TLRPC.TL_messageMediaGiveawayResults -> "messageMediaGiveawayResults"
    is TLRPC.TL_messageMediaGiveaway -> "messageMediaGiveaway"
    is TLRPC.TL_messageMediaStory -> "messageMediaStory"
    is TLRPC.TL_messageMediaPaidMedia -> "messageMediaPaidMedia"
    is TLRPC.TL_messageMediaToDo -> "messageMediaToDo"
    else -> "messageMediaUnsupported"
}
