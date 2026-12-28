package com.sargaverse.corecontrol

import com.sargaverse.corecontrol.data.update.GitHubUpdateRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerUnitTest {

    @Test
    fun `newer patch version is detected`() {
        assertTrue(GitHubUpdateRepository.compareVersions("1.1.1", "1.1.0") > 0)
    }

    @Test
    fun `newer minor version is detected`() {
        assertTrue(GitHubUpdateRepository.compareVersions("1.2.0", "1.1.9") > 0)
    }

    @Test
    fun `double digit segments compare numerically not lexically`() {
        assertTrue(GitHubUpdateRepository.compareVersions("1.10.0", "1.9.0") > 0)
        assertTrue(GitHubUpdateRepository.compareVersions("1.9.0", "1.10.0") < 0)
    }

    @Test
    fun `equal versions compare as zero with or without v prefix`() {
        assertEquals(0, GitHubUpdateRepository.compareVersions("v1.1.0", "1.1.0"))
        assertEquals(0, GitHubUpdateRepository.compareVersions("1.1", "1.1.0"))
    }

    @Test
    fun `older version is not an update`() {
        assertTrue(GitHubUpdateRepository.compareVersions("1.0.1", "1.1.0") < 0)
    }

    @Test
    fun `pre-release suffix is ignored for comparison`() {
        assertEquals(0, GitHubUpdateRepository.compareVersions("1.2.0-beta.1", "1.2.0"))
    }

    @Test
    fun `check is due when never checked or interval elapsed`() {
        val now = 1_800_000_000_000L
        assertTrue(GitHubUpdateRepository.isCheckDue(0L, now))
        assertTrue(
            GitHubUpdateRepository.isCheckDue(
                now - GitHubUpdateRepository.CHECK_INTERVAL_MS,
                now
            )
        )
        assertFalse(GitHubUpdateRepository.isCheckDue(now - 60_000L, now))
    }

    @Test
    fun failedCheckRetriesAfterOneHourNotOneDay() {
        val now = 1_700_000_000_000L
        val stored = GitHubUpdateRepository.lastCheckTimestampFor(now, success = false)
        assertFalse(GitHubUpdateRepository.isCheckDue(stored, now + 59 * 60_000L))
        assertTrue(GitHubUpdateRepository.isCheckDue(stored, now + 61 * 60_000L))
        val okStored = GitHubUpdateRepository.lastCheckTimestampFor(now, success = true)
        assertFalse(GitHubUpdateRepository.isCheckDue(okStored, now + 23 * 3_600_000L))
        assertTrue(GitHubUpdateRepository.isCheckDue(okStored, now + 25 * 3_600_000L))
    }
}
