package com.thief.detector

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Menu
import android.view.MenuItem
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.thief.detector.databinding.ActivityMainBinding
import com.thief.detector.recivers.AlarmReceiver
import com.thief.detector.recivers.MyDeviceAdminReceiver
import com.thief.detector.services.ChargerRemovalService
import com.thief.detector.services.AntiPowerOffService
import com.thief.detector.services.MotionDetectionService
import com.thief.detector.services.PocketRemovalService

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var isChargerProtectionActive = false
    private var isMotionProtectionActive = false
    private var isPocketProtectionActive = false
    private var isPhonePluggedIn = false

    private val powerConnectionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            checkChargerStatus()
        }
    }

    private val uiRefreshReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AlarmReceiver.ACTION_REFRESH_UI) {
                updateServiceStates()
                updateUI()
            }
        }
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) setupButtons()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.topAppBar)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            askNotificationPermission()
        else
            setupButtons()
            
        registerPowerReceiver()
        registerUiRefreshReceiver()
    }

    private fun registerUiRefreshReceiver() {
        val filter = IntentFilter(AlarmReceiver.ACTION_REFRESH_UI)
        registerReceiver(uiRefreshReceiver, filter)
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_profile -> {
                startActivity(Intent(this, ProfileActivity::class.java))
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun registerPowerReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        registerReceiver(powerConnectionReceiver, filter)
    }

    private fun checkChargerStatus() {
        val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) ?: -1
        isPhonePluggedIn = plugged == BatteryManager.BATTERY_PLUGGED_AC || 
                           plugged == BatteryManager.BATTERY_PLUGGED_USB || 
                           plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS
        
        updateUI()
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun askNotificationPermission() {
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            setupButtons()
        } else {
            requestPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onResume() {
        super.onResume()
        updateServiceStates()
        checkChargerStatus()
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(powerConnectionReceiver)
        unregisterReceiver(uiRefreshReceiver)
    }

    private fun updateServiceStates() {
        isChargerProtectionActive = isServiceRunning(ChargerRemovalService::class.java)
        isMotionProtectionActive = isServiceRunning(MotionDetectionService::class.java)
        isPocketProtectionActive = isServiceRunning(PocketRemovalService::class.java)
        
        val prefs = getSharedPreferences("protection_prefs", Context.MODE_PRIVATE)
        prefs.edit().apply {
            putBoolean("charger_active", isChargerProtectionActive)
            putBoolean("motion_active", isMotionProtectionActive)
            putBoolean("pocket_active", isPocketProtectionActive)
            apply()
        }
    }

    private fun setupButtons() {
        binding.viewIntrudersButton.setOnClickListener {
            startActivity(Intent(this, GalleryActivity::class.java))
        }

        binding.chargerRemovalButton.setOnClickListener {
            if (!isPhonePluggedIn && !isChargerProtectionActive) {
                Toast.makeText(this, "Please connect the charger first!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (checkAndRequestPermissions()) {
                toggleService(ChargerRemovalService::class.java)
            }
        }

        binding.motionDetectionButton.setOnClickListener {
            if (checkAndRequestPermissions()) {
                toggleService(MotionDetectionService::class.java)
            }
        }

        binding.pocketRemovalButton.setOnClickListener {
            if (checkAndRequestPermissions()) {
                toggleService(PocketRemovalService::class.java)
            }
        }
    }

    private fun checkAndRequestPermissions(): Boolean {
        if (!checkDeviceAdmin()) {
            requestDeviceAdmin()
            return false
        }
        if (!isAccessibilityServiceEnabled(this, AntiPowerOffService::class.java)) {
            requestAccessibilityPermission()
            return false
        }
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissionLauncher.launch(android.Manifest.permission.CAMERA)
            return false
        }
        return true
    }

    private fun checkDeviceAdmin(): Boolean {
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val component = ComponentName(this, MyDeviceAdminReceiver::class.java)
        return dpm.isAdminActive(component)
    }

    private fun requestDeviceAdmin() {
        val component = ComponentName(this, MyDeviceAdminReceiver::class.java)
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
        intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component)
        startActivity(intent)
    }

    private fun isAccessibilityServiceEnabled(context: Context, service: Class<out android.accessibilityservice.AccessibilityService>): Boolean {
        val expectedComponentName = ComponentName(context, service).flattenToString()
        val enabledServices = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        return enabledServices?.contains(expectedComponentName) == true
    }

    private fun requestAccessibilityPermission() {
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun toggleService(serviceClass: Class<*>) {
        if (isServiceRunning(serviceClass)) stopService(Intent(this, serviceClass))
        else startService(Intent(this, serviceClass))
        
        binding.root.postDelayed({
            updateServiceStates()
            updateUI()
        }, 100)
    }

    @SuppressLint("SetTextI18n")
    private fun updateUI() {
        // Charger UI
        binding.chargerRemovalStatusTextView.text = "Charger Protection: " + if (isChargerProtectionActive) "Active" else "Inactive"
        
        if (isChargerProtectionActive) {
            binding.chargerRemovalButton.text = "Stop Charger Protection"
            binding.chargerStatusIcon.setColorFilter(Color.parseColor("#4CAF50"))
            binding.chargerRemovalButton.setIconResource(android.R.drawable.ic_media_pause)
            binding.chargerRemovalButton.isEnabled = true
            binding.chargerRemovalButton.alpha = 1.0f
        } else {
            binding.chargerRemovalButton.text = "Activate Charger Protection"
            binding.chargerStatusIcon.setColorFilter(if (isPhonePluggedIn) Color.parseColor("#2196F3") else Color.parseColor("#F44336"))
            binding.chargerRemovalButton.setIconResource(android.R.drawable.ic_media_play)
            
            // Only enable button if plugged in
            if (isPhonePluggedIn) {
                binding.chargerRemovalButton.isEnabled = true
                binding.chargerRemovalButton.alpha = 1.0f
            } else {
                binding.chargerRemovalButton.isEnabled = true // Keep it clickable to show Toast
                binding.chargerRemovalButton.alpha = 0.5f
            }
        }

        // Motion UI
        binding.motionDetectionStatusTextView.text = "Motion Protection: " + if (isMotionProtectionActive) "Active" else "Inactive"
        if (isMotionProtectionActive) {
            binding.motionDetectionButton.text = "Stop Motion Protection"
            binding.motionStatusIcon.setColorFilter(Color.parseColor("#4CAF50"))
            binding.motionDetectionButton.setIconResource(android.R.drawable.ic_media_pause)
        } else {
            binding.motionDetectionButton.text = "Activate Motion Protection"
            binding.motionStatusIcon.setColorFilter(Color.parseColor("#F44336"))
            binding.motionDetectionButton.setIconResource(android.R.drawable.ic_media_play)
        }

        // Pocket UI
        binding.pocketRemovalStatusTextView.text = "Pocket Protection: " + if (isPocketProtectionActive) "Active" else "Inactive"
        if (isPocketProtectionActive) {
            binding.pocketRemovalButton.text = "Stop Pocket Protection"
            binding.pocketStatusIcon.setColorFilter(Color.parseColor("#4CAF50"))
            binding.pocketRemovalButton.setIconResource(android.R.drawable.ic_media_pause)
        } else {
            binding.pocketRemovalButton.text = "Activate Pocket Protection"
            binding.pocketStatusIcon.setColorFilter(Color.parseColor("#F44336"))
            binding.pocketRemovalButton.setIconResource(android.R.drawable.ic_media_play)
        }
    }

    private fun isServiceRunning(serviceClass: Class<*>): Boolean {
        val manager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        for (service in manager.getRunningServices(Int.MAX_VALUE)) {
            if (serviceClass.name == service.service.className) return true
        }
        return false
    }
}
