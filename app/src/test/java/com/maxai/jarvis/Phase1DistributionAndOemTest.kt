package com.maxai.jarvis

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import com.maxai.jarvis.di.DefaultDirectDistributionPolicy
import com.maxai.jarvis.di.DistributionPolicy
import com.maxai.jarvis.util.InstallSourceKind
import com.maxai.jarvis.util.OEMManager
import com.maxai.jarvis.util.RestrictedSettingsHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.any
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

class Phase1DistributionAndOemTest {

    @Test
    fun `DefaultDirectDistributionPolicy enables direct capabilities and production portal URL`() {
        val policy: DistributionPolicy = DefaultDirectDistributionPolicy
        assertEquals("direct", policy.channelName)
        assertTrue(policy.canSelfUpdate)
        assertTrue(policy.supportsDirectRestrictedSettingsGuide)
        assertTrue(policy.supportsDirectTelephony)
        assertEquals("https://jarvis-maxai.vercel.app", policy.portalBaseUrl)
    }

    @Test
    fun `RestrictedSettingsHelper triggers only on API 33+ non-Play builds when sensitive permissions are missing`() {
        assertTrue(
            RestrictedSettingsHelper.shouldShowRestrictedSettingsHelp(
                sdkInt = Build.VERSION_CODES.TIRAMISU,
                supportsDirectRestrictedSettingsGuide = true,
                installSourceKind = InstallSourceKind.SIDELOAD_OR_PACKAGE_INSTALLER,
                isAccessibilityEnabled = false,
                hasNotificationAccess = true
            )
        )
        assertFalse(
            RestrictedSettingsHelper.shouldShowRestrictedSettingsHelp(
                sdkInt = Build.VERSION_CODES.S_V2,
                supportsDirectRestrictedSettingsGuide = true,
                installSourceKind = InstallSourceKind.SIDELOAD_OR_PACKAGE_INSTALLER,
                isAccessibilityEnabled = false,
                hasNotificationAccess = false
            )
        )
        assertFalse(
            RestrictedSettingsHelper.shouldShowRestrictedSettingsHelp(
                sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
                supportsDirectRestrictedSettingsGuide = false,
                installSourceKind = InstallSourceKind.PLAY_STORE,
                isAccessibilityEnabled = false,
                hasNotificationAccess = false
            )
        )
        assertFalse(
            RestrictedSettingsHelper.shouldShowRestrictedSettingsHelp(
                sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
                supportsDirectRestrictedSettingsGuide = true,
                installSourceKind = InstallSourceKind.PLAY_STORE,
                isAccessibilityEnabled = false,
                hasNotificationAccess = false
            )
        )
        assertFalse(
            RestrictedSettingsHelper.shouldShowRestrictedSettingsHelp(
                sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
                supportsDirectRestrictedSettingsGuide = true,
                installSourceKind = InstallSourceKind.SIDELOAD_OR_PACKAGE_INSTALLER,
                isAccessibilityEnabled = true,
                hasNotificationAccess = true
            )
        )
    }

    @Test
    fun `OEMManager maps top selling smartphone OEMs cleanly`() {
        val xiaomi = OEMManager.buildAutostartComponentCandidates("Xiaomi")
        val redmi = OEMManager.buildAutostartComponentCandidates("Redmi")
        val poco = OEMManager.buildAutostartComponentCandidates("POCO")
        val samsung = OEMManager.buildAutostartComponentCandidates("Samsung")
        val oppo = OEMManager.buildAutostartComponentCandidates("OPPO")
        val realme = OEMManager.buildAutostartComponentCandidates("Realme")
        val oneplus = OEMManager.buildAutostartComponentCandidates("OnePlus")
        val vivo = OEMManager.buildAutostartComponentCandidates("vivo")
        val iqoo = OEMManager.buildAutostartComponentCandidates("iQOO")
        val pixel = OEMManager.buildAutostartComponentCandidates("Google")

        assertTrue(xiaomi.any { it.first == "com.miui.securitycenter" })
        assertEquals(xiaomi, redmi)
        assertEquals(xiaomi, poco)
        assertTrue(samsung.any { it.first == "com.samsung.android.lool" })
        assertTrue(oppo.any { it.first == "com.oplus.safecenter" })
        assertTrue(oppo.any { it.first == "com.coloros.safecenter" })
        assertEquals(oppo, realme)
        assertEquals(oppo, oneplus)
        assertTrue(vivo.any { it.first == "com.vivo.permissionmanager" })
        assertEquals(vivo, iqoo)
        assertTrue(pixel.isEmpty())
    }

    @Test
    fun `RestrictedSettingsHelper safeStartActivity catches ActivityNotFoundException without throwing`() {
        val context = mock(Context::class.java)
        val intent = mock(Intent::class.java)
        doThrow(ActivityNotFoundException("No activity")).`when`(context).startActivity(any(Intent::class.java))
        assertFalse(RestrictedSettingsHelper.safeStartActivity(context, intent, "Dialer"))
    }

    @Test
    fun `buildRuntimePermissions skips phone and SMS permissions on play flavor while keeping direct intact`() {
        val playPerms = buildRuntimePermissions(
            sdkInt = Build.VERSION_CODES.TIRAMISU,
            supportsDirectTelephony = false
        )
        assertFalse(playPerms.contains(Manifest.permission.READ_PHONE_STATE))
        assertFalse(playPerms.contains(Manifest.permission.SEND_SMS))
        assertFalse(playPerms.contains(Manifest.permission.CALL_PHONE))
        assertFalse(playPerms.contains(Manifest.permission.ANSWER_PHONE_CALLS))
        assertTrue(playPerms.contains(Manifest.permission.RECORD_AUDIO))
        assertTrue(playPerms.contains(Manifest.permission.POST_NOTIFICATIONS))

        val directPerms = buildRuntimePermissions(
            sdkInt = Build.VERSION_CODES.TIRAMISU,
            supportsDirectTelephony = true
        )
        assertTrue(directPerms.contains(Manifest.permission.READ_PHONE_STATE))
        assertTrue(directPerms.contains(Manifest.permission.SEND_SMS))
        assertTrue(directPerms.contains(Manifest.permission.CALL_PHONE))
        assertTrue(directPerms.contains(Manifest.permission.ANSWER_PHONE_CALLS))
    }

    @Test
    fun `OEMManager openAutostartSettings falls back cleanly without crashing even when system APIs throw`() {
        val context = mock(Context::class.java)
        `when`(context.packageName).thenReturn("com.maxai.assistant")
        doThrow(RuntimeException("OEM activity blocked")).`when`(context).startActivity(any(Intent::class.java))
        assertFalse(OEMManager.openAutostartSettings(context))
    }
}
