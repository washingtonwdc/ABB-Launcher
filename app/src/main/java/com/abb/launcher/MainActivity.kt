package com.abb.launcher

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.BatteryManager
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.abb.launcher.model.GridItem
import com.abb.launcher.model.ItemType
import com.abb.launcher.ui.DynamicGridAdapter
import com.abb.launcher.utils.ConfigLoader
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity(), android.speech.tts.TextToSpeech.OnInitListener {

    private lateinit var clockText: TextView
    private lateinit var dateText: TextView
    private lateinit var batteryText: TextView
    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: DynamicGridAdapter
    private lateinit var tts: android.speech.tts.TextToSpeech

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tts = android.speech.tts.TextToSpeech(this, this)

        initViews()
        setupClock()
        setupDynamicGrid()
        setupBackPressHandler()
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
        dateText.text = dateFormat.format(Date()).replaceFirstChar { it.uppercase() }
        
        val batteryIntent = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (batteryIntent == null) {
            batteryText.text = getString(R.string.battery_unknown)
            batteryText.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            return
        }

        val level = batteryIntent.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)
        val scale = batteryIntent.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) {
            batteryText.text = getString(R.string.battery_unknown)
            batteryText.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            return
        }
        val status = batteryIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val batteryPct = (level * 100 / scale)
        val batteryIcon = if (isCharging) "⚡" else "🔋"
        val batteryLabel = when {
            isCharging -> getString(R.string.battery_charging)
            batteryPct <= 15 -> getString(R.string.battery_low)
            batteryPct <= 35 -> getString(R.string.battery_medium)
            else -> getString(R.string.battery_ok)
        }
        batteryText.text = getString(R.string.battery_status_format, batteryIcon, batteryLabel, batteryPct)
        batteryText.contentDescription = getString(
            R.string.battery_status_format,
            "",
            batteryLabel,
            batteryPct
        ).trim()
        val batteryColor = when {
            isCharging -> R.color.accent_yellow
            batteryPct <= 15 -> R.color.error
            batteryPct <= 35 -> R.color.warning
            else -> R.color.success
        }
        batteryText.setTextColor(ContextCompat.getColor(this, batteryColor))
    }

    private fun setupDynamicGrid() {
        val config = ConfigLoader.loadConfig(this)
        
        if (config == null) {
            Toast.makeText(this, "Erro ao carregar configuração", Toast.LENGTH_LONG).show()
            return
        }

        // Configuração da Grade
        val page = config.gridLayout.pages.firstOrNull()
        val items = page?.items ?: emptyList()

        val spanCount = config.gridLayout.columns
        val layoutManager = GridLayoutManager(this, spanCount)
        
        layoutManager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int): Int {
                return items.getOrNull(position)?.colSpan ?: 1
            }
        }

        recyclerView.layoutManager = layoutManager
        
        adapter = DynamicGridAdapter(this, items) { item ->
            handleItemClick(item)
        }
        recyclerView.adapter = adapter
    }

    private fun handleItemClick(item: GridItem) {
        // Feedback de Voz
        tts.speak(item.label, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, null)
        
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
                    "SETUP" -> {
                        startActivity(Intent(this, SetupWizardActivity::class.java))
                    }
                    else -> Toast.makeText(this, "Ação não implementada: ${item.action}", Toast.LENGTH_SHORT).show()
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
                Toast.makeText(this, "App não instalado: $packageName", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Erro ao abrir app", Toast.LENGTH_SHORT).show()
        }
    }
}
