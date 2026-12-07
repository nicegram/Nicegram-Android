package app.nicegram

import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.R
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.LaunchActivity
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

object NgUsernameOpener {

    private const val OPEN_AS_CHAT = 1
    private const val RESOLVE_RETRIES = 1
    private val RETRY_DELAY = 1.seconds
    private val PROGRESS_DELAY = 500.milliseconds

    @JvmStatic
    fun open(activity: LaunchActivity, account: Int, username: String) {
        val controller = MessagesController.getInstance(account)
        if (openKnown(controller, username)) return
        val progress = AlertDialog(activity, AlertDialog.ALERT_TYPE_SPINNER)
        var resolving = true
        AndroidUtilities.runOnUIThread({
            if (resolving && !activity.isFinishing) {
                runCatching { progress.show() }.onFailure(FileLog::e)
            }
        }, PROGRESS_DELAY.inWholeMilliseconds)
        resolve(controller, username, RESOLVE_RETRIES) { peerId ->
            resolving = false
            runCatching { progress.dismiss() }
            if (peerId == null) showNotFound() else openPeer(controller, peerId)
        }
    }

    private fun openKnown(controller: MessagesController, username: String): Boolean {
        val fragment = LaunchActivity.getLastFragment() ?: return false
        when (val known = controller.getUserOrChat(username)) {
            is TLRPC.User -> if (!known.min) {
                controller.openChatOrProfileWith(known, null, fragment, OPEN_AS_CHAT, false)
                return true
            }

            is TLRPC.Chat -> if (!known.min) {
                controller.openChatOrProfileWith(null, known, fragment, OPEN_AS_CHAT, false)
                return true
            }
        }
        return false
    }

    private fun resolve(controller: MessagesController, username: String, retriesLeft: Int, onResult: (Long?) -> Unit) {
        controller.userNameResolver.resolve(username) { peerId ->
            when {
                peerId != null && peerId != Long.MAX_VALUE -> onResult(peerId)
                retriesLeft > 0 -> AndroidUtilities.runOnUIThread(
                    { resolve(controller, username, retriesLeft - 1, onResult) },
                    RETRY_DELAY.inWholeMilliseconds,
                )

                else -> onResult(null)
            }
        }
    }

    private fun openPeer(controller: MessagesController, peerId: Long) {
        val fragment = LaunchActivity.getLastFragment() ?: return
        if (peerId < 0) {
            controller.openChatOrProfileWith(null, controller.getChat(-peerId), fragment, OPEN_AS_CHAT, false)
        } else {
            controller.openChatOrProfileWith(controller.getUser(peerId), null, fragment, OPEN_AS_CHAT, false)
        }
    }

    private fun showNotFound() {
        val fragment = LaunchActivity.getLastFragment() ?: return
        BulletinFactory.of(fragment).createErrorBulletin(LocaleController.getString(R.string.NoUsernameFound)).show()
    }
}
