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

class MainActivity : AppCompatActivity() {

    private lateinit var clockText: TextView
    private lateinit var dateText: TextView
    private lateinit var batteryText: TextView
    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: DynamicGridAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        initViews()
        setupClock()
        setupDynamicGrid()
        setupBackPressHandler()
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
        val level = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
        batteryText.text = "🔋 $batteryPct%"
    }

    private fun setupDynamicGrid() {
        val config = ConfigLoader.loadConfig(this)
        
        if (config == null) {
            Toast.makeText(this, "Erro ao carregar configuração", Toast.LENGTH_LONG).show()
            return
        }

        // Configuração da Grade
        // Assumindo a primeira página por enquanto
        val page = config.gridLayout.pages.firstOrNull()
        val items = page?.items ?: emptyList()

        val spanCount = config.gridLayout.columns
        val layoutManager = GridLayoutManager(this, spanCount)
        
        // Configura spans dinâmicos (botões largos)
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
