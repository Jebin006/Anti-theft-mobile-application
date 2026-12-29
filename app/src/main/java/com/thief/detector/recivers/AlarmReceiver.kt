package com.thief.detector.recivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.util.Log
import com.thief.detector.R
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import com.thief.detector.IntruderCaptureActivity
import com.thief.detector.services.ChargerRemovalService
import com.thief.detector.services.MotionDetectionService
import com.thief.detector.services.PocketRemovalService

/**
 * Receiver responsible for handling alarm triggers and system events.
 */
class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val CHARGER_REMOVE = "charger_remove"
        const val POCKET_REMOVE = "pocket_remove"
        const val MOTION_DETECTED = "motion_detected"
        const val STOP_ALARM = "stop"
        const val ACTION_REFRESH_UI = "com.thief.detector.REFRESH_UI"
        private var mediaPlayer: MediaPlayer? = null
        private val handler = Handler(Looper.getMainLooper())
        private var volumeEnforcer: Runnable? = null
        private var flashlightEnforcer: Runnable? = null
        private var isFlashlightOn = false
        
        fun isAlarmRunning(): Boolean {
            return mediaPlayer?.isPlaying == true
        }
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        val action = intent?.action
        Log.i("INTENTACTION", "onReceive: $action")

        when (action) {
            Intent.ACTION_USER_PRESENT -> {
                // Logic: Only stop services if the user is unlocking to silence an ACTIVE alarm
                if (isAlarmRunning()) {
                    Log.i("INTENTACTION", "User present and alarm running - stopping everything")
                    stopAlarm(context)
                    stopAllProtectionServices(context)
                } else {
                    Log.i("INTENTACTION", "User present but no alarm - keeping protection active")
                }
            }
            STOP_ALARM -> {
                stopAlarm(context)
                stopAllProtectionServices(context)
            }
            CHARGER_REMOVE, POCKET_REMOVE, MOTION_DETECTED -> {
                if (!isAlarmRunning()) {
                    Log.i("AlarmReceiver", "Triggering alarm for: $action")
                    
                    // 1. Lock the phone
                    lockPhone(context)
                    
                    // 2. Start Intruder Capture for all triggers
                    startIntruderCapture(context)
                    
                    // 3. Play sound and blink flash
                    playAlarm(context)
                }
            }
        }
    }

    private fun stopAllProtectionServices(context: Context?) {
        context?.let {
            it.stopService(Intent(it, ChargerRemovalService::class.java))
            it.stopService(Intent(it, MotionDetectionService::class.java))
            it.stopService(Intent(it, PocketRemovalService::class.java))

            // Broadcast to MainActivity to refresh buttons to "OFF"
            it.sendBroadcast(Intent(ACTION_REFRESH_UI))
        }
    }

    private fun startIntruderCapture(context: Context?) {
        val intent = Intent(context, IntruderCaptureActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        context?.startActivity(intent)
    }

    private fun lockPhone(context: Context?) {
        val dpm = context?.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val component = ComponentName(context!!, MyDeviceAdminReceiver::class.java)

        if (dpm.isAdminActive(component)) {
            try {
                dpm.lockNow()
            } catch (e: SecurityException) {
                Log.e("AlarmReceiver", "Failed to lock", e)
            }
        }
    }

    fun playAlarm(context: Context?) {
        if (mediaPlayer?.isPlaying == true) return
        stopAlarm(context)
        
        val audioManager = context?.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        forceMaxVolume(audioManager)

        mediaPlayer = MediaPlayer().apply {
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            setAudioAttributes(audioAttributes)

            val assetFileDescriptor = context?.resources?.openRawResourceFd(R.raw.charger_removed)
            if (assetFileDescriptor != null) {
                setDataSource(assetFileDescriptor.fileDescriptor, assetFileDescriptor.startOffset, assetFileDescriptor.length)
                assetFileDescriptor.close()
                isLooping = true
                prepare()
                start()
            }
        }

        startVolumeEnforcer(audioManager)
        startFlashlightBlinking(context)
    }

    private fun forceMaxVolume(audioManager: AudioManager) {
        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxVolume, 0)
    }

    private fun startVolumeEnforcer(audioManager: AudioManager) {
        volumeEnforcer = object : Runnable {
            override fun run() {
                if (mediaPlayer?.isPlaying == true) {
                    forceMaxVolume(audioManager)
                    handler.postDelayed(this, 500)
                }
            }
        }
        handler.post(volumeEnforcer!!)
    }

    private fun startFlashlightBlinking(context: Context?) {
        val cameraManager = context?.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        val cameraId = try { cameraManager?.cameraIdList?.firstOrNull() } catch (e: Exception) { null }
        if (cameraId == null) return

        flashlightEnforcer = object : Runnable {
            override fun run() {
                if (mediaPlayer?.isPlaying == true) {
                    try {
                        isFlashlightOn = !isFlashlightOn
                        cameraManager?.setTorchMode(cameraId, isFlashlightOn)
                        handler.postDelayed(this, 250)
                    } catch (e: Exception) {
                        Log.e("AlarmReceiver", "Flashlight error", e)
                    }
                }
            }
        }
        handler.post(flashlightEnforcer!!)
    }

    private fun stopAlarm(context: Context?) {
        volumeEnforcer?.let { handler.removeCallbacks(it) }
        volumeEnforcer = null

        flashlightEnforcer?.let { handler.removeCallbacks(it) }
        flashlightEnforcer = null
        
        try {
            val cameraManager = context?.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            val cameraId = cameraManager?.cameraIdList?.firstOrNull()
            if (cameraId != null) {
                cameraManager?.setTorchMode(cameraId, false)
            }
        } catch (e: Exception) {}
        isFlashlightOn = false

        mediaPlayer?.let {
            if (it.isPlaying) it.stop()
            it.release()
        }
        mediaPlayer = null
    }
}
