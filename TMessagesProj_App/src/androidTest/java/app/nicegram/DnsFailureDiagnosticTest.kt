package app.nicegram

import com.appvillis.core_data.di.dnsFailureDiagnostics
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import retrofit2.Invocation
import java.net.InetAddress
import java.net.Proxy
import java.net.UnknownHostException

class DnsFailureDiagnosticTest {
    interface FixtureApi { fun fetch(privateValue: String) }

    @Test
    fun recordsOnlyStaticCallSiteOnceAndPreservesDnsFailure() {
        val failure = UnknownHostException("private hostname")
        val events = mutableListOf<String>()
        val client = OkHttpClient.Builder().proxy(Proxy.NO_PROXY).addInterceptor(dnsFailureDiagnostics(events::add))
            .dns(object : Dns { override fun lookup(hostname: String): List<InetAddress> = throw failure }).build()
        val invocation = Invocation.of(FixtureApi::class.java.getMethod("fetch", String::class.java), listOf("private value"))
        val request = Request.Builder().url("https://fixture.invalid/private?value=secret").tag(Invocation::class.java, invocation).build()
        repeat(2) { assertSame(failure, runCatching { client.newCall(request).execute().close() }.exceptionOrNull()) }
        assertEquals(listOf("http.dns failure owner=FixtureApi.fetch"), events)
    }
}
