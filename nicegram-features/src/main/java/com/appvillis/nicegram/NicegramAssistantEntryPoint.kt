package com.appvillis.nicegram

import com.appvillis.core_domain.repository.user.UserRepository
import com.appvillis.core_domain.usecase.user.AppSessionControlUseCase
import com.appvillis.core_ui.domain.TgResourceProvider
import com.appvillis.feature_ai_chat.domain.AiChatRemoteConfigRepo
import com.appvillis.feature_ai_chat.domain.ClearDataUseCase
import com.appvillis.feature_attention_economy.domain.usecases.ClaimAdsUseCase
import com.appvillis.feature_attention_economy.domain.usecases.GetOngoingActionsUseCase
import com.appvillis.feature_auth.domain.CheckIfNeedToCompleteAutoLoginUseCase
import com.appvillis.feature_nicegram_assistant.domain.FindSpecialOfferUseCase
import com.appvillis.feature_nicegram_assistant.domain.GetUnseenMainSpecialOfferUseCase
import com.appvillis.core_domain.BillingManager
import com.appvillis.core_domain.usecase.billing.GetPremiumSpecialOfferUseCase
import com.appvillis.feature_nicegram_client.domain.CollectGroupInfoUseCase
import com.appvillis.feature_nicegram_client.domain.CompleteAppReviewerLoginUseCase
import com.appvillis.feature_nicegram_client.domain.IsAppReviewPhoneUseCase
import com.appvillis.feature_nicegram_client.domain.IsOnboardingShownUseCase
import com.appvillis.core_domain.usecase.appreview.SendAppReviewLoginTokenUseCase
import com.appvillis.core_domain.usecase.appreview.SetAppReviewerAttemptUseCase
import com.appvillis.feature_nicegram_client.domain.NicegramSessionCounter
import com.appvillis.feature_nicegram_client.domain.datasharing.usecases.ShareBotOnOpeningUseCase
import com.appvillis.feature_nicegram_client.domain.datasharing.usecases.ShareBotsPackUseCase
import com.appvillis.feature_nicegram_client.domain.datasharing.usecases.ShareStickersUseCase
import com.appvillis.core_domain.usecase.placement.GetChatPlacementsUseCase
import com.appvillis.core_common.DispatchersProvider
import com.appvillis.core_domain.usecase.telegramsession.IsNeedToShowTelegramSessionBackupUseCase
import com.appvillis.core_domain.usecase.telegramsession.IsSystemTelegramSessionUseCase
import com.appvillis.core_domain.usecase.telegramsession.IsTelegramSessionEnabledUseCase
import com.appvillis.core_domain.usecase.translate.TranslateTextUseCase
import com.appvillis.core_domain.usecase.placement.GetAllPinChatsPlacementsUseCase
import com.appvillis.core_domain.usecase.placement.IsPinChatsPlacementHiddenUseCase
import com.appvillis.core_domain.usecase.placement.SetPinChatsPlacementHiddenUseCase
import com.appvillis.core_domain.usecase.adsgram.GetAdsGramPinVisibilityUseCase
import com.appvillis.core_domain.usecase.adsgram.IsAdsGramFeatureEnabledUseCase
import com.appvillis.core_domain.usecase.adsgram.SetAdsGramPinVisibleUseCase
import com.appvillis.core_domain.usecase.calls.HandleNicegramCallPushUseCase
import com.appvillis.core_domain.usecase.calls.IsNicegramCallsAvailableUseCase
import com.appvillis.core_domain.usecase.calls.IsNicegramCallsEnabledUseCase
import com.appvillis.core_domain.usecase.calls.ObserveNicegramCallActiveUseCase
import com.appvillis.core_domain.usecase.calls.ShouldShowConferenceCallIntroUseCase
import com.appvillis.core_domain.usecase.calls.ShouldShowNicegramCallIntroUseCase
import com.appvillis.core_domain.usecase.calls.SyncCallsPushTokenUseCase
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope

