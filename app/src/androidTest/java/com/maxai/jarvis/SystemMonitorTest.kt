package com.maxai.jarvis

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.test.platform.app.InstrumentationRegistry
import com.maxai.jarvis.util.MaxAiSystemMonitor
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.isNull
import org.mockito.Mockito.*

class SystemMonitorTest {

    private lateinit var context: Context
    private lateinit var systemMonitor: MaxAiSystemMonitor

    @Before
    fun setup() {
        context = spy(InstrumentationRegistry.getInstrumentation().targetContext)
        systemMonitor = MaxAiSystemMonitor(context)
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Test
    fun testBatteryLevel() {
        val batteryIntent = Intent().apply {
            putExtra(BatteryManager.EXTRA_LEVEL, 75)
            putExtra(BatteryManager.EXTRA_SCALE, 100)
        }
        doReturn(batteryIntent).`when`(context).registerReceiver(isNull(), any(IntentFilter::class.java))

        val level = systemMonitor.getBatteryLevel()
        assertEquals(75, level)
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Test
    fun testIsCharging() {
        val chargingIntent = Intent().apply {
            putExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_CHARGING)
        }
        doReturn(chargingIntent).`when`(context).registerReceiver(isNull(), any(IntentFilter::class.java))

        assertTrue(systemMonitor.isCharging())

        val fullIntent = Intent().apply {
            putExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_FULL)
        }
        doReturn(fullIntent).`when`(context).registerReceiver(isNull(), any(IntentFilter::class.java))
        assertTrue(systemMonitor.isCharging())
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Test
    fun testGetDeviceTemperature() {
        val tempIntent = Intent().apply {
            putExtra(BatteryManager.EXTRA_TEMPERATURE, 350) // 35.0 C
        }
        doReturn(tempIntent).`when`(context).registerReceiver(isNull(), any(IntentFilter::class.java))

        assertEquals(35.0f, systemMonitor.getDeviceTemperature(), 0.1f)
    }
}
