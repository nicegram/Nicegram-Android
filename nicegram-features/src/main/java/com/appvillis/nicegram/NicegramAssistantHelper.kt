package com.appvillis.nicegram

import android.content.Context
import com.appvillis.core_domain.entry.specialoffer.PremiumSpecialOfferEntry
import com.appvillis.core_domain.entry.specialoffer.SpecialOfferEntry
import com.appvillis.core_domain.usecase.call
import com.appvillis.core_domain.usecase.placement.GetChatPlacementsUseCase
import dagger.hilt.EntryPoints
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.function.Consumer

object NicegramAssistantHelper {
    private fun entryPoint(context: Context) = EntryPoints.get(context.applicationContext, NicegramAssistantEntryPoint::class.java)

    fun getSpecialOffer(context: Context?): SpecialOfferEntry? {
        context ?: return null
        val ep = entryPoint(context)
        return ep.getUnseenMainSpecialOfferUseCase()(ep.appSessionControlUseCase().appSessionNumber)
    }

    fun findSpecialOffer(context: Context, id: Int): SpecialOfferEntry? =
        entryPoint(context).findSpecialOfferUseCase()(id)

    fun getPossibleChatPlacements(context: Context, isRestricted: Boolean) =
        entryPoint(context).getChatPlacementsUseCase()(GetChatPlacementsUseCase.Params(isRestricted))

    fun getEsimSplashData(context: Context) = entryPoint(context).aiChatRemoteConfigRepo().esimSplashData

    fun isTelegramSessionEnabled(context: Context): Boolean =
        entryPoint(context).isTelegramSessionEnabledUseCase().call()

    fun findPremiumSpecialOffer(context: Context?, onFound: Consumer<PremiumSpecialOfferEntry>) {
        context ?: return
        val ep = entryPoint(context)
        ep.appScope().launch(CoroutineExceptionHandler { _, throwable -> Timber.e(throwable) }) {
            val offer = ep.getPremiumSpecialOfferUseCase()(ep.nicegramSessionCounter().sessionsCount) ?: return@launch
            withContext(ep.dispatchersProvider().main()) { onFound.accept(offer) }
        }
    }
}
