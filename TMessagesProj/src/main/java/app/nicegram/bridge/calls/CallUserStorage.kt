package app.nicegram.bridge.calls

import kotlinx.coroutines.suspendCancellableCoroutine
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.MessagesController
import org.telegram.messenger.MessagesStorage
import org.telegram.tgnet.TLRPC
import kotlin.coroutines.resume

internal fun requestCallUserFromStorage(account: Int, telegramId: Long) {
    val storage = MessagesStorage.getInstance(account)
    storage.storageQueue.postRunnable {
        val stored = storage.getUser(telegramId) ?: return@postRunnable
        AndroidUtilities.runOnUIThread { putCallUser(account, stored) }
    }
}

internal suspend fun loadCallUserFromStorage(account: Int, telegramId: Long): TLRPC.User? =
    suspendCancellableCoroutine { continuation ->
        val storage = MessagesStorage.getInstance(account)
        storage.storageQueue.postRunnable {
            val stored = storage.getUser(telegramId)
            AndroidUtilities.runOnUIThread {
                stored?.let { putCallUser(account, it) }
                if (continuation.isActive) {
                    continuation.resume(MessagesController.getInstance(account).getUser(telegramId) ?: stored)
                }
            }
        }
    }

private fun putCallUser(account: Int, user: TLRPC.User) {
    val controller = MessagesController.getInstance(account)
    if (controller.getUser(user.id) == null) controller.putUser(user, true)
}
