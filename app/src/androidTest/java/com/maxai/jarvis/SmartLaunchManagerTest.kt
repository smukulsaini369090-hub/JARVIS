package com.maxai.jarvis

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import com.maxai.jarvis.util.SmartLaunchManager
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mock
import org.mockito.Mockito.*
import org.mockito.MockitoAnnotations

class SmartLaunchManagerTest {

    private lateinit var context: Context

    @Mock
    private lateinit var mockPackageManager: PackageManager

    private lateinit var smartLaunchManager: SmartLaunchManager

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
        context = mock(Context::class.java)
        `when`(context.packageManager).thenReturn(mockPackageManager)
        `when`(context.packageName).thenReturn(BuildConfig.APPLICATION_ID)
        
        val resolveInfo = ResolveInfo().apply {
            activityInfo = android.content.pm.ActivityInfo().apply {
                packageName = "com.test.app"
                name = "TestActivity"
            }
        }
        `when`(mockPackageManager.resolveActivity(any(Intent::class.java), anyInt())).thenReturn(resolveInfo)
        
        smartLaunchManager = SmartLaunchManager(context)
    }

    @Test
    fun testSearchInAppGeneratesCorrectIntent() {
        val platform = "YouTube"
        val query = "funny cats"
        
        val result = smartLaunchManager.searchInApp(platform, query)
        
        assertTrue(result)
        verify(context).startActivity(argThat { intent ->
            intent.action == Intent.ACTION_VIEW && 
            intent.data?.toString()?.contains("search_query=funny%20cats") == true
        })
    }

    @Test
    fun testPlayMediaOnSpotify() {
        val query = "Blinding Lights"
        
        val result = smartLaunchManager.playMedia("Spotify", query)
        
        assertTrue(result)
        verify(context).startActivity(argThat { intent ->
            intent.action == android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH &&
            intent.getStringExtra("query") == query
        })
    }
}
