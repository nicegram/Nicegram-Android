package app.nicegram.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.nicegram.ui.settings.NicegramSettingsContract.Actions
import app.nicegram.ui.settings.NicegramSettingsContract.PinnedChatUiState
import app.nicegram.ui.settings.NicegramSettingsContract.UiState
import com.appvillis.core_ui.compose.settings.SettingsActionRow
import com.appvillis.core_ui.compose.settings.SettingsSection
import com.appvillis.core_ui.compose.settings.SettingsToolbar
import com.appvillis.core_ui.compose.settings.SettingsSwitchRow
import com.appvillis.core_ui.styles.NicegramTheme
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R

private const val ADS_GRAM_PIN_TITLE = "adsgram"

@Composable
internal fun NicegramSettingsContent(
    uiState: UiState,
    modifier: Modifier = Modifier,
    handleAction: (Actions) -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(NicegramTheme.colorScheme.backgroundProfilePrimary)
    ) {
        SettingsToolbar(
            title = localized(R.string.NicegramSettings),
            onBackClick = { handleAction(Actions.OnBackClick) },
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SettingsSection {
                item { SettingsActionRow(title = localized(R.string.NicegramUnblockGuide), onClick = { handleAction(Actions.OnUnblockGuideClick) }) }
            }

            AccountSection(uiState, handleAction)

            SettingsSection(header = localized(R.string.TopicsLayoutTabs)) {
                item { SettingsSwitchRow(title = localized(R.string.NicegramShowContactsTab), checked = uiState.showContactsTab, onClick = { handleAction(Actions.OnShowContactsTabClick) }) }
            }

            TranscriptionSection(uiState, handleAction)

            SettingsSection(header = localized(R.string.NicegramSettings_FoldersHeader)) {
                item { SettingsSwitchRow(title = localized(R.string.NgKeywords_ShowKeywords), checked = uiState.showKeywordsForFolder, onClick = { handleAction(Actions.OnShowKeywordsForFolderClick) }) }
            }

            PinnedChatsSection(uiState, handleAction)

            SettingsSection(header = localized(R.string.NicegramSettings_RoundVideosHeader)) {
                item { SettingsSwitchRow(title = localized(R.string.NicegramStartWithRearCamera), checked = uiState.startWithRearCamera, onClick = { handleAction(Actions.OnStartWithRearCameraClick) }) }
                item { SettingsSwitchRow(title = localized(R.string.NicegramDownloadVideosToGallery), checked = uiState.downloadVideosToGallery, onClick = { handleAction(Actions.OnDownloadVideosToGalleryClick) }) }
            }

            SettingsSection(
                header = localized(R.string.NotificationsOther),
                footer = localized(R.string.NicegramHidePhoneNumberDesc),
            ) {
                item { SettingsSwitchRow(title = localized(R.string.NicegramHidePhoneNumber), checked = uiState.hidePhoneNumber, onClick = { handleAction(Actions.OnHidePhoneNumberClick) }) }
            }

            SettingsSection {
                item { SettingsActionRow(title = localized(R.string.QuickReplies), onClick = { handleAction(Actions.OnQuickRepliesClick) }) }
            }

            SettingsSection(header = localized(R.string.Ng_AccountsExport_Accounts)) {
                item { SettingsActionRow(title = localized(R.string.Ng_AccountsExport_ImportFromFile), onClick = { handleAction(Actions.OnImportAccountsClick) }) }
                item { SettingsActionRow(title = localized(R.string.Ng_AccountsExport_ExportAsFile), onClick = { handleAction(Actions.OnExportAccountsClick) }) }
            }

            ChatTogglesSection(uiState, handleAction)

            SettingsSection {
                item { SettingsSwitchRow(title = localized(R.string.NicegramQuickTranslateButton), checked = uiState.quickTranslateButton, onClick = { handleAction(Actions.OnQuickTranslateButtonClick) }) }
                item { SettingsActionRow(title = localized(R.string.NicegramIgnoredLanguages), onClick = { handleAction(Actions.OnIgnoredLanguagesClick) }) }
            }

            SettingsSection(footer = localized(R.string.NicegramShareChannelInfoDesc)) {
                item { SettingsSwitchRow(title = localized(R.string.NicegramShareBotsInfo), checked = uiState.shareBots, onClick = { handleAction(Actions.OnShareBotsClick) }) }
                item { SettingsSwitchRow(title = localized(R.string.NicegramShareChannelInfo), checked = uiState.shareChannels, onClick = { handleAction(Actions.OnShareChannelsClick) }) }
                item { SettingsSwitchRow(title = localized(R.string.NicegramShareStickersInfo), checked = uiState.shareStickers, onClick = { handleAction(Actions.OnShareStickersClick) }) }
            }
        }
    }
}

