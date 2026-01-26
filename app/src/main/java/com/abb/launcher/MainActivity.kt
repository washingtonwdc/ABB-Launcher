package com.abb.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var clockText: TextView
    private lateinit var dateText: TextView
    private lateinit var batteryText: TextView
    private lateinit var appsGrid: GridLayout
    private lateinit var sosButton: CardView
    private lateinit var allAppsButton: CardView
    private lateinit var contactsButton: CardView

    private val PERMISSION_REQUEST_CODE = 100

    // Apps favoritos padrão (pacotes)
    private val defaultApps = listOf(
        AppShortcut("Telefone", listOf("com.android.dialer", "com.google.android.dialer")),
        AppShortcut("Mensagens", listOf("com.android.mms", "com.google.android.apps.messaging")),
        AppShortcut("WhatsApp", listOf("com.whatsapp")),
        AppShortcut("Câmera", listOf("com.android.camera", "com.google.android.GoogleCamera")),
        AppShortcut("Galeria", listOf("com.android.gallery3d", "com.google.android.apps.photos")),
        AppShortcut("Configurações", listOf("com.android.settings"))
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        initViews()
        setupClock()
        setupAppsGrid()
        setupButtons()
        requestPermissions()
        setupBackPressHandler()
    }

    private fun setupBackPressHandler() {
        // Launcher não deve responder ao botão voltar
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Não faz nada - é um launcher
            }
        })
    }

    private fun initViews() {
        clockText = findViewById(R.id.clockText)
        dateText = findViewById(R.id.dateText)
        batteryText = findViewById(R.id.batteryText)
        appsGrid = findViewById(R.id.appsGrid)
        sosButton = findViewById(R.id.sosButton)
        allAppsButton = findViewById(R.id.allAppsButton)
        contactsButton = findViewById(R.id.contactsButton)
    }

    private fun setupClock() {
        updateClock()
        // Atualiza o relógio a cada segundo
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
        
        // Atualiza bateria
        val batteryIntent = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
        batteryText.text = "🔋 $batteryPct%"
    }

    private fun setupAppsGrid() {
        appsGrid.removeAllViews()
        
        for (appShortcut in defaultApps) {
            val appView = createAppView(appShortcut)
            if (appView != null) {
                appsGrid.addView(appView)
            }
        }
    }

    private fun createAppView(appShortcut: AppShortcut): View? {
        val pm = packageManager
        var appInfo: android.content.pm.ApplicationInfo? = null
        var packageName: String? = null

        // Tenta encontrar o app instalado
        for (pkg in appShortcut.packages) {
            try {
                appInfo = pm.getApplicationInfo(pkg, 0)
                packageName = pkg
                break
            } catch (e: PackageManager.NameNotFoundException) {
                continue
            }
        }

        // Se não encontrou o app, não mostra
        if (appInfo == null || packageName == null) return null

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            setPadding(16, 24, 16, 24)
            layoutParams = GridLayout.LayoutParams().apply {
                width = 0
                height = GridLayout.LayoutParams.WRAP_CONTENT
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(8, 8, 8, 8)
            }
        }

        val card = CardView(this).apply {
            radius = 24f
            cardElevation = 8f
            setCardBackgroundColor(ContextCompat.getColor(context, R.color.card_background))
        }

        val innerLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            setPadding(24, 32, 24, 32)
        }

        val icon = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(120, 120)
            setImageDrawable(pm.getApplicationIcon(appInfo))
            contentDescription = appShortcut.name
        }

        val label = TextView(this).apply {
            text = appShortcut.name
            textSize = 18f
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            gravity = android.view.Gravity.CENTER
            setPadding(0, 16, 0, 0)
            maxLines = 1
        }

        innerLayout.addView(icon)
        innerLayout.addView(label)
        card.addView(innerLayout)
        container.addView(card)

        val finalPackageName = packageName
        container.setOnClickListener {
            launchApp(finalPackageName)
        }

        return container
    }

    private fun launchApp(packageName: String) {
        try {
            val intent = packageManager.getLaunchIntentForPackage(packageName)
            if (intent != null) {
                startActivity(intent)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun setupButtons() {
        // Botão SOS
        sosButton.setOnClickListener {
            startActivity(Intent(this, SOSActivity::class.java))
        }

        // Botão Todos os Apps
        allAppsButton.setOnClickListener {
            startActivity(Intent(this, AllAppsActivity::class.java))
        }

        // Botão Contatos
        contactsButton.setOnClickListener {
            startActivity(Intent(this, ContactsActivity::class.java))
        }
    }

    private fun requestPermissions() {
        val permissions = arrayOf(
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.SEND_SMS,
            Manifest.permission.ACCESS_FINE_LOCATION
        )

        val permissionsToRequest = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (permissionsToRequest.isNotEmpty()) {
            ActivityCompat.requestPermissions(
                this,
                permissionsToRequest.toTypedArray(),
                PERMISSION_REQUEST_CODE
            )
        }
    }

    data class AppShortcut(
        val name: String,
        val packages: List<String>
    )
}

