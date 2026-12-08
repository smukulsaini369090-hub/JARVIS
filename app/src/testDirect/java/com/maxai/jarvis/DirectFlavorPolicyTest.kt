package com.maxai.jarvis

import com.maxai.jarvis.di.DistributionModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectFlavorPolicyTest {

    @Test
    fun `direct flavor policy enables self-update, restricted settings guide, and direct telephony`() {
        val policy = DistributionModule.provideDistributionPolicy()
        assertEquals("direct", policy.channelName)
        assertTrue(policy.canSelfUpdate)
        assertTrue(policy.supportsDirectRestrictedSettingsGuide)
        assertTrue(policy.supportsDirectTelephony)
        assertEquals("direct", BuildConfig.DISTRIBUTION_CHANNEL)
        assertTrue(BuildConfig.CAN_SELF_UPDATE)
    }
}
