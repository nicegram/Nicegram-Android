package app.nicegram

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.ServiceConnection
import android.os.Handler
import android.os.Looper
import com.appvillis.core_common.DispatchersProviderImpl
import androidx.test.platform.app.InstrumentationRegistry
import com.appvillis.core_domain.repository.user.UserRepository
import com.appvillis.core_domain.usecase.openrouter.UpdateOpenRouterBalanceUseCase
import com.appvillis.core_domain.usecase.user.FetchUserInfoRemoteConfigUseCase
import com.appvillis.core_domain.usecase.user.RefreshUserInfoUseCase
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit.SECONDS

class BillingStartupTest {
    @Test
    fun mainProcessesWorkWhileBillingClientIsBeingConstructed() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val heartbeat = CountDownLatch(1)
        val context = object : ContextWrapper(InstrumentationRegistry.getInstrumentation().context) {
            override fun getApplicationContext(): Context {
                entered.countDown()
                check(release.await(8, SECONDS))
                return this
            }

            override fun bindService(intent: Intent, connection: ServiceConnection, flags: Int) = false
        }
        val user = unused<UserRepository>()
        val refresh = RefreshUserInfoUseCase(unused(), user, FetchUserInfoRemoteConfigUseCase(user))
        val balance = UpdateOpenRouterBalanceUseCase(unused())
        val main = Handler(Looper.getMainLooper())
        val initialize = FutureTask {
            GooglePlayHiltModule.provideBillingManger(context, DispatchersProviderImpl(), unused(), user, refresh, unused(), unused(), balance)
                .initializeBilling()
        }
        main.post(initialize)
        try {
            assertTrue("SDK constructor did not reach context", entered.await(5, SECONDS))
            main.post { heartbeat.countDown() }
            assertTrue("Billing startup blocked the main looper", heartbeat.await(1, SECONDS))
        } finally {
            release.countDown()
            initialize.get(5, SECONDS)
        }
    }

    private inline fun <reified T> unused(): T = Proxy.newProxyInstance(
        T::class.java.classLoader, arrayOf(T::class.java)
    ) { _, method, _ -> error("Unexpected call: ${method.name}") } as T
}
