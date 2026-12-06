package com.maxai.jarvis.di

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.maxai.jarvis.overlay.MaxAiLabelOverlayManager
import com.maxai.jarvis.overlay.MaxAiOverlayManager
import com.maxai.jarvis.overlay.TeachingOverlayManager
import com.maxai.jarvis.util.MaxAiSystemMonitor
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.SmartLaunchManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideSystemMonitor(@ApplicationContext context: Context): MaxAiSystemMonitor {
        return MaxAiSystemMonitor(context)
    }

    @Provides
    @Singleton
    fun provideSmartLaunchManager(@ApplicationContext context: Context): SmartLaunchManager {
        return SmartLaunchManager(context)
    }

    @Provides
    @Singleton
    fun provideEncryptedSharedPreferences(@ApplicationContext context: Context): SharedPreferences {
        return createResilientEncryptedPrefs(context, "maxai_secure_prefs")
    }
}

internal fun createResilientEncryptedPrefs(
    context: Context,
    prefsName: String,
    onCorrupted: (() -> Unit)? = null
): SharedPreferences {
    fun build(): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            prefsName,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    return try {
        build()
    } catch (e: java.security.GeneralSecurityException) {
        timber.log.Timber.e(e, "EncryptedSharedPreferences corrupted for $prefsName; resetting cleanly")
        context.deleteSharedPreferences(prefsName)
        onCorrupted?.invoke()
        build()
    } catch (e: java.io.IOException) {
        timber.log.Timber.e(e, "EncryptedSharedPreferences IO error for $prefsName; resetting cleanly")
        context.deleteSharedPreferences(prefsName)
        onCorrupted?.invoke()
        build()
    }
}
