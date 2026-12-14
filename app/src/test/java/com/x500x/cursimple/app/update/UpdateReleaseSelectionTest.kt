package com.x500x.cursimple.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class UpdateReleaseSelectionTest {
    @Test
    fun `bare version can belong to the testing channel`() {
        assertTrue(isPrereleaseBuild("0.7.5", "beta"))
        assertFalse(isPrereleaseBuild("0.7.5", "stable"))
        assertFalse(isPrereleaseBuild("0.7.5-beta.1", "stable"))
    }

    @Test
    fun `legacy builds fall back to the version suffix`() {
        assertTrue(isPrereleaseBuild("0.7.0-beta.1"))
        assertFalse(isPrereleaseBuild("0.7.5"))
    }

    private fun entry(
        index: Int,
        tag: String,
        prerelease: Boolean = false,
        draft: Boolean = false,
        publishedAt: String = "2026-09-0${index + 1}T00:00:00Z",
    ) = ReleaseEntry(index, tag, draft, prerelease, publishedAt)

    @Test
    fun `an empty list yields nothing`() {
        assertNull(pickUpdateRelease(emptyList(), includePrerelease = true))
    }

    @Test
    fun `prereleases are skipped unless opted in`() {
        val entries = listOf(
            entry(0, "v0.7.0-beta.2", prerelease = true, publishedAt = "2026-09-04T00:00:00Z"),
            entry(1, "v0.6.0", publishedAt = "2026-09-01T00:00:00Z"),
        )

        assertEquals("v0.6.0", pickUpdateRelease(entries, includePrerelease = false)?.tagName)
        assertEquals("v0.7.0-beta.2", pickUpdateRelease(entries, includePrerelease = true)?.tagName)
    }

    @Test
    fun `only prereleases exist and the user has not opted in`() {
        val entries = listOf(entry(0, "v0.7.0-beta.1", prerelease = true))

        assertNull(pickUpdateRelease(entries, includePrerelease = false))
    }

    @Test
    fun `feed eligibility respects the prerelease flag even for numeric tags`() {
        assertFalse(isUpdateReleaseEligible("v1.0.2", prerelease = true, includePrerelease = false))
        assertTrue(isUpdateReleaseEligible("v1.0.2", prerelease = true, includePrerelease = true))
        assertTrue(isUpdateReleaseEligible("v1.0.1", prerelease = false, includePrerelease = false))
        assertFalse(isUpdateReleaseEligible("v1.0.2-pre.1", prerelease = true, includePrerelease = true))
    }

    @Test
    fun `drafts are never picked`() {
        val entries = listOf(
            entry(0, "v0.8.0", draft = true, publishedAt = "2026-09-09T00:00:00Z"),
            entry(1, "v0.7.0", publishedAt = "2026-09-02T00:00:00Z"),
        )

        assertEquals("v0.7.0", pickUpdateRelease(entries, includePrerelease = true)?.tagName)
    }

    @Test
    fun `the newest publish time wins regardless of list order`() {
        val entries = listOf(
            entry(0, "v0.5.0", publishedAt = "2026-01-01T00:00:00Z"),
            entry(1, "v0.9.0", publishedAt = "2026-09-09T00:00:00Z"),
            entry(2, "v0.7.0", publishedAt = "2026-05-05T00:00:00Z"),
        )

        assertEquals("v0.9.0", pickUpdateRelease(entries, includePrerelease = true)?.tagName)
    }

    @Test
    fun `entries without a publish time rank last`() {
        val entries = listOf(
            entry(0, "v9.9.9", publishedAt = ""),
            entry(1, "v0.7.0", publishedAt = "2026-09-02T00:00:00Z"),
        )

        assertEquals("v0.7.0", pickUpdateRelease(entries, includePrerelease = true)?.tagName)
    }

    @Test
    fun `entries without a tag are unusable`() {
        val entries = listOf(entry(0, "", publishedAt = "2026-09-09T00:00:00Z"), entry(1, "v0.7.0"))

        assertEquals("v0.7.0", pickUpdateRelease(entries, includePrerelease = true)?.tagName)
    }

    @Test
    fun `equal publish times fall back to list order`() {
        val entries = listOf(
            entry(0, "first", publishedAt = "2026-09-04T00:00:00Z"),
            entry(1, "second", publishedAt = "2026-09-04T00:00:00Z"),
        )

        assertEquals("first", pickUpdateRelease(entries, includePrerelease = true)?.tagName)
    }

    @Test
    fun `pre-branch test builds are never offered`() {
        val entries = listOf(
            entry(0, "v0.8.2-pre.1", prerelease = true, publishedAt = "2026-10-20T00:00:00Z"),
            entry(1, "v0.8.1", prerelease = true, publishedAt = "2026-10-10T00:00:00Z"),
        )

        assertEquals("v0.8.1", pickUpdateRelease(entries, includePrerelease = true)?.tagName)
        assertNull(pickUpdateRelease(entries.take(1), includePrerelease = true))
    }

    @Test
    fun `only a trailing pre suffix marks a test build`() {
        assertTrue(isTestReleaseTag("v0.8.2-pre.1"))
        assertTrue(isTestReleaseTag("v0.8.2-pre"))
        assertFalse(isTestReleaseTag("v0.8.2-preview.1"))
        assertFalse(isTestReleaseTag("v0.8.2-beta.1"))
        assertFalse(isTestReleaseTag("v0.8.2"))
    }
}
