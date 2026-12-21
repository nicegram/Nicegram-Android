package app.nicegram

import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.ProtocolException
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit.SECONDS
import java.util.concurrent.atomic.AtomicInteger

class InvalidProxyDeviceTest {
    @Test
    fun invalidProxyReachesAsyncFailureWithoutRetryOrDirectDns() {
        val selections = AtomicInteger()
        val lookups = AtomicInteger()
        val invalid = IllegalArgumentException("synthetic invalid port")
        val delegate = object : ProxySelector() {
            override fun select(uri: URI): List<Proxy> {
                selections.incrementAndGet()
                throw invalid
            }
            override fun connectFailed(uri: URI, sa: SocketAddress, ioe: IOException) = Unit
        }
        val constructor = Class.forName("com.appvillis.core_data.di.CheckedProxySelector")
            .asSubclass(ProxySelector::class.java).getDeclaredConstructor(ProxySelector::class.java)
        constructor.isAccessible = true
        val client = OkHttpClient.Builder().proxySelector(constructor.newInstance(delegate)).dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                lookups.incrementAndGet()
                return emptyList()
            }
        }).build()
        try {
            val result = CompletableFuture<IOException>()
            client.newCall(Request.Builder().url("https://fixture.invalid/").build()).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) { result.complete(e) }
                override fun onResponse(call: Call, response: Response) {
                    response.close()
                    result.completeExceptionally(AssertionError("Unexpected response"))
                }
            })
            val failure = result.get(5, SECONDS)
            assertTrue(failure is ProtocolException)
            assertSame(invalid, failure.cause)
            assertEquals(1, selections.get())
            assertEquals(0, lookups.get())
        } finally {
            client.dispatcher.executorService.shutdownNow()
            client.connectionPool.evictAll()
        }
    }
}
