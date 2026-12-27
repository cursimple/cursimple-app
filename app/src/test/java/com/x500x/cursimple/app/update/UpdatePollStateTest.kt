package com.x500x.cursimple.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePollStateTest {

    private val second = 1_000L
    private val minute = 60 * 1000L
    private val hour = 60 * minute
    private val now = 10_000_000_000L

    @Test
    fun `每次启动都先查一次，哪怕刚查过`() {
        assertTrue(
            autoUpdateCheckDue(
                nowMillis = now,
                checkedThisLaunch = false,
                lastCheckAtMillis = now - minute,
                lastFailureAtMillis = 0L,
                foregroundEntry = true,
            ),
        )
    }

    @Test
    fun `切回前台瞬间立即查一次，但 20 秒内抖动防重`() {
        assertFalse(
            autoUpdateCheckDue(
                nowMillis = now,
                checkedThisLaunch = true,
                lastCheckAtMillis = now - 10 * second,
                lastFailureAtMillis = 0L,
                foregroundEntry = true,
            ),
        )
        assertTrue(
            autoUpdateCheckDue(
                nowMillis = now,
                checkedThisLaunch = true,
                lastCheckAtMillis = now - 25 * second,
                lastFailureAtMillis = 0L,
                foregroundEntry = true,
            ),
        )
    }

    @Test
    fun `停留在前台或后台时按 6 小时固定长心跳检查`() {
        assertFalse(autoUpdateCheckDue(now, true, lastCheckAtMillis = now - 2 * hour, lastFailureAtMillis = 0L))
        assertFalse(autoUpdateCheckDue(now, true, lastCheckAtMillis = now - 5 * hour - 59 * minute, lastFailureAtMillis = 0L))
        assertTrue(autoUpdateCheckDue(now, true, lastCheckAtMillis = now - 6 * hour, lastFailureAtMillis = 0L))
    }

    @Test
    fun `没查成的隔 15 分钟重试，不用等 6 小时`() {
        val lastCheck = now - 8 * hour
        assertFalse(autoUpdateCheckDue(now, true, lastCheck, lastFailureAtMillis = now - 5 * minute))
        assertTrue(autoUpdateCheckDue(now, true, lastCheck, lastFailureAtMillis = now - 16 * minute))
    }

    @Test
    fun `失败之后又查成了，按查成的时间算`() {
        assertFalse(
            autoUpdateCheckDue(now, true, lastCheckAtMillis = now - 3 * minute, lastFailureAtMillis = now - 20 * minute),
        )
    }

    @Test
    fun `切换了测试版开关马上重查`() {
        assertTrue(
            autoUpdateCheckDue(
                now, true,
                lastCheckAtMillis = now - second,
                lastFailureAtMillis = 0L,
                channelChanged = true,
            ),
        )
    }

    @Test
    fun `计算下次固定心跳与失败重试的休眠时长`() {
        assertEquals(
            4 * hour,
            nextAutoUpdateDelayMillis(now, lastCheckAtMillis = now - 2 * hour, lastFailureAtMillis = 0L),
        )
        assertEquals(
            10 * minute,
            nextAutoUpdateDelayMillis(now, lastCheckAtMillis = now - 8 * hour, lastFailureAtMillis = now - 5 * minute),
        )
    }

    @Test
    fun `后台周期心跳取已开启项的最短间隔，全关时取消`() {
        assertEquals(6L, resolveUpdateHeartbeatHours(appAutoUpdateEnabled = true, pluginAutoUpdateEnabled = true, pluginIntervalHours = 6))
        assertEquals(6L, resolveUpdateHeartbeatHours(appAutoUpdateEnabled = true, pluginAutoUpdateEnabled = true, pluginIntervalHours = 24))
        assertEquals(1L, resolveUpdateHeartbeatHours(appAutoUpdateEnabled = true, pluginAutoUpdateEnabled = true, pluginIntervalHours = 1))
        assertEquals(12L, resolveUpdateHeartbeatHours(appAutoUpdateEnabled = false, pluginAutoUpdateEnabled = true, pluginIntervalHours = 12))
        assertEquals(6L, resolveUpdateHeartbeatHours(appAutoUpdateEnabled = true, pluginAutoUpdateEnabled = false, pluginIntervalHours = 1))
        assertNull(resolveUpdateHeartbeatHours(appAutoUpdateEnabled = false, pluginAutoUpdateEnabled = false, pluginIntervalHours = 6))
    }
}
