package com.liskovsoft.smartyoutubetv2.mobile.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    @Test
    fun picksThePhoneApkFromAReleaseWithTvApks() {
        assertTrue(UpdateChecker.isPhoneApk("HayTube_1.4_debug.apk"))
        assertTrue(UpdateChecker.isPhoneApk("HayTube_1.4_release.apk"))
        assertFalse(UpdateChecker.isPhoneApk("HayTubeTV_stable_1.4_arm64-v8a.apk"))
        assertFalse(UpdateChecker.isPhoneApk("HayTubeTV_stable_1.4_universal.apk"))
        assertFalse(UpdateChecker.isPhoneApk("haytube_tv.json"))
        assertFalse(UpdateChecker.isPhoneApk("SuperTube_1.4.apk"))
    }

    @Test
    fun comparesVersions() {
        assertTrue(UpdateChecker.isNewer("1.4", "1.3.2"))
        assertTrue(UpdateChecker.isNewer("1.10", "1.9"))
        assertFalse(UpdateChecker.isNewer("1.4", "1.4"))
        assertFalse(UpdateChecker.isNewer("1.4", "1.4-nightly-12"))
    }
}
