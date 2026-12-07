package app.nicegram.ui.settings

import androidx.compose.runtime.Immutable

internal interface NicegramSettingsContract {

    @Immutable
    data class UiState(
        val doubleBottomVisible: Boolean = true,
        val doubleBottomEnabled: Boolean = false,
        val nicegramCallsVisible: Boolean = false,
        val maxAccountsEnabled: Boolean = false,
        val showContactsTab: Boolean = false,
        val textCleanupEnabled: Boolean = false,
        val transcriptionModel: String = "",
        val showKeywordsForFolder: Boolean = false,
        val adsGramPinAvailable: Boolean = false,
        val adsGramPinEnabled: Boolean = false,
        val pinnedChats: List<PinnedChatUiState> = emptyList(),
        val startWithRearCamera: Boolean = false,
        val downloadVideosToGallery: Boolean = false,
        val hidePhoneNumber: Boolean = false,
        val showNicegramButtonInChat: Boolean = false,
        val showAiShortcutsInChat: Boolean = false,
        val showProfileId: Boolean = false,
        val showRegistrationDate: Boolean = false,
        val showHiddenChats: Boolean = false,
        val quickTranslateButton: Boolean = false,
        val shareBots: Boolean = false,
        val shareChannels: Boolean = false,
        val shareStickers: Boolean = false,
    )

    @Immutable
    data class PinnedChatUiState(
        val id: String,
        val title: String,
        val enabled: Boolean,
    )

    sealed interface Actions {
        data object OnBackClick : Actions
        data object OnUnblockGuideClick : Actions
        data object OnAccountPrivacyClick : Actions
        data object OnDoubleBottomClick : Actions
        data object OnNicegramCallsClick : Actions
        data object OnMaxAccountsClick : Actions
        data object OnShowContactsTabClick : Actions
        data object OnTextCleanupClick : Actions
        data object OnTranscriptionModelClick : Actions
        data object OnShowKeywordsForFolderClick : Actions
        data object OnAdsGramPinClick : Actions
        data class OnPinnedChatClick(val id: String) : Actions
        data object OnStartWithRearCameraClick : Actions
        data object OnDownloadVideosToGalleryClick : Actions
        data object OnHidePhoneNumberClick : Actions
        data object OnQuickRepliesClick : Actions
        data object OnImportAccountsClick : Actions
        data object OnExportAccountsClick : Actions
        data object OnShowNicegramButtonInChatClick : Actions
        data object OnShowAiShortcutsInChatClick : Actions
        data object OnShowProfileIdClick : Actions
        data object OnShowRegistrationDateClick : Actions
        data object OnShowHiddenChatsClick : Actions
        data object OnQuickTranslateButtonClick : Actions
        data object OnIgnoredLanguagesClick : Actions
        data object OnShareBotsClick : Actions
        data object OnShareChannelsClick : Actions
        data object OnShareStickersClick : Actions
    }
}
