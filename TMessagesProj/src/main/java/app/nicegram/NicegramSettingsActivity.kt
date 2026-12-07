package app.nicegram

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nicegram.ui.settings.NicegramSettingsContent
import app.nicegram.ui.settings.NicegramSettingsContract.Actions
import app.nicegram.ui.settings.NicegramSettingsContract.PinnedChatUiState
import app.nicegram.ui.settings.NicegramSettingsContract.UiState
import com.appvillis.assistant_core.navigation.telegram.ResultSubscription
import com.appvillis.core_domain.entry.placement.PinnedChatsPlacementEntry
import com.appvillis.core_navigation.CallsRoute
import com.appvillis.core_ui.styles.AppColors
import com.appvillis.core_ui.styles.NicegramTheme
import com.appvillis.core_ui.util.withNightMode
import com.appvillis.feature_account_export.domain.Account
import com.appvillis.feature_ai_shortcuts.AiShortcutsEntryPoint
import com.appvillis.feature_nicegram_client.HiddenChatsHelper
import com.appvillis.feature_nicegram_client.NicegramClientHelper
import com.appvillis.feature_nicegram_client.NicegramConsts
import com.appvillis.nicegram.NicegramAdsGramHelper
import com.appvillis.nicegram.NicegramCallsHelper
import com.appvillis.nicegram.NicegramPinChatsPlacementHelper
import com.appvillis.nicegram.NicegramPrefs
import dagger.hilt.EntryPoints
import kotlinx.coroutines.flow.MutableStateFlow
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.messenger.SharedConfig
import org.telegram.messenger.UserConfig
import org.telegram.messenger.browser.Browser
import org.telegram.ui.ActionBar.ActionBar
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.ActionBar.ThemeDescription
import org.telegram.ui.Components.AlertsCreator
import org.telegram.ui.PasscodeActivity
import org.telegram.ui.RestrictedLanguagesSelectActivity
import kotlin.time.Duration.Companion.milliseconds

class NicegramSettingsActivity : BaseFragment() {

    private val uiState = MutableStateFlow(UiState())
    private var darkTheme by mutableStateOf(Theme.isCurrentThemeDark())

    private var adsGramPinAvailable = false
    private var adsGramPinVisible = false
    private var nicegramCallsVisible = false
    private var pinnedPlacements: List<PinnedChatsPlacementEntry> = emptyList()

    private var exportAccountsSubscription: ResultSubscription? = null
    private var adsGramPinSubscription: ResultSubscription? = null
    private var nicegramCallsSubscription: ResultSubscription? = null

    private val appContext: Context get() = ApplicationLoader.applicationContext

    override fun onFragmentCreate(): Boolean {
        adsGramPinAvailable = NicegramAdsGramHelper.isFeatureEnabled(appContext)
        if (adsGramPinAvailable) {
            adsGramPinSubscription = NicegramAdsGramHelper.observePinVisible(appContext) { visible ->
                adsGramPinVisible = visible
                refreshState()
            }
        }
        nicegramCallsSubscription = NicegramCallsHelper.observeSettingsItemVisible(appContext) { visible ->
            nicegramCallsVisible = visible
            refreshState()
        }
        refreshState()
        return super.onFragmentCreate()
    }

    override fun onFragmentDestroy() {
        super.onFragmentDestroy()
        exportAccountsSubscription?.cancel()
        adsGramPinSubscription?.cancel()
        nicegramCallsSubscription?.cancel()
    }