@Composable
private fun AccountSection(uiState: UiState, handleAction: (Actions) -> Unit) {
    val privacyTitle = localized(R.string.NicegramSettings_AccountPrivacy_Button)
    val doubleBottomTitle = localized(R.string.NicegramDoubleBottom)
    val doubleBottomSubtitle = localized(R.string.NicegramDoubleBottomDesc)
    val callsTitle = localized(R.string.NgCalls_Settings_Title)
    val maxAccountsTitle = localized(R.string.NicegramMaxAccount_IncreaseTo)
    val maxAccountsSubtitle = localized(R.string.NicegramMaxAccount_Default)
    SettingsSection(header = localized(R.string.NicegramSettings_AccountHeader)) {
        item { SettingsActionRow(title = privacyTitle, onClick = { handleAction(Actions.OnAccountPrivacyClick) }) }
        if (uiState.doubleBottomVisible) {
            item {
                SettingsSwitchRow(
                    title = doubleBottomTitle,
                    subtitle = doubleBottomSubtitle,
                    checked = uiState.doubleBottomEnabled,
                    onClick = { handleAction(Actions.OnDoubleBottomClick) },
                )
            }
        }
        if (uiState.nicegramCallsVisible) {
            item { SettingsActionRow(title = callsTitle, onClick = { handleAction(Actions.OnNicegramCallsClick) }) }
        }
        item {
            SettingsSwitchRow(
                title = maxAccountsTitle,
                subtitle = maxAccountsSubtitle,
                checked = uiState.maxAccountsEnabled,
                onClick = { handleAction(Actions.OnMaxAccountsClick) },
            )
        }
    }
}

@Composable
private fun TranscriptionSection(uiState: UiState, handleAction: (Actions) -> Unit) {
    val cleanupTitle = localized(R.string.VoiceInput_TextCleanup)
    val cleanupSubtitle = localized(R.string.VoiceInput_TextCleanupDesc)
    val modelTitle = localized(R.string.VoiceInput_Model)
    SettingsSection(header = localized(R.string.VoiceInput_TranscriptionSection)) {
        item {
            SettingsSwitchRow(
                title = cleanupTitle,
                subtitle = cleanupSubtitle,
                checked = uiState.textCleanupEnabled,
                onClick = { handleAction(Actions.OnTextCleanupClick) },
            )
        }
        item {
            SettingsActionRow(
                title = modelTitle,
                value = uiState.transcriptionModel,
                onClick = { handleAction(Actions.OnTranscriptionModelClick) },
            )
        }
    }
}

@Composable
private fun PinnedChatsSection(uiState: UiState, handleAction: (Actions) -> Unit) {
    if (!uiState.adsGramPinAvailable && uiState.pinnedChats.isEmpty()) return
    SettingsSection(header = localized(R.string.Nicegram_PinSection)) {
        if (uiState.adsGramPinAvailable) {
            item {
                SettingsSwitchRow(
                    title = ADS_GRAM_PIN_TITLE,
                    checked = uiState.adsGramPinEnabled,
                    onClick = { handleAction(Actions.OnAdsGramPinClick) },
                )
            }
        }
        uiState.pinnedChats.forEach { pin ->
            item {
                SettingsSwitchRow(
                    title = pin.title,
                    checked = pin.enabled,
                    onClick = { handleAction(Actions.OnPinnedChatClick(pin.id)) },
                )
            }
        }
    }
}

@Composable
private fun ChatTogglesSection(uiState: UiState, handleAction: (Actions) -> Unit) {
    val ngButtonTitle = localized(R.string.NicegramShowNgBtnInChats)
    val aiShortcutsTitle = localized(R.string.AiShortcuts_ShowInChat)
    val profileIdTitle = localized(R.string.NicegramShowProfileId)
    val regDateTitle = localized(R.string.NicegramShowRegistrationDate)
    val hiddenChatsTitle = localized(R.string.NicegramShowHiddenChats)
    SettingsSection {
        item { SettingsSwitchRow(title = ngButtonTitle, checked = uiState.showNicegramButtonInChat, onClick = { handleAction(Actions.OnShowNicegramButtonInChatClick) }) }
        item { SettingsSwitchRow(title = aiShortcutsTitle, checked = uiState.showAiShortcutsInChat, onClick = { handleAction(Actions.OnShowAiShortcutsInChatClick) }) }
        item { SettingsSwitchRow(title = profileIdTitle, checked = uiState.showProfileId, onClick = { handleAction(Actions.OnShowProfileIdClick) }) }
        item { SettingsSwitchRow(title = regDateTitle, checked = uiState.showRegistrationDate, onClick = { handleAction(Actions.OnShowRegistrationDateClick) }) }
        item { SettingsSwitchRow(title = hiddenChatsTitle, checked = uiState.showHiddenChats, onClick = { handleAction(Actions.OnShowHiddenChatsClick) }) }
    }
}

@Composable
private fun localized(@StringRes id: Int): String =
    if (LocalInspectionMode.current) stringResource(id) else LocaleController.getString(id)

private val previewState = UiState(
    nicegramCallsVisible = true,
    showContactsTab = true,
    textCleanupEnabled = true,
    transcriptionModel = "Whisper",
    adsGramPinAvailable = true,
    adsGramPinEnabled = true,
    pinnedChats = listOf(PinnedChatUiState(id = "news", title = "Nicegram News", enabled = false)),
    showNicegramButtonInChat = true,
    shareChannels = true,
)

@Preview(showBackground = true, heightDp = 2400)
@Composable
private fun NicegramSettingsLightPreview() {
    NicegramTheme(darkTheme = false) {
        NicegramSettingsContent(uiState = previewState, handleAction = {})
    }
}

@Preview(showBackground = true, heightDp = 2400)
@Composable
private fun NicegramSettingsDarkPreview() {
    NicegramTheme(darkTheme = true) {
        NicegramSettingsContent(uiState = previewState, handleAction = {})
    }
}
