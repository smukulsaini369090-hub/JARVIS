package com.maxai.jarvis

import android.content.Context
import com.maxai.jarvis.data.repository.SystemRepository
import com.maxai.jarvis.data.repository.AccessibilityRepository
import com.maxai.jarvis.util.MaxAiSystemMonitor
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations

class SystemRepositoryTest {

    @Mock
    private lateinit var mockContext: Context

    @Mock
    private lateinit var mockSystemMonitor: MaxAiSystemMonitor

    @Mock
    private lateinit var mockAccessibilityRepository: AccessibilityRepository

    private lateinit var systemRepository: SystemRepository

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
        systemRepository = SystemRepository(mockContext, mockSystemMonitor, mockAccessibilityRepository)
    }

    @Test
    fun `test battery status reporting`() {
        `when`(mockSystemMonitor.getBatteryLevel()).thenReturn(85)
        `when`(mockSystemMonitor.isCharging()).thenReturn(true)
        
        val status = systemRepository.getBatteryStatus()
        assertEquals("Battery is at 85 percent and it is currently charging.", status)
    }

    @Test
    fun `test full report logic`() {
        val mockReport = "All systems green."
        `when`(mockSystemMonitor.getFullReport()).thenReturn(mockReport)
        
        val report = systemRepository.getFullReport()
        assertEquals(mockReport, report)
    }
}
