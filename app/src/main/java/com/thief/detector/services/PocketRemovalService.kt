package com.thief.detector.services

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import com.thief.detector.recivers.AlarmReceiver

class PocketRemovalService : Service() {

    private lateinit var alarmReceiver: AlarmReceiver
    private lateinit var sensorManager: SensorManager
    private var proximitySensor: Sensor? = null
    private var isCalibrated = false
    private var inPocket = false
    private val mainHandler = Handler(Looper.getMainLooper())
    
    private val armingRunnable = Runnable {
        isCalibrated = true
        registerSensorListener()
        updateNotificationArmed()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        proximitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        alarmReceiver = AlarmReceiver()
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground()
        
        mainHandler.postDelayed(armingRunnable, 5000)

        registerUnlockReceiver()
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        // Cancel the pending arming task
        mainHandler.removeCallbacks(armingRunnable)
        unregisterSensorListener()
        try {
            unregisterReceiver(alarmReceiver)
        } catch (e: Exception) {}
    }

    private fun registerUnlockReceiver() {
        val intentFilter = IntentFilter(Intent.ACTION_USER_PRESENT)
        registerReceiver(alarmReceiver, intentFilter)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun startForeground() {
        val id = "pocketRemoval"
        val chan = NotificationChannel(
            id,
            "Pocket Removal Detection",
            NotificationManager.IMPORTANCE_HIGH
        )
        val notificationManager =
            getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(chan)

        val notification = NotificationCompat.Builder(this, id)
            .setContentTitle("Pocket Protection Active")
            .setContentText("Arming in 5 seconds... Put your phone in your pocket.")
            .setSmallIcon(android.R.drawable.ic_lock_idle_low_battery)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            startForeground(3, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else
            startForeground(3, notification)
    }

    private fun updateNotificationArmed() {
        val id = "pocketRemoval"
        val notification = NotificationCompat.Builder(this, id)
            .setContentTitle("Pocket Protection ARMED")
            .setContentText("Monitoring proximity sensor...")
            .setSmallIcon(android.R.drawable.ic_lock_idle_low_battery)
            .setOngoing(true)
            .build()
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(3, notification)
    }

    private fun registerSensorListener() {
        proximitySensor?.let {
            sensorManager.registerListener(
                proximitySensorEventListener,
                it,
                SensorManager.SENSOR_DELAY_NORMAL
            )
        }
    }

    private fun unregisterSensorListener() {
        sensorManager.unregisterListener(proximitySensorEventListener)
    }

    private val proximitySensorEventListener = object : SensorEventListener {
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

        override fun onSensorChanged(event: SensorEvent?) {
            if (!isCalibrated) return
            
            event?.let {
                if (it.sensor.type == Sensor.TYPE_PROXIMITY) {
                    val value = it.values[0]
                    Log.i("PocketSensor", "onSensorChanged: $value")
                    
                    if (value < 5.0f) {
                        inPocket = true
                    } 
                    else if (value >= 5.0f && inPocket) {
                        playAlarm()
                    }
                }
            }
        }
    }

    private fun playAlarm() {
        sendBroadcast(
            Intent(this, AlarmReceiver::class.java).apply {
                action = AlarmReceiver.POCKET_REMOVE
            }
        )
        inPocket = false
    }
}
