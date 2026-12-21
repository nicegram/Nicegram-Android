package app.nicegram

import android.content.Context
import com.appvillis.nicegram.NicegramAssistantEntryPoint
import dagger.hilt.EntryPoints
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.ContactsController
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import org.telegram.tgnet.tl.TL_account
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.Components.BulletinFactory
import timber.log.Timber
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds

fun privacyRuleFailureDiagnostic(type: Int, code: Int?, response: TLObject?): String =
    "setPrivacy failed: rule=$type rpc=${code ?: "none"} response=${response?.javaClass?.simpleName ?: "null"}"

object RecommendedPrivacyHelper {
    private val APPLY_TIMEOUT = 30.seconds
    private const val PREFS_NAME = "ng_recommended_privacy"
    private const val PREF_PENDING_IMPORTED_USER_IDS = "pending_imported_user_ids"

    private fun entryPoint() =
        EntryPoints.get(ApplicationLoader.applicationContext, NicegramAssistantEntryPoint::class.java)

    fun showApplyAlert(fragment: BaseFragment) {
        val activity = fragment.parentActivity ?: return
        val dialog = AlertDialog.Builder(activity, fragment.resourceProvider)
            .setTitle(LocaleController.getString(R.string.NicegramSettings_AccountPrivacy_AlertTitle))
            .setMessage(LocaleController.getString(R.string.NicegramSettings_AccountPrivacy_AlertBody))
            .setPositiveButton(LocaleController.getString(R.string.NicegramSettings_AccountPrivacy_Apply)) { _, _ ->
                apply(fragment)
            }
            .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
            .create()
        fragment.showDialog(dialog)
    }

    fun applyForNewAccount(account: Int) {
        disableContactsSync(account)
        entryPoint().appScope().launch {
            val failed = applyRecommendedPrivacy(account).count { !it }
            if (failed > 0) Timber.w("Recommended privacy for new account: $failed rules failed")
        }
    }

    fun markImportedAccounts(userIds: Collection<Long>) {
        if (userIds.isEmpty()) return
        val prefs = prefs()
        val pending = prefs.getStringSet(PREF_PENDING_IMPORTED_USER_IDS, null).orEmpty() + userIds.map { it.toString() }
        prefs.edit().putStringSet(PREF_PENDING_IMPORTED_USER_IDS, pending).commit()
    }

    fun applyForImportedAccounts() {
        val prefs = prefs()
        val pending = prefs.getStringSet(PREF_PENDING_IMPORTED_USER_IDS, null)
            ?.mapNotNull { it.toLongOrNull() }
            ?.toSet()
        if (pending.isNullOrEmpty()) return
        prefs.edit().remove(PREF_PENDING_IMPORTED_USER_IDS).apply()
        (0 until UserConfig.MAX_ACCOUNT_COUNT)
            .filter { UserConfig.getInstance(it).isClientActivated && UserConfig.getInstance(it).clientUserId in pending }
            .forEach { applyForNewAccount(it) }
    }

    private fun prefs() = ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun apply(fragment: BaseFragment) {
        val activity = fragment.parentActivity ?: return
        val account = fragment.currentAccount
        val progress = AlertDialog(activity, AlertDialog.ALERT_TYPE_SPINNER)
        progress.setCanCancel(false)
        fragment.showDialog(progress)

        if (!ApplicationLoader.isNetworkOnline()) {
            showResult(fragment, progress, R.string.Error_Network, false)
            return
        }

        entryPoint().appScope().launch {
            val results = withTimeoutOrNull(APPLY_TIMEOUT) { applyRecommendedPrivacy(account) }
            AndroidUtilities.runOnUIThread {
                disableContactsSync(account)
                when {
                    results == null -> showResult(fragment, progress, R.string.Error_Network, false)
                    results.none { it } -> showResult(fragment, progress, R.string.Error_Default, false)
                    else -> showResult(fragment, progress, R.string.NicegramSettings_AccountPrivacy_Success, true)
                }
            }
        }
    }

    private suspend fun applyRecommendedPrivacy(account: Int): List<Boolean> = coroutineScope {
        recommendedRules().map { (key, rule, type) ->
            async { setPrivacy(account, key, rule, type) }
        }.awaitAll()
    }