    override fun createActionBar(context: Context): ActionBar? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun createView(context: Context): View {
        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
            setContent {
                val state by uiState.collectAsStateWithLifecycle()
                val topInset = with(LocalDensity.current) { AndroidUtilities.statusBarHeight.toDp() }
                val baseConfiguration = LocalConfiguration.current
                val dark = darkTheme
                val configuration = remember(baseConfiguration, dark) { baseConfiguration.withNightMode(dark) }
                CompositionLocalProvider(LocalConfiguration provides configuration) {
                    NicegramTheme(darkTheme = dark) {
                        NicegramSettingsContent(
                            uiState = state,
                            modifier = Modifier
                                .background(NicegramTheme.colorScheme.backgroundProfilePrimary)
                                .padding(top = topInset),
                            handleAction = ::handleAction,
                        )
                    }
                }
            }
        }
        fragmentView = object : FrameLayout(context) {
            override fun onTouchEvent(event: MotionEvent): Boolean = true
        }.apply { addView(composeView) }
        return fragmentView
    }

    override fun onResume() {
        super.onResume()
        darkTheme = Theme.isCurrentThemeDark()
        refreshState()
    }

    override fun isLightStatusBar(): Boolean = !Theme.isCurrentThemeDark()

    @Deprecated("Deprecated in Java")
    override fun isSupportEdgeToEdge(): Boolean = true

    override fun getNavigationBarColor(): Int = backgroundColor()

    override fun drawEdgeNavigationBar(): Boolean = false

    override fun getThemeDescriptions(): ArrayList<ThemeDescription> = arrayListOf(
        ThemeDescription(null, 0, null, null, null, { darkTheme = Theme.isCurrentThemeDark() }, Theme.key_windowBackgroundWhite),
    )

    private fun handleAction(action: Actions) {
        val activity = parentActivity ?: return
        when (action) {
            Actions.OnBackClick -> finishFragment()
            Actions.OnUnblockGuideClick -> Browser.openUrl(activity, NicegramConsts.UNBLOCK_URL)
            Actions.OnAccountPrivacyClick -> RecommendedPrivacyHelper.showApplyAlert(this)
            Actions.OnDoubleBottomClick -> onDoubleBottomClick(activity)
            Actions.OnNicegramCallsClick -> NgNavigation.open(activity, CallsRoute.Settings())
            Actions.OnMaxAccountsClick -> onMaxAccountsClick(activity)
            Actions.OnShowContactsTabClick -> toggleNicegramPref(NicegramPrefs.PREF_SHOW_CONTACTS_TAB, NicegramPrefs.PREF_SHOW_CONTACTS_TAB_DEFAULT)
            Actions.OnTextCleanupClick -> VoiceTranscribeHelper.setTextCleanupEnabled(!VoiceTranscribeHelper.isTextCleanupEnabled())
            Actions.OnTranscriptionModelClick -> presentFragment(VoiceTranscriptionNgFragment())
            Actions.OnShowKeywordsForFolderClick -> {
                PrefsHelper.setShowFoldersForKeywords(currentAccount, !PrefsHelper.getShowFoldersForKeywords(currentAccount))
                notificationCenter.postNotificationName(NotificationCenter.ngDialogFiltersUpdated)
            }
            Actions.OnAdsGramPinClick -> NicegramAdsGramHelper.setPinVisible(activity, !adsGramPinVisible)
            is Actions.OnPinnedChatClick -> pinnedPlacements.firstOrNull { it.id == action.id }?.let { placement ->
                val visible = !NicegramPinChatsPlacementHelper.isPinnedChatHidden(activity, placement)
                NicegramPinChatsPlacementHelper.setPinnedChatHidden(activity, placement.id, visible)
            }
            Actions.OnStartWithRearCameraClick -> toggleNicegramPref(NicegramPrefs.PREF_START_WITH_REAR_CAMERA, NicegramPrefs.PREF_START_WITH_REAR_CAMERA_DEFAULT)
            Actions.OnDownloadVideosToGalleryClick -> toggleNicegramPref(NicegramPrefs.PREF_DOWNLOAD_VIDEOS_TO_GALLERY, NicegramPrefs.PREF_DOWNLOAD_VIDEOS_TO_GALLERY_DEFAULT)
            Actions.OnHidePhoneNumberClick -> {
                toggleNicegramPref(NicegramPrefs.PREF_HIDE_PHONE_NUMBER, NicegramPrefs.PREF_HIDE_PHONE_NUMBER_DEFAULT)
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.mainUserInfoChanged)
            }
            Actions.OnQuickRepliesClick -> presentFragment(QuickRepliesNgFragment())
            Actions.OnImportAccountsClick -> onImportAccountsClick(activity)
            Actions.OnExportAccountsClick -> onExportAccountsClick(activity)
            Actions.OnShowNicegramButtonInChatClick ->
                PrefsHelper.setShowNgFloatingMenuInChat(currentAccount, !PrefsHelper.getShowNgFloatingMenuInChat(currentAccount))
            Actions.OnShowAiShortcutsInChatClick -> aiShortcuts().let { entryPoint ->
                val settings = entryPoint.getSettingsUseCase()().value
                entryPoint.updateSettingsUseCase()(settings.copy(showInChat = !settings.showInChat))
            }
            Actions.OnShowProfileIdClick -> toggleNicegramPref(NicegramPrefs.PREF_SHOW_PROFILE_ID, NicegramPrefs.PREF_SHOW_PROFILE_ID_DEFAULT)
            Actions.OnShowRegistrationDateClick -> toggleNicegramPref(NicegramPrefs.PREF_SHOW_REG_DATE, NicegramPrefs.PREF_SHOW_REG_DATE_DEFAULT)
            Actions.OnShowHiddenChatsClick -> HiddenChatsHelper.showHiddenChats = !HiddenChatsHelper.showHiddenChats
            Actions.OnQuickTranslateButtonClick ->
                PrefsHelper.enableQuickTranslateButton(currentAccount, !PrefsHelper.showQuickTranslateButton(currentAccount))
            Actions.OnIgnoredLanguagesClick -> presentFragment(RestrictedLanguagesSelectActivity())
            Actions.OnShareBotsClick -> NicegramClientHelper.preferences?.let { it.canShareBots = !it.canShareBots }
            Actions.OnShareChannelsClick -> NicegramClientHelper.preferences?.let { it.canShareChannels = !it.canShareChannels }
            Actions.OnShareStickersClick -> NicegramClientHelper.preferences?.let { it.canShareStickers = !it.canShareStickers }
        }
        refreshState()
    }

    private fun onDoubleBottomClick(activity: Context) {
        when {
            NicegramDoubleBottom.hasDbot() -> NicegramDoubleBottom.disableDbot(activity)
            SharedConfig.passcodeHash.isEmpty() || UserConfig.getActivatedAccountsCount() < 2 ->
                Toast.makeText(activity, LocaleController.getString(R.string.NicegramDoubleBottomDesc), Toast.LENGTH_LONG).show()
            else -> presentFragment(PasscodeActivity(PasscodeActivity.TYPE_SETUP_CODE, true), true)
        }
    }

    private fun onMaxAccountsClick(activity: Context) {
        val increase = PrefsHelper.getMaxAccountCount(activity) != NicegramPrefs.PREF_MAX_ACCOUNTS_MAX
        val count = if (increase) NicegramPrefs.PREF_MAX_ACCOUNTS_MAX else NicegramPrefs.PREF_MAX_ACCOUNTS_DEFAULT
        AlertsCreator.createSimpleAlert(
            activity,
            "",
            LocaleController.getString(if (increase) R.string.NicegramMaxAccount_IncreaseWarn else R.string.NicegramMaxAccount_ReduceWarn),
            LocaleController.getString(if (increase) R.string.NicegramMaxAccount_Increase else R.string.NicegramMaxAccount_Reduce),
            {
                PrefsHelper.setMaxAccountCount(activity, count)
                fragmentView?.postDelayed({ RebirthHelper.triggerRebirth(activity) }, REBIRTH_DELAY.inWholeMilliseconds)
            },
            resourceProvider,
        ).create().show()
    }

    private fun onImportAccountsClick(activity: Context) {
        AccountsExportHelper.pickFileAndImport { accounts, uri ->
            exportAccountsSubscription = NgNavigation.openExportAccounts(activity, accounts, true) { selected ->
                AccountsExportHelper.importAccountsAsync(activity as FragmentActivity, uri, selected, null)
            }
        }
    }

    private fun onExportAccountsClick(activity: Context) {
        val accounts = (0 until UserConfig.MAX_ACCOUNT_COUNT).mapNotNull { index ->
            val config = UserConfig.getInstance(index)
            if (!config.isClientActivated) return@mapNotNull null
            val user = config.currentUser
            val username = user.username
            val name = when {
                !username.isNullOrEmpty() -> "@$username"
                user.last_name == null -> user.first_name.trim()
                user.first_name == null -> user.last_name.trim()
                else -> "${user.first_name} ${user.last_name}"
            }
            Account(index, user.id.toString(), name, "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
        }
        exportAccountsSubscription = NgNavigation.openExportAccounts(activity, accounts, false) { selected ->
            AccountsExportHelper.exportAccountsAsync(activity as FragmentActivity, selected.map { it.n }, null)
        }
    }

    private fun toggleNicegramPref(key: String, default: Boolean) {
        val preferences = MessagesController.getNicegramSettings(currentAccount)
        preferences.edit().putBoolean(key, !preferences.getBoolean(key, default)).apply()
    }

    private fun aiShortcuts() = EntryPoints.get(ApplicationLoader.applicationContext, AiShortcutsEntryPoint::class.java)

    private fun refreshState() {
        val preferences = MessagesController.getNicegramSettings(currentAccount)
        val clientPreferences = NicegramClientHelper.preferences
        pinnedPlacements = NicegramPinChatsPlacementHelper.getPinChatsPlacements(appContext)
        uiState.value = UiState(
            doubleBottomVisible = !NicegramDoubleBottom.loggedToDbot,
            doubleBottomEnabled = NicegramDoubleBottom.hasDbot(),
            nicegramCallsVisible = nicegramCallsVisible,
            maxAccountsEnabled = PrefsHelper.getMaxAccountCount(appContext) == NicegramPrefs.PREF_MAX_ACCOUNTS_MAX,
            showContactsTab = preferences.getBoolean(NicegramPrefs.PREF_SHOW_CONTACTS_TAB, NicegramPrefs.PREF_SHOW_CONTACTS_TAB_DEFAULT),
            textCleanupEnabled = VoiceTranscribeHelper.isTextCleanupEnabled(),
            transcriptionModel = VoiceTranscribeHelper.getSelectedModelName().orEmpty(),
            showKeywordsForFolder = PrefsHelper.getShowFoldersForKeywords(currentAccount),
            adsGramPinAvailable = adsGramPinAvailable,
            adsGramPinEnabled = adsGramPinVisible,
            pinnedChats = pinnedPlacements.map { placement ->
                PinnedChatUiState(
                    id = placement.id,
                    title = placement.name,
                    enabled = !NicegramPinChatsPlacementHelper.isPinnedChatHidden(appContext, placement),
                )
            },
            startWithRearCamera = preferences.getBoolean(NicegramPrefs.PREF_START_WITH_REAR_CAMERA, NicegramPrefs.PREF_START_WITH_REAR_CAMERA_DEFAULT),
            downloadVideosToGallery = preferences.getBoolean(NicegramPrefs.PREF_DOWNLOAD_VIDEOS_TO_GALLERY, NicegramPrefs.PREF_DOWNLOAD_VIDEOS_TO_GALLERY_DEFAULT),
            hidePhoneNumber = preferences.getBoolean(NicegramPrefs.PREF_HIDE_PHONE_NUMBER, NicegramPrefs.PREF_HIDE_PHONE_NUMBER_DEFAULT),
            showNicegramButtonInChat = PrefsHelper.getShowNgFloatingMenuInChat(currentAccount),
            showAiShortcutsInChat = aiShortcuts().getSettingsUseCase()().value.showInChat,
            showProfileId = preferences.getBoolean(NicegramPrefs.PREF_SHOW_PROFILE_ID, NicegramPrefs.PREF_SHOW_PROFILE_ID_DEFAULT),
            showRegistrationDate = preferences.getBoolean(NicegramPrefs.PREF_SHOW_REG_DATE, NicegramPrefs.PREF_SHOW_REG_DATE_DEFAULT),
            showHiddenChats = HiddenChatsHelper.showHiddenChats,
            quickTranslateButton = PrefsHelper.showQuickTranslateButton(currentAccount),
            shareBots = clientPreferences?.canShareBots ?: false,
            shareChannels = clientPreferences?.canShareChannels ?: false,
            shareStickers = clientPreferences?.canShareStickers ?: false,
        )
    }

    companion object {
        private val REBIRTH_DELAY = 500.milliseconds

        @JvmStatic
        fun backgroundColor(): Int =
            (if (Theme.isCurrentThemeDark()) AppColors.ngDark else AppColors.ngLight).backgroundProfilePrimary.toArgb()
    }
}
