package com.appvillis.nicegram

import android.content.Context
import com.appvillis.assistant_core.navigation.NavigatorEntryPoint
import com.appvillis.core_domain.entry.translate.TranslationResultEntry
import com.appvillis.core_domain.usecase.translate.TranslateTextUseCase
import com.appvillis.core_navigation.Navigator
import com.appvillis.core_navigation.RouteResult
import com.appvillis.core_navigation.TranslateRoute
import com.appvillis.core_navigation.args.TranslateDownloadResult
import dagger.hilt.EntryPoints
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.UUID

object NicegramTranslator {

    fun applyTranslationToMessage(msg: String, translation: String): String {
        return "$msg\r\n\r\n💬 GTranslate\r\n$translation"
    }

    fun translate(
        context: Context,
        text: String,
        toLanguage: String,
        callback: (translatedText: String?) -> Unit,
    ) {
        val appContext = context.applicationContext
        val entryPoint = EntryPoints.get(appContext, NicegramAssistantEntryPoint::class.java)
        val navigator = EntryPoints.get(appContext, NavigatorEntryPoint::class.java).appNavigator()
        val useCase = entryPoint.translateTextUseCase()
        val param = TranslateTextUseCase.Param(text, toLanguage)
        entryPoint.appScope().launch(entryPoint.dispatchersProvider().main()) {
            val translation = try {
                when (val result = useCase(param)) {
                    is TranslationResultEntry.Translated -> result.text
                    is TranslationResultEntry.NeedsDownload ->
                        if (downloadLanguages(navigator, result)) translatedText(useCase(param)) else null
                    TranslationResultEntry.Unavailable -> null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e)
                null
            }
            callback(translation)
        }
    }

    private suspend fun downloadLanguages(
        navigator: Navigator,
        result: TranslationResultEntry.NeedsDownload,
    ): Boolean {
        val requestKey = "${TranslateRoute.DOWNLOAD_LANGUAGE_REQUEST_KEY}_${UUID.randomUUID()}"
        navigator.navigate(
            TranslateRoute.DownloadLanguage(
                languages = result.languages,
                approxSizeMb = result.approxSizeMb,
                requestKey = requestKey,
            )
        )
        val routeResult = navigator.results(requestKey).first()
        return routeResult is RouteResult.Value && routeResult.value == TranslateDownloadResult.Downloaded
    }

    private fun translatedText(result: TranslationResultEntry): String? =
        (result as? TranslationResultEntry.Translated)?.text
}
