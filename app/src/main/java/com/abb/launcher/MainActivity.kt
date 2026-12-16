package com.abb.launcher

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.net.Uri
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AlertDialog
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
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity(), android.speech.tts.TextToSpeech.OnInitListener {

    companion object {
        private const val REQUEST_PERMISSIONS_CODE = 100
    }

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

    private val timeReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_TIME_TICK) {
                updateClock()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            setContentView(R.layout.activity_main)

            tts = android.speech.tts.TextToSpeech(this, this)
            
            // Register Battery Receiver dynamically
            batteryReceiver = com.abb.launcher.features.monitor.BatteryReceiver()
            val filter = android.content.IntentFilter(Intent.ACTION_BATTERY_LOW)
            ContextCompat.registerReceiver(this, batteryReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

            initViews()
            setupClock()
            setupDynamicGrid()
            setupBackPressHandler()
            checkPermissions()
            startFallDetection()
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Erro fatal: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onResume() {
        super.onResume()
        ContextCompat.registerReceiver(
            this,
            timeReceiver,
            android.content.IntentFilter(Intent.ACTION_TIME_TICK),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        updateClock() // Update immediately on resume
    }

    override fun onPause() {
        super.onPause()
        try {
            unregisterReceiver(timeReceiver)
        } catch (e: IllegalArgumentException) {
            // Ignore if not registered
        }
    }

    private fun checkPermissions() {
        val missingPermissions = REQUIRED_PERMISSIONS.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        
        if (missingPermissions.isNotEmpty()) {
            showPermissionsExplanation(missingPermissions.toTypedArray())
        }
    }

    private fun showPermissionsExplanation(permissions: Array<String>) {
        // Mensagem simples e direta, em linguagem acessível
        AlertDialog.Builder(this)
            .setTitle("Permissões importantes")
            .setMessage(
                "Para funcionar bem para você, este launcher precisa de:\n\n" +
                        "• Telefone e Contatos: para fazer ligações e mostrar seus contatos.\n" +
                        "• SMS e Localização: para enviar avisos de SOS com sua localização.\n" +
                        "• Notificações (opcional): para ler mensagens em voz alta.\n\n" +
                        "Toque em \"Permitir\" na próxima tela. Você pode mudar isso depois em Ajustes > Apps."
            )
            .setPositiveButton("Entendi") { _, _ ->
                ActivityCompat.requestPermissions(this, permissions, REQUEST_PERMISSIONS_CODE)
            }
            .setNegativeButton("Agora não", null)
            .show()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode != REQUEST_PERMISSIONS_CODE) return

        var deniedCritical = false

        permissions.forEachIndexed { index, permission ->
            val granted = grantResults.getOrNull(index) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                // Verifica se marcou "Não perguntar novamente"
                val showRationale = ActivityCompat.shouldShowRequestPermissionRationale(this, permission)
                if (!showRationale) {
                    deniedCritical = true
                }
            }
        }

        if (deniedCritical) {
            AlertDialog.Builder(this)
                .setTitle("Permissões bloqueadas")
                .setMessage(
                    "Algumas permissões foram bloqueadas. Sem elas, recursos como ligações rápidas e SOS podem não funcionar.\n\n" +
                            "Se quiser ativar depois, abra:\n" +
                            "Ajustes do sistema > Apps > ABB Launcher > Permissões."
                )
                .setPositiveButton("Abrir ajustes") { _, _ ->
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.fromParts("package", packageName, null)
                    )
                    startActivity(intent)
                }
                .setNegativeButton("Fechar", null)
                .show()
        } else {
            Toast.makeText(this, "Permissões configuradas com sucesso.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startFallDetection() {
        try {
            val serviceIntent = Intent(this, com.abb.launcher.features.health.FallDetectionService::class.java)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
        } catch (e: Exception) {
            e.printStackTrace()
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
    }

    private fun updateClock() {
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateFormat = SimpleDateFormat("EEEE, dd 'de' MMMM", Locale("pt", "BR"))
        
        clockText.text = timeFormat.format(Date())
        dateText.text = dateFormat.format(Date()).uppercase()
        
        try {
            val batteryIntent = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1) ?: -1
            val batteryPct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
            batteryText.text = "$batteryPct%"
        } catch (e: Exception) {
            batteryText.text = "--%"
        }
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

            // Adapta a densidade da grade conforme perfil de visão
            val isLowVision = config.userProfile.visionLevel.equals("low_vision", ignoreCase = true)
            val spanCount = when {
                isLowVision -> 2 // Menos colunas, itens maiores
                rawSpan > 0 -> rawSpan
                else -> 3
            }

            val layoutManager = GridLayoutManager(this, spanCount)
            
            layoutManager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int {
                    val itemSpan = items.getOrNull(position)?.colSpan ?: 1
                    return if (itemSpan <= spanCount) itemSpan else spanCount // Proteção
                }
            }

            recyclerView.layoutManager = layoutManager

            // Ajusta padding vertical levemente para perfis com baixa visão
            if (isLowVision) {
                val padding = resources.getDimensionPixelSize(R.dimen.grid_padding_low_vision)
                recyclerView.setPadding(padding, padding, padding, padding)
            }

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
        // Feedback de Voz (evita crash se TTS não estiver pronto)
        if (::tts.isInitialized) {
            tts.speak(item.label, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, null)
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
                            Toast.makeText(this, "Câmera não encontrada", Toast.LENGTH_SHORT).show()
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
                                 Toast.makeText(this, "Galeria não encontrada", Toast.LENGTH_SHORT).show()
                             }
                         }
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

    private fun toggleFlashlight() {
        try {
            val cameraManager = getSystemService(android.content.Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
            val cameraId = cameraManager.cameraIdList.firstOrNull()
            if (cameraId == null) {
                Toast.makeText(this, "Lanterna indisponível neste aparelho", Toast.LENGTH_SHORT).show()
                return
            }
            isFlashlightOn = !isFlashlightOn
            cameraManager.setTorchMode(cameraId, isFlashlightOn)
            
            val status = if (isFlashlightOn) "Ligada" else "Desligada"
            Toast.makeText(this, "Lanterna $status", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Erro na lanterna: ${e.message}", Toast.LENGTH_SHORT).show()
            isFlashlightOn = false
        }
    }
}
