package com.varun.obsidian.core.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateVerificationTest {
    private val releases = "https://github.com/fgeorge0307/Luna_music-/releases/download"

    @Test
    fun acceptsOfficialReleaseApk() {
        assertTrue(UpdateVerification.isTrustedDownloadUrl("$releases/v1.0.0/LunaMusic-v1.0.0.apk"))
    }

    @Test
    fun rejectsUntrustedDownloadUrls() {
        listOf(
            "",
            "http://github.com/fgeorge0307/Luna_music-/releases/download/V1/app.apk",
            "https://example.com/fgeorge0307/Luna_music-/releases/download/V1/app.apk",
            "https://github.com.example.com/fgeorge0307/Luna_music-/releases/download/V1/app.apk",
            "https://github.com@example.com/fgeorge0307/Luna_music-/releases/download/V1/app.apk",
            "https://github.com:8443/fgeorge0307/Luna_music-/releases/download/V1/app.apk",
            "https://github.com/someone/Luna_music-/releases/download/V1/app.apk",
            "https://github.com/Varun7009/Obsidian-Music/releases/download/V3.5.3/ObsidianMusic-v3.5.3.apk",
            "$releases/../../../../someone/repo/releases/download/V1/app.apk",
            "$releases/%2e%2e/%2e%2e/app.apk",
            "$releases/../app.apk",
            "$releases/V1/app.zip",
            "$releases/V1/app.apk?next=https://example.com",
            "$releases/V1/app.apk#fragment",
            "$releases/V1/app.apk\n"
        ).forEach { assertFalse("Should reject: $it", UpdateVerification.isTrustedDownloadUrl(it)) }
    }

    @Test
    fun normalizesValidChecksum() {
        assertEquals("ab".repeat(32), UpdateVerification.normalizeSha256(" ${"AB".repeat(32)} "))
    }

    @Test
    fun rejectsMissingOrMalformedChecksum() {
        listOf(null, "", "deadbeef", "g".repeat(64), "a".repeat(65)).forEach {
            assertNull(UpdateVerification.normalizeSha256(it))
        }
    }

    @Test
    fun signersMustMatchAndBePresent() {
        assertTrue(UpdateVerification.signersMatch(setOf("a"), setOf("a")))
        assertFalse(UpdateVerification.signersMatch(setOf("a"), setOf("b")))
        assertFalse(UpdateVerification.signersMatch(setOf("a"), setOf("a", "b")))
        assertFalse(UpdateVerification.signersMatch(setOf("a"), emptySet()))
        assertFalse(UpdateVerification.signersMatch(emptySet(), emptySet()))
    }
}
