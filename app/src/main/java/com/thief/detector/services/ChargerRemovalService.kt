package com.thief.detector.services

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
import android.os.*
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import com.thief.detector.recivers.AlarmReceiver

class ChargerRemovalService : Service() {
    var charging: Boolean = false
    private lateinit var batteryStatusReceiver: BroadcastReceiver
    private lateinit var alarmReceiver: AlarmReceiver

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        batteryStatusReceiver = object : BroadcastReceiver() {
             override fun onReceive(context: Context?, intent: Intent?) {
                 val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) ?: -1
                 if (plugged > 0) {
                     charging = true
                 } else if (plugged == 0 && charging) {
                     playAlarm()
                 }
             }
        }
        alarmReceiver = AlarmReceiver()
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        startForeground()
        registerBatteryStatusReceiver()
        registerUnlockReceiver()
        return START_STICKY
    }

    private fun registerUnlockReceiver() {
        val intentFilter = IntentFilter(Intent.ACTION_USER_PRESENT)
        registerReceiver(alarmReceiver, intentFilter)
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterBatteryStatusReceiver()
        try {
            unregisterReceiver(alarmReceiver)
        } catch (e: Exception) {}
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun startForeground() {
        val id = "chargerRemove"
        val chan = NotificationChannel(id, "Charger Service", NotificationManager.IMPORTANCE_HIGH)
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(chan)

        val notification = NotificationCompat.Builder(this, id)
            .setContentTitle("Charger Protection Active")
            .setContentText("Monitoring charger status...")
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            startForeground(3, notification, FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else
            startForeground(3, notification)
    }

    private fun registerBatteryStatusReceiver() {
        val intentFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        registerReceiver(batteryStatusReceiver, intentFilter)
    }

    private fun unregisterBatteryStatusReceiver() {
        try {
            unregisterReceiver(batteryStatusReceiver)
        } catch (e: Exception) {}
    }

    private fun playAlarm() {
        sendBroadcast(Intent(this, AlarmReceiver::class.java).setAction(AlarmReceiver.CHARGER_REMOVE))
        charging = false
    }
}