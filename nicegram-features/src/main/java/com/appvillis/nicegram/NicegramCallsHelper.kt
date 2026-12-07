package com.appvillis.nicegram

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.appvillis.assistant_core.navigation.NavigatorEntryPoint
import com.appvillis.assistant_core.navigation.telegram.ResultCallback
import com.appvillis.assistant_core.navigation.telegram.ResultSubscription
import com.appvillis.core_domain.usecase.call
import com.appvillis.core_navigation.CallsRoute
import com.appvillis.feature_calls.R
import com.appvillis.feature_calls.api.NicegramCallBarView
import com.appvillis.feature_calls.api.NicegramCallServiceLauncher
import dagger.hilt.EntryPoints
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import timber.log.Timber
import java.util.function.IntConsumer
import java.util.function.IntSupplier

object NicegramCallsHelper {
    private const val PUSH_KEY_TYPE = "type"
    private const val PUSH_TYPE_VOIP = "voip"

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable -> Timber.e(throwable) }

    private fun entryPoint(context: Context) = EntryPoints
        .get(context.applicationContext, NicegramAssistantEntryPoint::class.java)

    fun observeSettingsItemVisible(context: Context, onChange: ResultCallback<Boolean>): ResultSubscription {
        val entryPoint = entryPoint(context)
        val job = entryPoint.isNicegramCallsAvailableUseCase().call()
            .onEach { onChange.onResult(it) }
            .launchIn(entryPoint.appScope() + entryPoint.dispatchersProvider().main())
        return ResultSubscription { job.cancel() }
    }

    fun isProfileCallVisible(context: Context): Boolean =
        entryPoint(context).isNicegramCallsEnabledUseCase().call()

    fun isNicegramCallActive(context: Context): Boolean =
        entryPoint(context).observeNicegramCallActiveUseCase().call().value

    fun onPushMessage(context: Context, data: Map<String, String>): Boolean {
        if (data[PUSH_KEY_TYPE] != PUSH_TYPE_VOIP) return false
        val appContext = context.applicationContext
        val entryPoint = entryPoint(appContext)
        entryPoint.appScope().launch(entryPoint.dispatchersProvider().main() + exceptionHandler) {
            if (entryPoint.handleNicegramCallPushUseCase()(data)) NicegramCallServiceLauncher.start(appContext)
        }
        return true
    }

    fun onNewPushToken(context: Context) {
        val entryPoint = entryPoint(context)
        entryPoint.appScope().launch(exceptionHandler) {
            entryPoint.syncCallsPushTokenUseCase().call()
        }
    }

    fun profileCallTitle(context: Context): String = context.getString(R.string.NgCalls_Settings_Title)

    fun profileConferenceCallTitle(context: Context): String =
        context.getString(R.string.NgCalls_PeerInfo_ConferenceCallButton)

    fun openConferenceCall(context: Context, telegramId: Long, name: String) {
        val appContext = context.applicationContext
        val entryPoint = entryPoint(appContext)
        val navigator = EntryPoints.get(appContext, NavigatorEntryPoint::class.java).appNavigator()
        entryPoint.appScope().launch(entryPoint.dispatchersProvider().main()) {
            val showIntro = try {
                entryPoint.shouldShowConferenceCallIntroUseCase().call()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e)
                false
            }
            val route = if (showIntro) {
                CallsRoute.ConferenceIntro(telegramId = telegramId, name = name)
            } else {
                CallsRoute.ConferenceCall(telegramId = telegramId, name = name)
            }
            navigator.navigate(route)
        }
    }

    fun openCall(context: Context, telegramId: Long, name: String) {
        val appContext = context.applicationContext
        val entryPoint = entryPoint(appContext)
        val navigator = EntryPoints.get(appContext, NavigatorEntryPoint::class.java).appNavigator()
        entryPoint.appScope().launch(entryPoint.dispatchersProvider().main()) {
            val showIntro = try {
                entryPoint.shouldShowNicegramCallIntroUseCase().call()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e)
                true
            }
            val route = if (showIntro) {
                CallsRoute.Intro(telegramId = telegramId, name = name, needInvite = false)
            } else {
                CallsRoute.Call(telegramId = telegramId, name = name)
            }
            navigator.navigate(route)
        }
    }

    fun attachCallBar(root: FrameLayout, content: View, topInset: IntSupplier) {
        val bar = NicegramCallBarView(root.context)
        bar.setTopInset(topInset.asInt)
        bar.onContentHeightChanged = IntConsumer { height ->
            content.post {
                val params = content.layoutParams as? ViewGroup.MarginLayoutParams ?: return@post
                if (params.topMargin != height) {
                    params.topMargin = height
                    content.layoutParams = params
                }
            }
        }
        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> bar.setTopInset(topInset.asInt) }
        root.addView(
            bar,
            root.indexOfChild(content) + 1,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP),
        )
    }
}
