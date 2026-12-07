package app.nicegram.bridge

import app.nicegram.bridge.att.AttChatListPeersProviderImpl
import app.nicegram.bridge.att.AttPeerUsernameResolverImpl
import app.nicegram.bridge.calls.CallAvatarUiImpl
import app.nicegram.bridge.calls.CallVideoUiImpl
import app.nicegram.bridge.calls.TgCallsBridgeImpl
import app.nicegram.bridge.calls.TgPushTokenBridgeImpl
import app.nicegram.bridge.calls.TgWebRtcBridgeImpl
import com.appvillis.core_domain.bridge.TgAppLockBridge
import com.appvillis.core_domain.bridge.TgCallsBridge
import com.appvillis.core_domain.bridge.TgChatExportBridge
import com.appvillis.core_domain.bridge.TgContactsBridge
import com.appvillis.core_domain.bridge.TgDataSharingBridge
import com.appvillis.core_domain.bridge.TgMessagesHistoryBridge
import com.appvillis.core_domain.bridge.TgNavigationBridge
import com.appvillis.core_domain.bridge.TgPushTokenBridge
import com.appvillis.core_domain.bridge.TgUserBridge
import com.appvillis.core_domain.bridge.TgWebRtcBridge
import com.appvillis.core_ui.contract.calls.CallAvatarUi
import com.appvillis.core_ui.contract.calls.CallVideoUi
import com.appvillis.core_network.UserLocaleProvider
import com.appvillis.core_ui.domain.TgImagesLoader
import com.appvillis.feature_attention_economy.bridge.AttChatListPeersProvider
import com.appvillis.feature_attention_economy.bridge.AttPeerUsernameResolver
import com.appvillis.feature_auth.domain.TelegramBotBridge
import com.appvillis.feature_keywords.domain.KeywordsSearchRetriever
import com.appvillis.feature_telegram_session.api.TgLoginBridge
import com.appvillis.feature_user_activities.domain.UserCommonGroupsMessagesRetriever
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.telegram.messenger.LocaleController
import java.util.Locale
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object TgBridgeModule {
    @Provides
    @Singleton
    fun provideUserLocaleProvider(): UserLocaleProvider = object : UserLocaleProvider {
        override val lang: String?
            get() = try {
                LocaleController.getInstance().currentLocale?.language
            } catch (e: Exception) {
                Locale.getDefault().language
            } catch (e: UnsatisfiedLinkError) {
                Locale.getDefault().language
            }
    }

    @Provides
    @Singleton
    fun provideTelegramBotBridge(): TelegramBotBridge = TelegramBotBridgeImpl()

    @Provides
    @Singleton
    fun provideAttChatListPeersProvider(): AttChatListPeersProvider = AttChatListPeersProviderImpl()

    @Provides
    @Singleton
    fun provideAttPeerUsernameResolver(): AttPeerUsernameResolver = AttPeerUsernameResolverImpl()

    @Provides
    @Singleton
    fun provideKeywordsSearchRetriever(): KeywordsSearchRetriever = KeywordsSearchRetrieverImpl()

    @Provides
    @Singleton
    fun provideTgImagesLoader(): TgImagesLoader = TgImagesLoaderImpl()

    @Provides
    @Singleton
    fun provideUserCommonGroupsMessagesRetriever(): UserCommonGroupsMessagesRetriever =
        UserCommonGroupsMessagesRetrieverImpl()

    @Provides
    @Singleton
    fun provideTgLoginBridge(): TgLoginBridge = TgLoginBridgeImpl()
}

@Module
@InstallIn(SingletonComponent::class)
interface TgBridgeBindsModule {

    @Binds
    @Singleton
    fun bindTgUserBridge(impl: TgUserBridgeImpl): TgUserBridge

    @Binds
    @Singleton
    fun bindTgNavigationBridge(impl: TgNavigationBridgeImpl): TgNavigationBridge

    @Binds
    @Singleton
    fun bindTgAppLockBridge(impl: TgAppLockBridgeImpl): TgAppLockBridge

    @Binds
    @Singleton
    fun bindTgChatExportBridge(impl: TgChatExportBridgeImpl): TgChatExportBridge

    @Binds
    @Singleton
    fun bindTgDataSharingBridge(impl: TgDataSharingBridgeImpl): TgDataSharingBridge

    @Binds
    @Singleton
    fun bindTgMessagesHistoryBridge(impl: TgMessagesHistoryBridgeImpl): TgMessagesHistoryBridge

    @Binds
    @Singleton
    fun bindTgContactsBridge(impl: TgContactsBridgeImpl): TgContactsBridge

    @Binds
    @Singleton
    fun bindTgCallsBridge(impl: TgCallsBridgeImpl): TgCallsBridge

    @Binds
    @Singleton
    fun bindTgPushTokenBridge(impl: TgPushTokenBridgeImpl): TgPushTokenBridge

    @Binds
    @Singleton
    fun bindTgWebRtcBridge(impl: TgWebRtcBridgeImpl): TgWebRtcBridge

    @Binds
    @Singleton
    fun bindCallVideoUi(impl: CallVideoUiImpl): CallVideoUi

    @Binds
    @Singleton
    fun bindCallAvatarUi(impl: CallAvatarUiImpl): CallAvatarUi
}