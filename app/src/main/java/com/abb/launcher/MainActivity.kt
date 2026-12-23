package com.abb.launcher

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.abb.launcher.features.health.FallDetectionService
import com.abb.launcher.features.health.MedicineActivity
import com.abb.launcher.features.monitor.BatteryReceiver
import com.abb.launcher.features.tools.MagnifierActivity
import com.abb.launcher.model.GridItem
import com.abb.launcher.model.ItemType
import com.abb.launcher.ui.DynamicGridAdapter
import com.abb.launcher.utils.ConfigLoader
import com.abb.launcher.utils.CrashReporter
import com.abb.launcher.utils.HardwareUtils
import com.abb.launcher.utils.PhoneUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    companion object {
        private const val REQUEST_PERMISSIONS_CODE = 100
        private const val PREF_PERMISSIONS_DISMISSED = "permissions_prompt_dismissed"
    }

    private val requiredPermissions: Array<String> by lazy {
        mutableListOf(
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.SEND_SMS,
            Manifest.permission.ACCESS_FINE_LOCATION
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    private lateinit var clockText: TextView
    private lateinit var dateText: TextView
    private lateinit var batteryText: TextView
    private lateinit var recyclerView: RecyclerView
    private var adapter: DynamicGridAdapter? = null
    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var batteryReceiver: BatteryReceiver? = null
    private var isFlashlightOn = false

    private val timeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_TIME_TICK) {
                updateClock()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            val initialConfig = ConfigLoader.loadConfig(this)
            CrashReporter.init(
                context = applicationContext,
                visionLevel = initialConfig?.userProfile?.visionLevel,
                dexterity = initialConfig?.userProfile?.dexterity,
                hasSosContact = initialConfig?.sosConfiguration?.contacts
                    ?.any { PhoneUtils.isValidPhoneNumber(it) } == true
            )

            setContentView(R.layout.activity_main)

            tts = TextToSpeech(this, this)

            batteryReceiver = BatteryReceiver()
            val filter = IntentFilter(Intent.ACTION_BATTERY_LOW)
            ContextCompat.registerReceiver(this, batteryReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

            initViews()
            updateClock()
            setupDynamicGrid()
            setupBackPressHandler()
            checkPermissions()
            startFallDetectionIfEnabled()
        } catch (e: Exception) {
            CrashReporter.recordException("MainActivity.onCreate", e)
            Toast.makeText(this, "Erro fatal: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onResume() {
        super.onResume()
        ContextCompat.registerReceiver(
            this,
            timeReceiver,
            IntentFilter(Intent.ACTION_TIME_TICK),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        updateClock()
        // Reload grid in case user changed profile via SetupWizard or RemoteConfig
        setupDynamicGrid()
    }

    override fun onPause() {
        super.onPause()
        try {
            unregisterReceiver(timeReceiver)
        } catch (_: IllegalArgumentException) {
            // Not registered
        }
    }

    private fun checkPermissions() {
        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean(PREF_PERMISSIONS_DISMISSED, false)) return

        val missingPermissions = requiredPermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missingPermissions.isNotEmpty()) {
            showPermissionsExplanation(missingPermissions.toTypedArray())
        }
    }

    private fun showPermissionsExplanation(permissions: Array<String>) {
        AlertDialog.Builder(this)
            .setTitle(R.string.permissions_dialog_title)
            .setMessage(R.string.permissions_dialog_message)
            .setPositiveButton(R.string.understood_button) { _, _ ->
                ActivityCompat.requestPermissions(this, permissions, REQUEST_PERMISSIONS_CODE)
            }
            .setNegativeButton(R.string.not_now_button) { _, _ ->
                getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(PREF_PERMISSIONS_DISMISSED, true)
                    .apply()
            }
            .show()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode != REQUEST_PERMISSIONS_CODE) return

        var deniedPermanently = false
        permissions.forEachIndexed { index, permission ->
            val granted = grantResults.getOrNull(index) == PackageManager.PERMISSION_GRANTED
            if (!granted && !ActivityCompat.shouldShowRequestPermissionRationale(this, permission)) {
                deniedPermanently = true
            }
        }

        if (deniedPermanently) {
            AlertDialog.Builder(this)
                .setTitle(R.string.permissions_blocked_title)
                .setMessage(R.string.permissions_blocked_message)
                .setPositiveButton(R.string.open_settings_button) { _, _ ->
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", packageName, null)
                    )
                    startActivity(intent)
                }
                .setNegativeButton(R.string.close_button, null)
                .show()
        } else {
            Toast.makeText(this, getString(R.string.permissions_configured), Toast.LENGTH_SHORT).show()
        }
    }

    private fun startFallDetectionIfEnabled() {
        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean(FallDetectionService.PREF_FALL_DETECTION_ENABLED, true)) return

        try {
            val serviceIntent = Intent(this, FallDetectionService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale("pt", "BR"))
            isTtsReady = result != TextToSpeech.LANG_MISSING_DATA &&
                result != TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null

        batteryReceiver?.let { receiver ->
            try {
                unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {}
        }
        batteryReceiver = null
        super.onDestroy()
    }

    private fun setupBackPressHandler() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Launcher home screen does not exit on back press
            }
        })
    }

    private fun initViews() {
        clockText = findViewById(R.id.clockText)
        dateText = findViewById(R.id.dateText)
        batteryText = findViewById(R.id.batteryText)
        recyclerView = findViewById(R.id.appsRecyclerView)
    }

    private fun updateClock() {
        val now = Date()
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateFormat = SimpleDateFormat("EEEE, dd 'de' MMMM", Locale("pt", "BR"))

        clockText.text = timeFormat.format(now)
        dateText.text = dateFormat.format(now).uppercase(Locale("pt", "BR"))

        val batteryPct = HardwareUtils.readBatteryPercentage(this)
        batteryText.text = batteryPct?.let { "$it%" } ?: "--%"
    }

    private fun setupDynamicGrid() {
        try {
            val config = ConfigLoader.loadConfig(this) ?: return
            val items = config.gridLayout.pages.firstOrNull()?.items ?: emptyList()
            val rawSpan = config.gridLayout.columns

            val isLowVision = config.userProfile.visionLevel.equals("low_vision", ignoreCase = true)
            val spanCount = when {
                rawSpan > 0 -> rawSpan.coerceAtMost(if (isLowVision) 2 else 3)
                isLowVision -> 2
                else -> 2
            }

            val layoutManager = GridLayoutManager(this, spanCount)
            layoutManager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int {
                    val itemSpan = items.getOrNull(position)?.colSpan ?: 1
                    return itemSpan.coerceIn(1, spanCount)
                }
            }

            recyclerView.layoutManager = layoutManager

            val padding = if (isLowVision) {
                resources.getDimensionPixelSize(R.dimen.grid_padding_low_vision)
            } else {
                resources.getDimensionPixelSize(R.dimen.grid_padding_default)
            }
            recyclerView.setPadding(padding, padding, padding, padding)

            val fontScale = config.visualSettings.fontScale
            val highContrast = config.visualSettings.highContrastColors

            adapter = DynamicGridAdapter(this, items, fontScale, highContrast) { item ->
                handleItemClick(item)
            }
            recyclerView.adapter = adapter
        } catch (e: Exception) {
            Toast.makeText(this, "Erro Grid: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleItemClick(item: GridItem) {
        if (isTtsReady) {
            tts?.speak(item.label, TextToSpeech.QUEUE_FLUSH, null, "grid_${item.id}")
        }

        when (item.type) {
            ItemType.APP -> {
                item.packageName?.let { launchApp(it) }
            }
            ItemType.SHORTCUT -> {
                when (item.action) {
                    "SOS" -> startActivity(Intent(this, SOSActivity::class.java))
                    "CONTACTS" -> startActivity(Intent(this, ContactsActivity::class.java))
                    "ALL_APPS" -> startActivity(Intent(this, AllAppsActivity::class.java))
                    "DIALER" -> startActivity(Intent(this, DialerActivity::class.java))
                    "SMS" -> startActivity(Intent(this, SmsActivity::class.java))
                    "SETUP" -> startActivity(Intent(this, SettingsActivity::class.java))
                    "MAGNIFIER" -> startActivity(Intent(this, MagnifierActivity::class.java))
                    "FLASHLIGHT" -> toggleFlashlight()
                    "MEDICINE" -> startActivity(Intent(this, MedicineActivity::class.java))
                    "CAMERA" -> {
                        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                        if (intent.resolveActivity(packageManager) != null) {
                            startActivity(intent)
                        } else {
                            Toast.makeText(this, getString(R.string.error_camera_not_found), Toast.LENGTH_SHORT).show()
                        }
                    }
                    "GALLERY" -> openGallery()
                    else -> Toast.makeText(this, "Ação não implementada: ${item.action}", Toast.LENGTH_SHORT).show()
                }
            }
            else -> Unit
        }
    }

    private fun openGallery() {
        val mainGallery = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_APP_GALLERY)
        }
        if (mainGallery.resolveActivity(packageManager) != null) {
            startActivity(mainGallery)
            return
        }
        val fallback = Intent(Intent.ACTION_VIEW).apply { type = "image/*" }
        if (fallback.resolveActivity(packageManager) != null) {
            startActivity(fallback)
        } else {
            Toast.makeText(this, getString(R.string.error_gallery_not_found), Toast.LENGTH_SHORT).show()
        }
    }

    private fun launchApp(packageName: String) {
        try {
            val intent = packageManager.getLaunchIntentForPackage(packageName)
            if (intent != null) {
                startActivity(intent)
            } else {
                Toast.makeText(this, getString(R.string.error_app_not_installed, packageName), Toast.LENGTH_SHORT).show()
            }
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.error_open_app), Toast.LENGTH_SHORT).show()
        }
    }

    private fun toggleFlashlight() {
        try {
            val cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = HardwareUtils.findFlashCameraId(cameraManager)
            if (cameraId == null) {
                Toast.makeText(this, getString(R.string.error_flashlight), Toast.LENGTH_SHORT).show()
                return
            }
            isFlashlightOn = !isFlashlightOn
            cameraManager.setTorchMode(cameraId, isFlashlightOn)

            val statusRes = if (isFlashlightOn) R.string.flashlight_on else R.string.flashlight_off
            Toast.makeText(this, getString(statusRes), Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.error_flashlight), Toast.LENGTH_SHORT).show()
            isFlashlightOn = false
        }
    }
}
