package com.maxai.jarvis

import com.maxai.jarvis.di.DistributionModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PlayFlavorPolicyTest {

    @Test
    fun `play flavor policy disables self-update, restricted settings guide, and direct telephony`() {
        val policy = DistributionModule.provideDistributionPolicy()
        assertEquals("play", policy.channelName)
        assertFalse(policy.canSelfUpdate)
        assertFalse(policy.supportsDirectRestrictedSettingsGuide)
        assertFalse(policy.supportsDirectTelephony)
        assertEquals("play", BuildConfig.DISTRIBUTION_CHANNEL)
        assertFalse(BuildConfig.CAN_SELF_UPDATE)
    }
}
