package com.x500x.cursimple.feature.plugin

import org.junit.Assert.assertEquals
import org.junit.Test

class WebMessageBridgeTest {

    @Test
    fun originRulesCoverEachHostAndItsSubdomainsOverHttpsOnly() {
        val rules = hostOriginRules(listOf("Cas.Example.edu.cn.", "  jw.example.edu.cn "))
        assertEquals(
            setOf(
                "https://cas.example.edu.cn",
                "https://*.cas.example.edu.cn",
                "https://jw.example.edu.cn",
                "https://*.jw.example.edu.cn",
            ),
            rules,
        )
    }

    @Test
    fun invalidHostsAreDroppedRatherThanWidened() {
        val rules = hostOriginRules(listOf("*", "", "localhost", "evil.com/path", "https://x.com", "a b.com"))
        assertEquals(emptySet<String>(), rules)
    }
}
