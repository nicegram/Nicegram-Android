package com.appvillis.nicegram

import android.app.Activity
import android.content.Context
import com.google.android.play.core.review.ReviewManagerFactory
import dagger.hilt.EntryPoints
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

object ReviewHelper {
    private fun entryPoint(context: Context) = EntryPoints.get(context.applicationContext, NicegramAssistantEntryPoint::class.java)

    private const val SHOW_REVIEW_ON_SESSION = 3

    private var wasShownThisSession = false

    private var premiumSpecialOfferThisSession = false

    fun launchReview(activity: Activity) {
        val ep = entryPoint(activity)
        val sessionsCount = ep.nicegramSessionCounter().sessionsCount
        if (sessionsCount != SHOW_REVIEW_ON_SESSION && !wasShownThisSession) {
            return
        }
        if (premiumSpecialOfferThisSession) return
        wasShownThisSession = true

        ep.appScope().launch(CoroutineExceptionHandler { _, throwable -> Timber.e(throwable) }) {
            if (ep.getPremiumSpecialOfferUseCase()(sessionsCount) != null) {
                premiumSpecialOfferThisSession = true
                return@launch
            }
            withContext(ep.dispatchersProvider().main()) {
                if (!activity.isFinishing && !activity.isDestroyed) requestReview(activity)
            }
        }
    }

    private fun requestReview(activity: Activity) {
        val manager = ReviewManagerFactory.create(activity)
        val request = manager.requestReviewFlow()

        request.addOnCompleteListener { task ->
            if (task.isSuccessful) {
                Timber.d("ReviewHelper review show")

                val reviewInfo = task.result
                manager.launchReviewFlow(activity, reviewInfo)
            }
        }
    }
}
