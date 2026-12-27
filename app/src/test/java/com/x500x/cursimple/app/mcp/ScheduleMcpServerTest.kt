package com.x500x.cursimple.app.mcp

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import kotlin.coroutines.CoroutineContext

class ScheduleMcpServerTest {
    @Test fun `loopback clients initialize discover tools and require independent write access`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val http = OkHttpClient()
        val server = ScheduleMcpServer(scope, "test") { name, args, _ ->
            buildJsonObject { put("tool", name); put("arguments", args) }
        }
        try {
            assertNull(server.connection.value)
            server.start(0)
            assertNull(server.connection.value)
            server.setServiceActive(true)
            assertNull(server.connection.value)
            server.start(0)
            val connection = requireNotNull(server.connection.value)
            assertFalse(connection.toString().contains(connection.token))
            fun request(method: String, params: String? = null, token: String? = connection.token,
                        origin: String? = null, host: String? = null, notification: Boolean = false,
                        address: ScheduleMcpConnection = connection): Pair<Int, String> {
                val body = """{"jsonrpc":"2.0","method":"$method"${if (notification) "" else ""","id":7"""}${params?.let { ""","params":$it""" }.orEmpty()}}"""
                val request = Request.Builder().url(address.url).post(body.toRequestBody("application/json".toMediaType()))
                token?.let { request.header("Authorization", "Bearer $it") }
                origin?.let { request.header("Origin", it) }
                host?.let { request.header("Host", it) }
                return http.newCall(request.build()).execute().use { it.code to it.body.string() }
            }
            assertEquals(401, request("tools/list", token = null).first)
            assertEquals(403, request("tools/list", origin = "https://example.org").first)
            assertEquals(403, request("tools/list", host = "remote.example").first)
            val init = Json.parseToJsonElement(request("initialize", """{"protocolVersion":"2025-06-18"}""").second).jsonObject
            assertEquals(JsonPrimitive("2025-06-18"), init.getValue("result").jsonObject["protocolVersion"])
            assertEquals(202, request("notifications/initialized", notification = true).first)
            val readOnly = Json.parseToJsonElement(request("tools/list").second).jsonObject
                .getValue("result").jsonObject.getValue("tools").jsonArray
            val readNames = readOnly.map { it.jsonObject.getValue("name").jsonPrimitive.content }.toSet()
            assertTrue(readNames.containsAll(setOf("list_terms", "get_schedule", "list_courses", "list_events", "list_course_notes", "list_memos", "get_memo")))
            assertEquals(scheduleMcpToolDefinitions.filterNot { it.write }.map { it.name }.toSet(), readNames)
            val memoArgs = """{"name":"update_memo","arguments":{"id":"memo","completed":true}}"""
            assertTrue(request("tools/call", memoArgs).second.contains("Write access is disabled"))
            val args = """{"name":"add_course","arguments":{"title":"Math","dayOfWeek":1,"startNode":1,"endNode":2}}"""
            assertTrue(request("tools/call", args).second.contains("Write access is disabled"))
            server.setAllowWrites(true)
            assertTrue(request("tools/call", args).second.contains("structuredContent"))
            assertTrue(request("tools/call", memoArgs).second.contains("structuredContent"))
            val removeHoliday = """{"name":"set_holiday","arguments":{"date":"2027-01-01","kind":null}}"""
            assertTrue(request("tools/call", removeHoliday).second.contains("structuredContent"))
            val writable = Json.parseToJsonElement(request("tools/list").second).jsonObject
                .getValue("result").jsonObject.getValue("tools").jsonArray
            val writableNames = writable.map { it.jsonObject.getValue("name").jsonPrimitive.content }
            assertEquals(scheduleMcpToolDefinitions.size, writableNames.toSet().size)
            assertTrue(writableNames.containsAll(setOf("reorder_events", "save_timing_profile", "set_course_note", "set_memo_checklist_item")))
            server.setServiceActive(false)
            assertNull(server.connection.value)
            assertFalse(server.allowsWrites.value)
            assertThrows(IOException::class.java) { request("ping") }
            server.setServiceActive(true)
            assertNull(server.connection.value)
            server.start(0)
            val reopened = requireNotNull(server.connection.value)
            assertNotEquals(connection.token, reopened.token)
            assertEquals(401, request("ping", address = reopened).first)
            assertEquals(200, request("ping", token = reopened.token, address = reopened).first)
            assertFalse(server.allowsWrites.value)
        } finally {
            server.stop()
            scope.cancel()
            http.connectionPool.evictAll()
        }
    }

    @Test fun `queued write cannot use a newly granted permission`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val blocked = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        val server = ScheduleMcpServer(scope, "test") { _, _, writable ->
            blocked.complete(Unit)
            resume.await()
            if (!writable()) fail("Write access is disabled in CurSimple.")
            buildJsonObject { put("updated", true) }
        }
        try {
            server.setServiceActive(true)
            server.start(0)
            server.setAllowWrites(true)
            val connection = requireNotNull(server.connection.value)
            val reply = async(Dispatchers.IO) {
                val body = """{"jsonrpc":"2.0","method":"tools/call","id":1,"params":{"name":"update_memo","arguments":{"id":"memo","completed":true}}}"""
                val request = Request.Builder().url(connection.url)
                    .header("Authorization", "Bearer ${connection.token}")
                    .post(body.toRequestBody("application/json".toMediaType())).build()
                OkHttpClient().newCall(request).execute().use { it.body.string() }
            }
            withTimeout(5_000) { blocked.await() }
            server.setAllowWrites(false)
            server.setAllowWrites(true)
            resume.complete(Unit)
            assertTrue(reply.await().contains("Write access is disabled"))
        } finally {
            resume.complete(Unit)
            server.stop()
            scope.cancel()
        }
    }

    @Test fun `delayed start is discarded when a new service session begins`() = runBlocking {
        val pending = ArrayDeque<Runnable>()
        val dispatcher = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                pending.addLast(block)
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val server = ScheduleMcpServer(scope, "test", dispatcher) { _, _, _ -> buildJsonObject {} }
        try {
            server.setServiceActive(true)
            val request = launch(start = CoroutineStart.UNDISPATCHED) { server.start(0) }
            server.setServiceActive(false)
            server.setServiceActive(true)
            pending.removeFirst().run()
            request.join()
            assertNull(server.connection.value)
        } finally {
            server.stop()
            scope.cancel()
        }
    }

    @Test fun `authorization accepts case-insensitive bearer with extra spaces and explicit token`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val http = OkHttpClient()
        val server = ScheduleMcpServer(scope, "test") { _, _, _ -> buildJsonObject {} }
        try {
            server.setServiceActive(true)
            server.start(0, token = "fixed-token-123")
            val connection = requireNotNull(server.connection.value)
            assertEquals("fixed-token-123", connection.token)
            fun ping(authorization: String?): Int {
                val req = Request.Builder().url(connection.url)
                    .post("""{"jsonrpc":"2.0","method":"ping","id":1}""".toRequestBody("application/json".toMediaType()))
                authorization?.let { req.header("Authorization", it) }
                return http.newCall(req.build()).execute().use { it.code }
            }
            assertEquals(200, ping("bearer   fixed-token-123"))
            assertEquals(200, ping("BEARER fixed-token-123"))
            assertEquals(401, ping("Basic fixed-token-123"))
            assertEquals(401, ping("Bearer"))
            assertEquals(401, ping("Bearer fixed-token-123 extra"))
        } finally {
            server.stop()
            scope.cancel()
            http.connectionPool.evictAll()
        }
    }
}
