package com.pureplay.updater

import org.junit.Assert.*
import org.junit.Test

class ReleaseTest {
    private val hash = "4b".repeat(32)
    private val body = """{"versionCode":10001,"versionName":"1.0.1","apkUrl":"https://example.org/app.apk",
        "sha256":"$hash","changelog":"Fix","forceUpdate":true,"releaseDate":"2026-04-17",
        "arm64":{"apkUrl":"https://example.org/arm.apk","sha256":"$hash"}}"""

    @Test fun selectsInstallableArchitecture() {
        assertEquals("https://example.org/app.apk", Release.parse(body,false).url)
        val arm = Release.parse(body,true)
        assertEquals("https://example.org/arm.apk",arm.url)
        assertTrue(arm.forced)
        assertEquals(10001,arm.code)
    }
    @Test fun rejectsPlaintextAndInvalidDigests() {
        listOf(body.replace("https:", "http:"),body.replace(hash,"1234"),body.replace(hash,"g".repeat(64))).forEach {
            assertThrows(IllegalArgumentException::class.java) { Release.parse(it,false) }
        }
    }
}
