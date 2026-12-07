package app.nicegram.bridge

import com.appvillis.core_domain.bridge.TgContactsBridge
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ContactsController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.UserConfig
import javax.inject.Inject

class TgContactsBridgeImpl @Inject constructor() : TgContactsBridge {

    override fun contactIds(telegramId: Long): Flow<List<Long>> {
        val account = findAccount(telegramId) ?: return emptyFlow()
        return callbackFlow {
            val contactsController = ContactsController.getInstance(account)
            val notificationCenter = NotificationCenter.getInstance(account)
            val sendLoaded = {
                if (contactsController.contactsLoaded) {
                    trySend(contactsController.contacts.map { it.user_id })
                }
            }
            val delegate = NotificationCenter.NotificationCenterDelegate { id, _, _ ->
                if (id == NotificationCenter.contactsDidLoad) sendLoaded()
            }
            AndroidUtilities.runOnUIThread {
                notificationCenter.addObserver(delegate, NotificationCenter.contactsDidLoad)
                sendLoaded()
            }
            awaitClose {
                AndroidUtilities.runOnUIThread {
                    notificationCenter.removeObserver(delegate, NotificationCenter.contactsDidLoad)
                }
            }
        }
    }

    private fun findAccount(telegramId: Long): Int? =
        (0 until UserConfig.MAX_ACCOUNT_COUNT).firstOrNull { account ->
            val userConfig = UserConfig.getInstance(account)
            userConfig.isClientActivated && userConfig.clientUserId == telegramId
        }
}
