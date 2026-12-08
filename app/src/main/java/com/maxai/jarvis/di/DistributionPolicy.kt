package com.maxai.jarvis.di

/**
 * Flavor-scoped policy governing distribution-specific capabilities such as
 * in-app APK self-updates, Android 13+ sideloaded Restricted Settings guidance,
 * and direct telephony permissions.
 */
interface DistributionPolicy {
    val channelName: String
    val canSelfUpdate: Boolean
    val supportsDirectRestrictedSettingsGuide: Boolean
    val supportsDirectTelephony: Boolean
    val portalBaseUrl: String
}

/**
 * Default policy matching direct APK distribution behavior (used in legacy JVM tests
 * and direct flavor bindings).
 */
object DefaultDirectDistributionPolicy : DistributionPolicy {
    override val channelName: String = "direct"
    override val canSelfUpdate: Boolean = true
    override val supportsDirectRestrictedSettingsGuide: Boolean = true
    override val supportsDirectTelephony: Boolean = true
    override val portalBaseUrl: String = "https://jarvis-maxai.vercel.app"
}
