// 验证请求链重叠、失败隔离、确定性择优及共享原生会话释放。
package com.ohmyfly.subscription

import com.ohmyfly.nativecore.NativeSubscriptionNode
import com.ohmyfly.nativecore.NativeSubscriptionResource
import com.ohmyfly.nativecore.close
import com.ohmyfly.settings.SubscriptionSettings
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondOk
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SubscriptionConcurrencyTest {
    @Test
    fun allAgentsDownloadConcurrentlyButIdenticalBodyParsesOnce() = runTest {
        var active = 0
        var peak = 0
        var parsed = 0
        val client = subscriptionContentClient {
            active++
            peak = maxOf(peak, active)
            try { delay(1000); respondOk("same") } finally { active-- }
        }
        try {
            val importer = SubscriptionImporter(SubscriptionFetcher(client), {
                parsed++
                delay(50)
                testSnapshot(testNode())
            })
            assertNull(importer.importSubscription("https://sub.example/p", SubscriptionSettings()).failure)
            assertEquals(3, peak)
            assertEquals(1, parsed)
            assertTrue(testScheduler.currentTime in 1100L..1200L)
        } finally { client.close() }
    }

    @Test
    fun fastAgentIsParsedBeforeSlowAgentRetryCompletes() = runTest {
        val attempts = mutableMapOf<String, Int>()
        val parsedAt = mutableMapOf<String, Long>()
        val client = subscriptionContentClient { request ->
            val agent = requireNotNull(request.headers[HttpHeaders.UserAgent])
            val attempt = attempts.getOrElse(agent) { 0 } + 1
            attempts[agent] = attempt
            if (agent == "slow") {
                delay(1000)
                if (attempt == 1) respond("", HttpStatusCode.ServiceUnavailable) else respondOk(agent)
            } else { delay(100); respondOk(agent) }
        }
        try {
            val importer = SubscriptionImporter(SubscriptionFetcher(client), { body ->
                parsedAt[body] = testScheduler.currentTime
                testSnapshot(testNode(body))
            })
            val result = importer.importSubscription("https://sub.example/p",
                SubscriptionSettings(userAgent = "slow|fast", retries = 1))
            assertNull(result.failure)
            assertTrue(requireNotNull(parsedAt["fast"]) < 1000L)
            assertEquals(2, attempts["slow"])
            // 相同节点质量时仍选配置中较前的UA，而不是先到者。
            assertEquals("slow", result.nodes.single().name)
        } finally { client.close() }
    }

    @Test
    fun sharedNativeSessionLivesUntilSelectedResultIsReleased() = runTest {
        var parsed = 0
        var closed = 0
        val nodes = object : AbstractList<NativeSubscriptionNode>(), NativeSubscriptionResource {
            override val size = 1
            override fun get(index: Int) = testNode()
            override fun close() { closed++ }
        }
        val candidates = SubscriptionCandidates(2) { download, previous ->
            val response = requireNotNull(download.response)
            if (previous != null) previous.copy(name = response.name)
            else {
                parsed++
                ParsedAttempt(parsed = testSnapshot().copy(nodes = nodes), body = response.body, name = response.name)
            }
        }
        candidates.accept(1, DownloadedAttempt(response = SubscriptionResponse("same", null, "second")))
        candidates.accept(0, DownloadedAttempt(response = SubscriptionResponse("same", null, "first")))
        val selected = requireNotNull(candidates.best())
        assertEquals("first", selected.name)
        candidates.closeExcept(selected)
        assertEquals(1, parsed)
        assertEquals(0, closed)
        selected.parsed?.close()
        assertEquals(1, closed)
    }
}
