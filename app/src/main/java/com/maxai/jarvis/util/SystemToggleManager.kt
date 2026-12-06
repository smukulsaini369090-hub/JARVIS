package com.maxai.jarvis.util

import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.provider.Settings
import timber.log.Timber

object SystemToggleManager {

    fun toggleFlashlight(context: Context, enabled: Boolean) {
        try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
            val cameraId = cameraManager.cameraIdList.firstOrNull()
            if (cameraId == null) {
                Timber.w("No camera unit found for flashlight toggle")
                return
            }
            cameraManager.setTorchMode(cameraId, enabled)
            Timber.d("Flashlight set to: $enabled")
        } catch (e: Exception) {
            Timber.e(e, "Failed to toggle flashlight")
        }
    }

    fun toggleBluetooth(context: Context, enabled: Boolean) {
        try {
            val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val bluetoothAdapter = bluetoothManager?.adapter
            if (bluetoothAdapter == null) {
                Timber.w("Bluetooth adapter unavailable on device")
                return
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                Timber.d("Opened Bluetooth settings for user action on API 33+")
                return
            }
            if (enabled) {
                @Suppress("DEPRECATION")
                bluetoothAdapter.enable()
            } else {
                @Suppress("DEPRECATION")
                bluetoothAdapter.disable()
            }
            Timber.d("Bluetooth set to: $enabled")
        } catch (e: SecurityException) {
            Timber.e(e, "Bluetooth permission missing")
        } catch (e: Exception) {
            Timber.e(e, "Failed to toggle bluetooth")
        }
    }

    fun adjustVolume(context: Context, raise: Boolean, max: Boolean = false) {
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val direction = if (raise) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
            
            if (max) {
                val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxVolume, AudioManager.FLAG_SHOW_UI)
            } else {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
            }
            Timber.d("Volume adjusted: raise=$raise, max=$max")
        } catch (e: Exception) {
            Timber.e(e, "Failed to adjust volume")
        }
    }

    fun setVolumePercentage(context: Context, percentage: Int) {
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val targetVolume = (maxVolume * percentage.coerceIn(0, 100)) / 100
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVolume, AudioManager.FLAG_SHOW_UI)
            Timber.d("Volume set to $percentage% (level $targetVolume)")
        } catch (e: Exception) {
            Timber.e(e, "Failed to set volume percentage")
        }
    }

    fun setBrightness(context: Context, level: Int) {
        if (!Settings.System.canWrite(context)) {
            Timber.e("WRITE_SETTINGS permission missing")
            return
        }
        try {
            // level should be 0-255
            val finalLevel = level.coerceIn(0, 255)
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, finalLevel)
            
            // Also set brightness mode to manual so our change sticks
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            
            Timber.d("Brightness set to: $finalLevel")
        } catch (e: Exception) {
            Timber.e(e, "Failed to set brightness")
        }
    }

    fun openLocationSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Timber.e(e, "Failed to open Location settings")
        }
    }

    fun openMobileDataSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_DATA_ROAMING_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            // Fallback
            try {
                val intent = Intent(Settings.ACTION_WIRELESS_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (e2: Exception) {
                Timber.e(e2, "Failed to open Mobile Data settings")
            }
        }
    }

    fun openAirplaneModeSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Timber.e(e, "Failed to open Airplane Mode settings")
        }
    }

    fun openWifiSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_WIFI_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Timber.e(e, "Failed to open WiFi settings")
        }
    }

    fun openHotspotSettings(context: Context) {
        try {
            val intent = Intent().apply {
                action = "android.settings.TETHER_SETTINGS"
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            // Fallback for some devices
            try {
                val intent = Intent(Settings.ACTION_WIRELESS_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (e2: Exception) {
                Timber.e(e2, "Failed to open Hotspot settings")
            }
        }
    }
}
