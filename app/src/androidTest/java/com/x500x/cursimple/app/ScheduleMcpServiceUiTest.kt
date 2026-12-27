package com.x500x.cursimple.app

import android.Manifest
import android.app.NotificationManager
import android.os.Build
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.app.mcp.ScheduleMcpConnection
import com.x500x.cursimple.app.mcp.ScheduleMcpService
import com.x500x.cursimple.app.mcp.ScheduleMcpStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.net.Socket

class ScheduleMcpServiceUiTest {
    @Test fun localClientCanReadInBackgroundUntilTheNotificationStopsTheService() {
        if (Build.VERSION.SDK_INT < 26) return
        assumeTrue(InstrumentationRegistry.getArguments().getString("scheduleMcpQa") == "true")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val app = (context.applicationContext as ClassScheduleApplication).appContainer
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        runBlocking { app.bootstrapJob.join() }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            try {
                scenario.onActivity { ScheduleMcpService.start(it) }
                val connection = runBlocking { withTimeout(10_000) { app.scheduleMcp.connection.filterNotNull().first() } }
                val init = post(connection, "initialize", """{"protocolVersion":"2025-06-18"}""")
                assertTrue(init.startsWith("HTTP/1.1 200"))
                assertTrue(init.contains("2025-06-18"))
                instrumentation.uiAutomation.executeShellCommand("input keyevent KEYCODE_HOME").close()
                runBlocking { withTimeout(5_000) {
                    while (scenario.state.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) delay(50)
                } }
                val available = post(connection, "tools/list")
                assertTrue(available.contains("\"name\":\"get_schedule\""))
                assertFalse(available.contains("\"name\":\"add_course\""))
                val timetable = post(connection, "tools/call", """{"name":"get_schedule","arguments":{"days":2}}""")
                assertTrue(timetable.contains("\"structuredContent\""))
                assertTrue(timetable.contains("\"days\""))
                val notification = manager.activeNotifications.single { it.notification.channelId == "schedule_mcp_service" }.notification
                assertTrue(notification.flags and android.app.Notification.FLAG_ONGOING_EVENT != 0)
                notification.actions.single().actionIntent.send()
                runBlocking { withTimeout(10_000) { ScheduleMcpService.status.first { it == ScheduleMcpStatus.Stopped } } }
                assertNull(app.scheduleMcp.connection.value)
            } finally {
                ScheduleMcpService.stop(context)
            }
        }
    }

    private fun post(connection: ScheduleMcpConnection, method: String, params: String = "{}") =
        Socket("127.0.0.1", connection.port).use { socket ->
            socket.soTimeout = 10_000
            val body = """{"jsonrpc":"2.0","id":1,"method":"$method","params":$params}"""
            socket.getOutputStream().write(("POST /mcp HTTP/1.1\r\nHost: localhost:${connection.port}\r\n" +
                "Authorization: bearer ${connection.token}\r\nAccept: application/json, text/event-stream\r\n" +
                "Content-Type: application/json\r\nContent-Length: ${body.encodeToByteArray().size}\r\n\r\n$body").encodeToByteArray())
            socket.getInputStream().bufferedReader().readText()
        }
}
