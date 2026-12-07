package app.nicegram.bridge.calls

import com.appvillis.core_domain.bridge.TgCallsBridge
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.FileLoader
import org.telegram.messenger.ImageLocation
import org.telegram.messenger.MessagesController
import org.telegram.messenger.SendMessagesHelper
import org.telegram.messenger.UserConfig
import org.telegram.messenger.voip.VoIPPreNotificationService
import org.telegram.messenger.voip.VoIPService
import javax.inject.Inject

class TgCallsBridgeImpl @Inject constructor() : TgCallsBridge {

    override fun isTelegramCallActive(): Boolean =
        VoIPService.getSharedInstance() != null || VoIPPreNotificationService.pendingCall != null

    override fun sendMessage(telegramId: Long, text: String) {
        val account = UserConfig.selectedAccount
        AndroidUtilities.runOnUIThread {
            SendMessagesHelper.getInstance(account).sendMessage(SendMessagesHelper.SendMessageParams.of(text, telegramId))
        }
    }

    override fun userAvatarPath(telegramId: Long): String? {
        val account = UserConfig.selectedAccount
        val user = MessagesController.getInstance(account).getUser(telegramId)
        if (user == null) {
            requestCallUserFromStorage(account, telegramId)
            return null
        }
        val photo = user.photo?.photo_small ?: return null
        val file = FileLoader.getInstance(account).getPathToAttach(photo, true)
        if (file.exists()) return file.absolutePath
        AndroidUtilities.runOnUIThread {
            FileLoader.getInstance(account).loadFile(
                ImageLocation.getForUserOrChat(user, ImageLocation.TYPE_SMALL),
                user,
                null,
                FileLoader.PRIORITY_NORMAL,
                1,
            )
        }
        return null
    }
}
