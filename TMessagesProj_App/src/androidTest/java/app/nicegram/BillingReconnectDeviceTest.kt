package app.nicegram

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.ServiceConnection
import androidx.test.platform.app.InstrumentationRegistry
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingResult
import com.appvillis.core_common.DispatchersProviderImpl
import com.appvillis.core_domain.repository.user.UserRepository
import com.appvillis.core_domain.usecase.openrouter.UpdateOpenRouterBalanceUseCase
import com.appvillis.core_domain.usecase.user.FetchUserInfoRemoteConfigUseCase
import com.appvillis.core_domain.usecase.user.RefreshUserInfoUseCase
import com.appvillis.feature_nicegram_billing.data.BillingManagerImpl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.*
import org.junit.Test
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit.SECONDS

class BillingReconnectDeviceTest {
    @Test fun readinessIsClearedWhenStoreRebindIsRefused() {
        val refused = CountDownLatch(1)
        val context = object : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
            override fun getApplicationContext(): Context = this
            override fun bindService(service: Intent, conn: ServiceConnection, flags: Int): Boolean {
                refused.countDown()
                throw SecurityException("fixture")
            }
        }
        val user = unused<UserRepository>()
        val dispatchers = DispatchersProviderImpl()
        val scope = CoroutineScope(SupervisorJob() + dispatchers.io())
        try {
            val manager = BillingManagerImpl(context, scope, dispatchers, unused(), user,
                RefreshUserInfoUseCase(unused(), user, FetchUserInfoRemoteConfigUseCase(user)),
                unused(), unused(), UpdateOpenRouterBalanceUseCase(unused()))
            val ok = BillingResult.newBuilder().setResponseCode(BillingClient.BillingResponseCode.OK).build()
            manager.onBillingSetupFinished(ok)
            assertTrue(manager.eventBillingIsReady.value)
            manager.onBillingServiceDisconnected()
            assertFalse(manager.eventBillingIsReady.value)
            assertTrue("SDK did not reach isolated bind", refused.await(5, SECONDS))
            assertFalse(manager.eventBillingIsReady.value)
        } finally {
            scope.cancel()
        }
    }

    private inline fun <reified T> unused(): T = Proxy.newProxyInstance(
        T::class.java.classLoader, arrayOf(T::class.java)
    ) { _, method, _ -> error("Unexpected call: ${method.name}") } as T
}
