package com.appvillis.nicegram

import android.content.Context
import com.appvillis.assistant_core.navigation.telegram.ResultCallback
import com.appvillis.assistant_core.navigation.telegram.ResultSubscription
import com.appvillis.core_domain.usecase.call
import dagger.hilt.EntryPoints
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus

object NicegramAdsGramHelper {
    private fun entryPoint(context: Context) = EntryPoints
        .get(context.applicationContext, NicegramAssistantEntryPoint::class.java)

    fun isFeatureEnabled(context: Context): Boolean =
        entryPoint(context).isAdsGramFeatureEnabledUseCase().call()

    fun observePinVisible(context: Context, onChange: ResultCallback<Boolean>): ResultSubscription {
        val entryPoint = entryPoint(context)
        val job = entryPoint.getAdsGramPinVisibilityUseCase().call()
            .onEach { onChange.onResult(it) }
            .launchIn(entryPoint.appScope() + entryPoint.dispatchersProvider().main())
        return ResultSubscription { job.cancel() }
    }

    fun setPinVisible(context: Context, visible: Boolean) {
        val entryPoint = entryPoint(context)
        entryPoint.appScope().launch { entryPoint.setAdsGramPinVisibleUseCase()(visible) }
    }
}
