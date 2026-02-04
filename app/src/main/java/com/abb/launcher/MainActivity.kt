package com.abb.launcher

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.abb.launcher.model.GridItem
import com.abb.launcher.model.ItemType
import com.abb.launcher.ui.DynamicGridAdapter
import com.abb.launcher.utils.ConfigLoader
import java.text.SimpleDateFormat
import java.util.*

import android.Manifest
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity(), android.speech.tts.TextToSpeech.OnInitListener {

    private val REQUIRED_PERMISSIONS = mutableListOf(
        Manifest.permission.CALL_PHONE,
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.SEND_SMS,
        Manifest.permission.ACCESS_FINE_LOCATION
    ).apply {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }.toTypedArray()

    private lateinit var clockText: TextView
    private lateinit var dateText: TextView
    private lateinit var yearText: TextView
    private lateinit var batteryText: TextView
    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: DynamicGridAdapter
    private lateinit var tts: android.speech.tts.TextToSpeech
    private var batteryReceiver: com.abb.launcher.features.monitor.BatteryReceiver? = null
    private var isFlashlightOn = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            setContentView(R.layout.activity_main)

            tts = android.speech.tts.TextToSpeech(this, this)
            
            // Register Battery Receiver dynamically
            batteryReceiver = com.abb.launcher.features.monitor.BatteryReceiver()
            val filter = android.content.IntentFilter(Intent.ACTION_BATTERY_LOW)
            registerReceiver(batteryReceiver, filter)

            initViews()
            setupClock()
            setupDynamicGrid()
            setupBackPressHandler()
            checkPermissions()
            startFallDetection()
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, getString(R.string.error_fatal, e.message), Toast.LENGTH_LONG).show()
        }
    }

    private fun checkPermissions() {
        val missingPermissions = REQUIRED_PERMISSIONS.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        
        if (missingPermissions.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missingPermissions.toTypedArray(), 100)
        }
    }

    private fun startFallDetection() {
        val serviceIntent = Intent(this, com.abb.launcher.features.health.FallDetectionService::class.java)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
    }

    override fun onInit(status: Int) {
        if (status == android.speech.tts.TextToSpeech.SUCCESS) {
            val result = tts.setLanguage(Locale("pt", "BR"))
            if (result == android.speech.tts.TextToSpeech.LANG_MISSING_DATA || result == android.speech.tts.TextToSpeech.LANG_NOT_SUPPORTED) {
                // Falha silenciosa ou log
            }
        }
    }
    
    override fun onDestroy() {
        if (::tts.isInitialized) {
            tts.stop()
            tts.shutdown()
        }
        
        if (batteryReceiver != null) {
            try {
                unregisterReceiver(batteryReceiver)
            } catch (e: IllegalArgumentException) {
                // Ignore if not registered
            }
        }
        super.onDestroy()
    }

    private fun setupBackPressHandler() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Launcher não sai
            }
        })
    }

    private fun initViews() {
        clockText = findViewById(R.id.clockText)
        dateText = findViewById(R.id.dateText)
        batteryText = findViewById(R.id.batteryText)
        recyclerView = findViewById(R.id.appsRecyclerView)
    }

    private fun setupClock() {
        updateClock()
        clockText.postDelayed(object : Runnable {
            override fun run() {
                updateClock()
                clockText.postDelayed(this, 1000)
            }
        }, 1000)
    }

    private fun updateClock() {
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateFormat = SimpleDateFormat("EEEE, dd 'de' MMMM", Locale("pt", "BR"))
        
        clockText.text = timeFormat.format(Date())
        dateText.text = dateFormat.format(Date()).uppercase()
        
        val batteryIntent = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
        batteryText.text = "$batteryPct%"
    }

    private fun setupDynamicGrid() {
        try {
            val config = ConfigLoader.loadConfig(this)
            
            if (config == null) {
                // Fallback visual se config falhar
                return
            }

            val page = config.gridLayout.pages.firstOrNull()
            val items = page?.items ?: emptyList()

            val rawSpan = config.gridLayout.columns
            val spanCount = if (rawSpan > 0) rawSpan else 2

            val layoutManager = GridLayoutManager(this, spanCount)
            
            layoutManager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int {
                    val itemSpan = items.getOrNull(position)?.colSpan ?: 1
                    return if (itemSpan <= spanCount) itemSpan else spanCount // Proteção
                }
            }

            recyclerView.layoutManager = layoutManager
            
            adapter = DynamicGridAdapter(this, items) { item ->
                handleItemClick(item)
            }
            recyclerView.adapter = adapter
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.error_grid, e.message), Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleItemClick(item: GridItem) {
        // Feedback de Voz
        if (::tts.isInitialized) {
            try {
                tts.speak(item.label, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, null)
            } catch (e: Exception) {
                // Evita crash em dispositivos com TTS indisponível
            }
        }
        
        // Pequeno delay para permitir ouvir o inicio? 
        // Vamos lançar direto por enquanto para não travar UI.
        
        when (item.type) {
            ItemType.APP -> {
                if (item.packageName != null) {
                    launchApp(item.packageName)
                }
            }
            ItemType.SHORTCUT -> {
                when (item.action) {
                    "SOS" -> startActivity(Intent(this, SOSActivity::class.java))
                    "CONTACTS" -> startActivity(Intent(this, ContactsActivity::class.java))
                    "ALL_APPS" -> startActivity(Intent(this, AllAppsActivity::class.java))
                    "DIALER" -> {
                        startActivity(Intent(this, DialerActivity::class.java))
                    }
                    "SMS" -> {
                        startActivity(Intent(this, SmsActivity::class.java))
                    }
                    "SETUP" -> startActivity(Intent(this, SettingsActivity::class.java))
                    "MAGNIFIER" -> startActivity(Intent(this, com.abb.launcher.features.tools.MagnifierActivity::class.java))
                    "FLASHLIGHT" -> {
                         toggleFlashlight()
                    }
                    "MEDICINE" -> startActivity(Intent(this, com.abb.launcher.features.health.MedicineActivity::class.java))
                    "CAMERA" -> {
                        val intent = Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                        if (intent.resolveActivity(packageManager) != null) {
                            startActivity(intent)
                        } else {
                            Toast.makeText(this, getString(R.string.error_camera_not_found), Toast.LENGTH_SHORT).show()
                        }
                    }
                    "GALLERY" -> {
                         val intent = Intent(Intent.ACTION_MAIN)
                         intent.addCategory(Intent.CATEGORY_APP_GALLERY)
                         if (intent.resolveActivity(packageManager) != null) {
                             startActivity(intent)
                         } else {
                             // Fallback
                             val intentView = Intent(Intent.ACTION_VIEW)
                             intentView.type = "image/*"
                             if (intentView.resolveActivity(packageManager) != null) {
                                 startActivity(intentView)
                             } else {
                                 Toast.makeText(this, getString(R.string.error_gallery_not_found), Toast.LENGTH_SHORT).show()
                             }
                         }
                    }
                    else -> Toast.makeText(this, getString(R.string.error_action_not_implemented, item.action), Toast.LENGTH_SHORT).show()
                }
            }
            else -> {}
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
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.error_open_app), Toast.LENGTH_SHORT).show()
        }
    }

    private fun toggleFlashlight() {
        try {
            val cameraManager = getSystemService(android.content.Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                val characteristics = cameraManager.getCameraCharacteristics(id)
                characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (cameraId == null) {
                Toast.makeText(this, getString(R.string.error_flashlight), Toast.LENGTH_SHORT).show()
                return
            }
            isFlashlightOn = !isFlashlightOn
            cameraManager.setTorchMode(cameraId, isFlashlightOn)
            
            val status = if (isFlashlightOn) getString(R.string.flashlight_status_on) else getString(R.string.flashlight_status_off)
            Toast.makeText(this, getString(R.string.flashlight_status, status), Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.error_flashlight_details, e.message), Toast.LENGTH_SHORT).show()
            isFlashlightOn = false
        }
    }
}
