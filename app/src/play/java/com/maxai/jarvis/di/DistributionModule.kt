package com.maxai.jarvis.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

object PlayDistributionPolicy : DistributionPolicy {
    override val channelName: String = "play"
    override val canSelfUpdate: Boolean = false
    override val supportsDirectRestrictedSettingsGuide: Boolean = false
    override val supportsDirectTelephony: Boolean = false
    override val portalBaseUrl: String = "https://jarvis-maxai.vercel.app"
}

@Module
@InstallIn(SingletonComponent::class)
object DistributionModule {

    @Provides
    @Singleton
    fun provideDistributionPolicy(): DistributionPolicy = PlayDistributionPolicy
}
