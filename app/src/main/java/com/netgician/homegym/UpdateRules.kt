package com.netgician.homegym

/** A release on GitHub: tag v1.2.3, its version code, and where its APK downloads from. */
data class UpdateInfo(val tag: String, val versionCode: Int, val url: String) {
    val name: String get() = tag.removePrefix("v")
}

/** Plain Kotlin, so the tests can check it on a computer. */
object UpdateRules {
    const val DAY_MS = 24 * 3600 * 1000L

    /** v1.2.3 -> 10203. Matches versionCode in app/build.gradle.kts. */
    fun versionCode(tag: String): Int? {
        val parts = tag.trim().removePrefix("v").split(".")
        if (parts.size != 3) return null
        val n = parts.map { it.toIntOrNull() ?: return null }
        if (n[0] !in 0..20000 || n[1] !in 0..99 || n[2] !in 0..99) return null
        return n[0] * 10000 + n[1] * 100 + n[2]
    }

    /**
     * The update to offer, or null. Always compared with the version that is installed
     * right now, so once an update is installed its notice disappears by itself.
     */
    fun newer(latest: UpdateInfo?, installedCode: Int): UpdateInfo? =
        latest?.takeIf { it.versionCode > installedCode }

    /** At most one quiet check a day; check again if the phone's clock went backwards. */
    fun checkDue(lastCheck: Long, now: Long): Boolean = now < lastCheck || now - lastCheck >= DAY_MS
}
