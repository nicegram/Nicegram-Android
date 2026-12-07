package app.nicegram

import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import com.appvillis.assistant_core.navigation.telegram.ResultSubscription
import com.appvillis.core_domain.usecase.call
import com.appvillis.core_navigation.OnboardingRoute
import com.appvillis.core_navigation.args.OnboardingResult
import com.appvillis.nicegram.NicegramAssistantEntryPoint
import dagger.hilt.EntryPoints
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.LoginActivity

class NicegramIntroActivity : BaseFragment() {

    private var blockActivityCreation = false

    private var onboardingSubscription: ResultSubscription? = null

    private var reopenPending = false

    private var destroyed = false

    private var onboardingShownJob: Job? = null

    override fun createView(context: Context): View {
        openLoginOrOnboarding(respectBlock = true)

        return FrameLayout(parentActivity).apply {
            setBackgroundColor(Color.BLACK)
        }
    }

    private fun openLoginOrOnboarding(respectBlock: Boolean) {
        val entryPoint = EntryPoints.get(ApplicationLoader.applicationContext, NicegramAssistantEntryPoint::class.java)
        onboardingShownJob?.cancel()
        onboardingShownJob = entryPoint.appScope().launch(entryPoint.dispatchersProvider().main()) {
            val shown = entryPoint.isOnboardingShownUseCase().call()
            if (destroyed) return@launch
            if (shown) {
                openLogin()
            } else if (!respectBlock || !blockActivityCreation) {
                openOnboarding()
            }
        }
    }

    private fun openLogin() {
        AndroidUtilities.runOnUIThread({ presentFragment(LoginActivity(), true) }, 0)
    }

    private fun openOnboarding() {
        blockActivityCreation = true
        reopenPending = false
        onboardingSubscription?.cancel()
        onboardingSubscription = NgNavigation.openForResult(parentActivity, OnboardingRoute.Intro(), OnboardingResult::class.java,
            { openLogin() },
            { onOnboardingDismissed() })

        Handler(Looper.getMainLooper()).postDelayed({ blockActivityCreation = false }, 2000)
    }

    private fun onOnboardingDismissed() {
        onboardingSubscription = null
        if (!isOnStack()) return
        reopenPending = true
        scheduleReopen()
    }

    private fun scheduleReopen() {
        val activity = parentActivity ?: return
        NgNavigation.afterPopupClosed(activity) {
            AndroidUtilities.runOnUIThread({ reopenIfIdle() }, REOPEN_DELAY.inWholeMilliseconds)
        }
    }

    private fun reopenIfIdle() {
        if (!reopenPending || !isOnStack() || isPaused()) return
        openLoginOrOnboarding(respectBlock = false)
    }

    private fun isOnStack(): Boolean =
        !destroyed && !isFinished && getParentLayout()?.fragmentStack?.contains(this) == true

    override fun onResume() {
        super.onResume()
        if (reopenPending && isOnStack()) scheduleReopen()
    }

    override fun onFragmentDestroy() {
        destroyed = true
        reopenPending = false
        onboardingShownJob?.cancel()
        onboardingShownJob = null
        onboardingSubscription?.cancel()
        onboardingSubscription = null
        super.onFragmentDestroy()
    }

    private companion object {
        val REOPEN_DELAY = 500.milliseconds
    }
}
