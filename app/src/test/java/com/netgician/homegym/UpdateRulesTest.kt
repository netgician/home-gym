package com.netgician.homegym

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateRulesTest {
    private fun release(tag: String) = UpdateInfo(tag, UpdateRules.versionCode(tag)!!, "https://example.com/home-gym.apk")

    @Test
    fun tagsBecomeVersionCodes() {
        assertEquals(10000, UpdateRules.versionCode("v1.0.0"))
        assertEquals(10203, UpdateRules.versionCode("v1.2.3"))
        assertEquals(20000, UpdateRules.versionCode("2.0.0"))
        assertNull(UpdateRules.versionCode("build-1"))
        assertNull(UpdateRules.versionCode("v1.2"))
        assertNull(UpdateRules.versionCode("v1.100.0"))
    }

    @Test
    fun newerReleaseIsOffered() {
        assertEquals("1.0.1", UpdateRules.newer(release("v1.0.1"), installedCode = 10000)?.name)
    }

    // The garden app's bug: after installing 1.0.1, the saved notice for 1.0.1 still showed.
    @Test
    fun noticeGoesAwayOnceThatVersionIsInstalled() {
        val saved = release("v1.0.1")
        assertNull(UpdateRules.newer(saved, installedCode = 10001))
        assertNull(UpdateRules.newer(saved, installedCode = 10002))
        assertNull(UpdateRules.newer(null, installedCode = 10000))
    }

    @Test
    fun quietCheckAtMostOnceADay() {
        val now = 1_800_000_000_000L
        assertTrue(UpdateRules.checkDue(0, now))
        assertFalse(UpdateRules.checkDue(now - 3_600_000L, now))
        assertTrue(UpdateRules.checkDue(now - UpdateRules.DAY_MS, now))
        assertTrue(UpdateRules.checkDue(now + 60_000L, now))
    }
}