@EntryPoint
@InstallIn(SingletonComponent::class)
interface NicegramAssistantEntryPoint {
    //region common
    fun appScope(): CoroutineScope
    fun dispatchersProvider(): DispatchersProvider
    fun tgResourceProvider(): TgResourceProvider
    fun nicegramSessionCounter(): NicegramSessionCounter
    fun appSessionControlUseCase(): AppSessionControlUseCase
    fun getChatPlacementsUseCase(): GetChatPlacementsUseCase
    fun getAllPinChatsPlacementsUseCase(): GetAllPinChatsPlacementsUseCase
    fun isPinChatsPlacementHiddenUseCase(): IsPinChatsPlacementHiddenUseCase
    fun setPinChatsPlacementHiddenUseCase(): SetPinChatsPlacementHiddenUseCase
    fun isAdsGramFeatureEnabledUseCase(): IsAdsGramFeatureEnabledUseCase
    fun getAdsGramPinVisibilityUseCase(): GetAdsGramPinVisibilityUseCase
    fun setAdsGramPinVisibleUseCase(): SetAdsGramPinVisibleUseCase
    fun isNicegramCallsAvailableUseCase(): IsNicegramCallsAvailableUseCase
    fun isNicegramCallsEnabledUseCase(): IsNicegramCallsEnabledUseCase
    fun observeNicegramCallActiveUseCase(): ObserveNicegramCallActiveUseCase
    fun shouldShowNicegramCallIntroUseCase(): ShouldShowNicegramCallIntroUseCase
    fun handleNicegramCallPushUseCase(): HandleNicegramCallPushUseCase
    fun syncCallsPushTokenUseCase(): SyncCallsPushTokenUseCase
    fun shouldShowConferenceCallIntroUseCase(): ShouldShowConferenceCallIntroUseCase
    fun userRepository(): UserRepository
    fun collectGroupInfoUseCase(): CollectGroupInfoUseCase
    fun shareBotOnOpeningUseCase(): ShareBotOnOpeningUseCase
    fun shareBotsPackUseCase(): ShareBotsPackUseCase
    fun shareStickersUseCase(): ShareStickersUseCase
    fun isAppReviewPhoneUseCase(): IsAppReviewPhoneUseCase
    fun completeAppReviewerLoginUseCase(): CompleteAppReviewerLoginUseCase
    fun isOnboardingShownUseCase(): IsOnboardingShownUseCase
    fun sendAppReviewLoginTokenUseCase(): SendAppReviewLoginTokenUseCase
    fun setAppReviewerAttemptUseCase(): SetAppReviewerAttemptUseCase
    fun getOngoingActionsUseCase(): GetOngoingActionsUseCase
    fun claimAdsUseCase(): ClaimAdsUseCase
    fun isTelegramSessionEnabledUseCase(): IsTelegramSessionEnabledUseCase
    fun isNeedToShowTelegramSessionBackupUseCase(): IsNeedToShowTelegramSessionBackupUseCase
    fun isSystemTelegramSessionUseCase(): IsSystemTelegramSessionUseCase
    // end region

    // region special offer
    fun getUnseenMainSpecialOfferUseCase(): GetUnseenMainSpecialOfferUseCase
    fun findSpecialOfferUseCase(): FindSpecialOfferUseCase
    // end region

    // region billing
    fun billingManager(): BillingManager
    fun getPremiumSpecialOfferUseCase(): GetPremiumSpecialOfferUseCase
    // end region

    // region ai
    fun clearDataUseCase(): ClearDataUseCase
    fun aiChatRemoteConfigRepo(): AiChatRemoteConfigRepo
    // end region
    fun checkIfNeedToCompleteAutoLoginUseCase(): CheckIfNeedToCompleteAutoLoginUseCase
    fun translateTextUseCase(): TranslateTextUseCase
}