    private fun recommendedRules(): List<Triple<TLRPC.InputPrivacyKey, TLRPC.InputPrivacyRule, Int>> = listOf(
        Triple(TLRPC.TL_inputPrivacyKeyPhoneNumber(), TLRPC.TL_inputPrivacyValueDisallowAll(), ContactsController.PRIVACY_RULES_TYPE_PHONE),
        Triple(TLRPC.TL_inputPrivacyKeyStatusTimestamp(), TLRPC.TL_inputPrivacyValueAllowAll(), ContactsController.PRIVACY_RULES_TYPE_LASTSEEN),
        Triple(TLRPC.TL_inputPrivacyKeyProfilePhoto(), TLRPC.TL_inputPrivacyValueAllowAll(), ContactsController.PRIVACY_RULES_TYPE_PHOTO),
        Triple(TLRPC.TL_inputPrivacyKeyAbout(), TLRPC.TL_inputPrivacyValueAllowAll(), ContactsController.PRIVACY_RULES_TYPE_BIO),
        Triple(TLRPC.TL_inputPrivacyKeyStarGiftsAutoSave(), TLRPC.TL_inputPrivacyValueAllowAll(), ContactsController.PRIVACY_RULES_TYPE_GIFTS),
        Triple(TLRPC.TL_inputPrivacyKeyBirthday(), TLRPC.TL_inputPrivacyValueAllowContacts(), ContactsController.PRIVACY_RULES_TYPE_BIRTHDAY),
        Triple(TLRPC.TL_inputPrivacyKeySavedMusic(), TLRPC.TL_inputPrivacyValueAllowAll(), ContactsController.PRIVACY_RULES_TYPE_MUSIC),
        Triple(TLRPC.TL_inputPrivacyKeyForwards(), TLRPC.TL_inputPrivacyValueDisallowAll(), ContactsController.PRIVACY_RULES_TYPE_FORWARDS),
        Triple(TLRPC.TL_inputPrivacyKeyPhoneCall(), TLRPC.TL_inputPrivacyValueAllowContacts(), ContactsController.PRIVACY_RULES_TYPE_CALLS),
        Triple(TLRPC.TL_inputPrivacyKeyPhoneP2P(), TLRPC.TL_inputPrivacyValueAllowContacts(), ContactsController.PRIVACY_RULES_TYPE_P2P),
        Triple(TLRPC.TL_inputPrivacyKeyVoiceMessages(), TLRPC.TL_inputPrivacyValueAllowAll(), ContactsController.PRIVACY_RULES_TYPE_VOICE_MESSAGES),
        Triple(TLRPC.TL_inputPrivacyKeyChatInvite(), TLRPC.TL_inputPrivacyValueAllowContacts(), ContactsController.PRIVACY_RULES_TYPE_INVITE),
        Triple(TLRPC.TL_inputPrivacyKeyAddedByPhone(), TLRPC.TL_inputPrivacyValueAllowContacts(), ContactsController.PRIVACY_RULES_TYPE_ADDED_BY_PHONE),
    )

    private suspend fun setPrivacy(
        account: Int,
        key: TLRPC.InputPrivacyKey,
        rule: TLRPC.InputPrivacyRule,
        type: Int,
    ): Boolean = suspendCancellableCoroutine { continuation ->
        val request = TL_account.setPrivacy().apply {
            this.key = key
            rules.add(rule)
        }
        val connectionsManager = ConnectionsManager.getInstance(account)
        val requestId = connectionsManager.sendRequest(request) { response, error ->
            if (error == null && response is TL_account.privacyRules) {
                AndroidUtilities.runOnUIThread {
                    MessagesController.getInstance(account).putUsers(response.users, false)
                    MessagesController.getInstance(account).putChats(response.chats, false)
                    ContactsController.getInstance(account).setPrivacyRules(response.rules, type)
                }
                continuation.resume(true)
            } else {
                Timber.w(privacyRuleFailureDiagnostic(type, error?.code, response))
                continuation.resume(false)
            }
        }
        continuation.invokeOnCancellation { connectionsManager.cancelRequest(requestId, true) }
    }

    private fun disableContactsSync(account: Int) {
        val userConfig = UserConfig.getInstance(account)
        if (!userConfig.syncContacts) return
        userConfig.syncContacts = false
        userConfig.saveConfig(false)
    }

    private fun showResult(fragment: BaseFragment, progress: AlertDialog, messageRes: Int, success: Boolean) {
        progress.dismiss()
        val factory = if (BulletinFactory.canShowBulletin(fragment)) BulletinFactory.of(fragment) else BulletinFactory.global()
        val message = LocaleController.getString(messageRes)
        val bulletin = if (success) factory.createSuccessBulletin(message) else factory.createErrorBulletin(message)
        bulletin.show()
    }
}
