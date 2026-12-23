package com.abb.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.abb.launcher.features.health.FallDetectionService
import com.abb.launcher.features.health.Medicine
import com.abb.launcher.features.health.MedicineActivity
import com.abb.launcher.features.health.MedicineRepository
import com.abb.launcher.features.health.MedicineScheduleHelper
import com.abb.launcher.features.monitor.BatteryReceiver
import com.abb.launcher.features.tools.MagnifierActivity
import com.abb.launcher.model.GridItem
import com.abb.launcher.model.ItemType
import com.abb.launcher.ui.DynamicGridAdapter
import com.abb.launcher.utils.BatteryStatusHelper
import com.abb.launcher.utils.ConfigLoader
import com.abb.launcher.utils.CrashReporter
import com.abb.launcher.utils.HardwareUtils
import com.abb.launcher.utils.PhoneUtils
import com.abb.launcher.utils.SeniorPrefs
import com.abb.launcher.utils.SeniorTheme
import com.abb.launcher.utils.SeniorThemePalette
import com.abb.launcher.utils.SosHoldHelper
import com.abb.launcher.utils.TouchGuard
import com.google.android.material.card.MaterialCardView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    companion object {
        private const val REQUEST_PERMISSIONS_CODE = 100
        private const val PREF_PERMISSIONS_DISMISSED = "permissions_prompt_dismissed"
        private const val HOLD_TICK_MS = 40L
        private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")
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

    private lateinit var mainRoot: LinearLayout
    private lateinit var clockHeader: LinearLayout
    private lateinit var batteryPill: LinearLayout
    private lateinit var batteryIcon: ImageView
    private lateinit var clockText: TextView
    private lateinit var dateText: TextView
    private lateinit var batteryText: TextView
    private lateinit var btnSpeakClock: TextView
    private lateinit var sosSetupHint: TextView
    private lateinit var nextMedicineCard: MaterialCardView
    private lateinit var nextMedicineTitle: TextView
    private lateinit var nextMedicineSubtitle: TextView
    private lateinit var btnMarkMedicineTaken: AppCompatButton
    private lateinit var recyclerView: RecyclerView
    private lateinit var paginationBar: LinearLayout
    private lateinit var btnPrevPage: AppCompatButton
    private lateinit var btnNextPage: AppCompatButton
    private lateinit var pageIndicatorText: TextView
    private lateinit var homeSosHoldCard: MaterialCardView
    private lateinit var homeSosHoldLabel: TextView
    private lateinit var homeSosHoldProgress: ProgressBar

    private var adapter: DynamicGridAdapter? = null
    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var batteryReceiver: BatteryReceiver? = null
    private var isFlashlightOn = false

    private var allVisibleItems: List<GridItem> = emptyList()
    private var currentPageIndex: Int = 0
    private var pageSize: Int = 6
    private var currentSpanCount: Int = 2

    private val holdHandler = Handler(Looper.getMainLooper())
    private var sosHoldActive = false
    private var sosHoldStartMs = 0L
    private var sosHoldLastSecondAnnounced = -1

    private val timeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_TIME_TICK) {
                updateClock()
                updateNextMedicineBanner()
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
            applySeniorTheme()
            updateClock()
            setupDynamicGrid()
            updateNextMedicineBanner()
            setupBackPressHandler()
            checkPermissions()
            startFallDetectionIfEnabled()
        } catch (e: Exception) {
            CrashReporter.recordException("MainActivity.onCreate", e)
            Toast.makeText(this, getString(R.string.error_generic_friendly), Toast.LENGTH_LONG).show()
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
        applySeniorTheme()
        updateClock()
        updateHomeSosIdleLabel()
        setupDynamicGrid()
        updateNextMedicineBanner()
    }

    override fun onPause() {
        super.onPause()
        cancelHomeSosHold(announceCancel = false)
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
            CrashReporter.recordException("MainActivity.startFallDetectionIfEnabled", e)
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
        cancelHomeSosHold(announceCancel = false)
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
                if (currentPageIndex > 0) {
                    currentPageIndex = 0
                    renderCurrentPage()
                }
            }
        })
    }

    private fun initViews() {
        mainRoot = findViewById(R.id.mainRoot)
        clockHeader = findViewById(R.id.clockHeader)
        batteryPill = findViewById(R.id.batteryPill)
        batteryIcon = findViewById(R.id.batteryIcon)
        clockText = findViewById(R.id.clockText)
        dateText = findViewById(R.id.dateText)
        batteryText = findViewById(R.id.batteryText)
        btnSpeakClock = findViewById(R.id.btnSpeakClock)
        sosSetupHint = findViewById(R.id.sosSetupHint)
        nextMedicineCard = findViewById(R.id.nextMedicineCard)
        nextMedicineTitle = findViewById(R.id.nextMedicineTitle)
        nextMedicineSubtitle = findViewById(R.id.nextMedicineSubtitle)
        btnMarkMedicineTaken = findViewById(R.id.btnMarkMedicineTaken)
        recyclerView = findViewById(R.id.appsRecyclerView)
        paginationBar = findViewById(R.id.paginationBar)
        btnPrevPage = findViewById(R.id.btnPrevPage)
        btnNextPage = findViewById(R.id.btnNextPage)
        pageIndicatorText = findViewById(R.id.pageIndicatorText)
        homeSosHoldCard = findViewById(R.id.homeSosHoldCard)
        homeSosHoldLabel = findViewById(R.id.homeSosHoldLabel)
        homeSosHoldProgress = findViewById(R.id.homeSosHoldProgress)

        TouchGuard.attachSafeClick(clockHeader, this, "home_clock") { speakCurrentTimeAndBattery() }
        TouchGuard.attachSafeClick(btnSpeakClock, this, "home_clock_btn") { speakCurrentTimeAndBattery() }

        TouchGuard.attachSafeClick(sosSetupHint, this, "home_sos_hint") {
            startActivity(Intent(this, SetupWizardActivity::class.java))
        }

        TouchGuard.attachSafeClick(btnPrevPage, this, "home_prev_page") {
            if (currentPageIndex > 0) {
                currentPageIndex--
                renderCurrentPage()
                speakIfEnabled(getString(R.string.home_page_announced, currentPageIndex + 1))
            }
        }

        TouchGuard.attachSafeClick(btnNextPage, this, "home_next_page") {
            val totalPages = totalPageCount()
            if (currentPageIndex < totalPages - 1) {
                currentPageIndex++
                renderCurrentPage()
                speakIfEnabled(getString(R.string.home_page_announced, currentPageIndex + 1))
            }
        }

        setupHomeThumbSosHold()
    }

    private val homeSosTickRunnable = object : Runnable {
        override fun run() {
            if (!sosHoldActive) return
            val holdSeconds = SeniorPrefs.getSosHoldSeconds(this@MainActivity)
            val totalMs = SosHoldHelper.holdDurationMs(holdSeconds)
            val elapsed = System.currentTimeMillis() - sosHoldStartMs
            val progress = SosHoldHelper.calculateProgressPercent(elapsed, totalMs)
            homeSosHoldProgress.progress = progress

            val remainingSec = (((totalMs - elapsed) + 999L) / 1000L).toInt().coerceAtLeast(1)
            homeSosHoldLabel.text = getString(R.string.sos_hold_progress_label, remainingSec)

            if (remainingSec != sosHoldLastSecondAnnounced) {
                sosHoldLastSecondAnnounced = remainingSec
                TouchGuard.performGentleHaptic(homeSosHoldCard, SeniorPrefs.isHapticFeedbackEnabled(this@MainActivity))
            }

            if (elapsed >= totalMs) {
                sosHoldActive = false
                homeSosHoldProgress.progress = 100
                updateHomeSosIdleLabel()
                openSosAfterHoldConfirmed()
            } else {
                holdHandler.postDelayed(this, HOLD_TICK_MS)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupHomeThumbSosHold() {
        updateHomeSosIdleLabel()
        homeSosHoldCard.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    sosHoldActive = true
                    sosHoldStartMs = System.currentTimeMillis()
                    sosHoldLastSecondAnnounced = -1
                    homeSosHoldProgress.progress = 0
                    val holdSeconds = SeniorPrefs.getSosHoldSeconds(this)
                    homeSosHoldLabel.text = getString(R.string.sos_hold_progress_label, holdSeconds)
                    TouchGuard.performGentleHaptic(view, SeniorPrefs.isHapticFeedbackEnabled(this))
                    speakIfEnabled(getString(R.string.sos_hold_instruction))
                    holdHandler.removeCallbacks(homeSosTickRunnable)
                    holdHandler.post(homeSosTickRunnable)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    view.performClick()
                    if (sosHoldActive) {
                        val elapsed = System.currentTimeMillis() - sosHoldStartMs
                        cancelHomeSosHold(announceCancel = true, wasShortTap = elapsed < 600L)
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (sosHoldActive) {
                        cancelHomeSosHold(announceCancel = true, wasShortTap = false)
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun cancelHomeSosHold(announceCancel: Boolean, wasShortTap: Boolean = false) {
        sosHoldActive = false
        holdHandler.removeCallbacks(homeSosTickRunnable)
        homeSosHoldProgress.progress = 0
        updateHomeSosIdleLabel()
        if (announceCancel) {
            val holdSeconds = SeniorPrefs.getSosHoldSeconds(this)
            val msg = if (wasShortTap) {
                getString(R.string.sos_hold_short_tap_warning, holdSeconds)
            } else {
                getString(R.string.sos_hold_cancelled)
            }
            speakIfEnabled(msg)
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateHomeSosIdleLabel() {
        val holdSeconds = SeniorPrefs.getSosHoldSeconds(this)
        homeSosHoldLabel.text = getString(R.string.sos_home_bar_label, holdSeconds)
        homeSosHoldCard.contentDescription =
            "${getString(R.string.sos_hold_instruction)}. ${getString(R.string.sos_hold_hint_seconds, holdSeconds)}"
    }

    private fun openSosAfterHoldConfirmed() {
        val intent = Intent(this, SOSActivity::class.java).apply {
            putExtra(SOSActivity.EXTRA_HOLD_CONFIRMED, true)
        }
        startActivity(intent)
    }

    private fun applySeniorTheme() {
        val palette = SeniorPrefs.getPalette(this)
        SeniorThemePalette.applySystemBars(this, palette)

        mainRoot.setBackgroundColor(palette.backgroundColor)
        clockText.setTextColor(palette.primaryTextColor)
        dateText.setTextColor(palette.secondaryTextColor)

        val pillTint = ColorStateList.valueOf(palette.surfaceColor)
        batteryPill.backgroundTintList = pillTint
        batteryText.setTextColor(palette.primaryTextColor)
        batteryIcon.imageTintList = ColorStateList.valueOf(
            if (palette.theme == SeniorTheme.YELLOW_ON_BLACK) palette.primaryTextColor
            else ContextCompat.getColor(this, R.color.success_green_dark)
        )

        btnSpeakClock.backgroundTintList = pillTint
        btnSpeakClock.setTextColor(palette.primaryTextColor)

        nextMedicineCard.setCardBackgroundColor(palette.surfaceColor)
        nextMedicineCard.strokeColor = palette.borderColor
        nextMedicineTitle.setTextColor(palette.secondaryTextColor)
        nextMedicineSubtitle.setTextColor(palette.primaryTextColor)

        paginationBar.setBackgroundColor(palette.surfaceColor)
        pageIndicatorText.setTextColor(palette.primaryTextColor)
        btnNextPage.backgroundTintList = ColorStateList.valueOf(palette.accentButtonBg)
        btnNextPage.setTextColor(palette.accentButtonText)
    }

    private fun speakIfEnabled(text: String) {
        if (isTtsReady && SeniorPrefs.isTtsFeedbackEnabled(this)) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "abb_${System.currentTimeMillis()}")
        }
    }

    private fun speakCurrentTimeAndBattery() {
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val dateSpoken = SimpleDateFormat("EEEE, d 'de' MMMM 'de' yyyy", Locale("pt", "BR")).format(cal.time)
        val battery = HardwareUtils.readBatteryPercentage(this)
        val charging = HardwareUtils.isBatteryCharging(this)

        val timePhrase = if (minute == 0) {
            "Agora são $hour horas."
        } else {
            "Agora são $hour horas e $minute minutos."
        }
        val batteryPhrase = BatteryStatusHelper.formatSpokenPhrase(battery, charging)
        val fullSpeech = listOf(timePhrase, "Hoje é $dateSpoken.", batteryPhrase)
            .filter { it.isNotBlank() }
            .joinToString(" ")

        if (isTtsReady) {
            tts?.speak(fullSpeech, TextToSpeech.QUEUE_FLUSH, null, "abb_clock")
        }
        Toast.makeText(this, fullSpeech, Toast.LENGTH_LONG).show()
    }

    private fun updateClock() {
        val now = Date()
        val ptBr = Locale("pt", "BR")
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateFormat = SimpleDateFormat("EEEE, d 'de' MMMM 'de' yyyy", ptBr)

        clockText.text = timeFormat.format(now)
        val formattedDate = dateFormat.format(now)
        dateText.text = formattedDate.replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(ptBr) else it.toString()
        }

        val batteryPct = HardwareUtils.readBatteryPercentage(this)
        val charging = HardwareUtils.isBatteryCharging(this)
        val simpleBattery = BatteryStatusHelper.formatSimpleLabel(batteryPct, charging)
        batteryText.text = simpleBattery
        batteryPill.contentDescription = simpleBattery
    }

    private fun updateNextMedicineBanner() {
        val medicines = MedicineRepository.getMedicines(this)
        val now = Calendar.getInstance()
        val todayKey = MedicineScheduleHelper.todayKey(now)
        val nextMed = MedicineScheduleHelper.findNextPendingMedicine(
            medicines = medicines,
            todayDateKey = todayKey,
            currentHour = now.get(Calendar.HOUR_OF_DAY),
            currentMinute = now.get(Calendar.MINUTE)
        )

        if (nextMed == null) {
            nextMedicineCard.visibility = View.GONE
            return
        }

        val overdue = MedicineScheduleHelper.isOverdue(
            nextMed,
            now.get(Calendar.HOUR_OF_DAY),
            now.get(Calendar.MINUTE)
        )
        nextMedicineTitle.text = getString(
            if (overdue) R.string.home_overdue_medicine_label else R.string.home_next_medicine_label
        )
        val formattedTime = String.format(Locale.getDefault(), "%02d:%02d", nextMed.timeHour, nextMed.timeMinute)
        nextMedicineSubtitle.text = "${nextMed.name} • $formattedTime"
        nextMedicineCard.visibility = View.VISIBLE

        TouchGuard.attachSafeClick(nextMedicineCard, this, "home_next_med_open") {
            startActivity(Intent(this, MedicineActivity::class.java))
        }

        TouchGuard.attachSafeClick(btnMarkMedicineTaken, this, "home_mark_med_taken") {
            confirmMarkMedicineTaken(nextMed, todayKey)
        }
    }

    private fun confirmMarkMedicineTaken(medicine: Medicine, todayKey: String) {
        AlertDialog.Builder(this)
            .setTitle(R.string.medicine_confirm_taken_title)
            .setMessage(getString(R.string.medicine_confirm_taken_message, medicine.name, medicine.dosage))
            .setPositiveButton(R.string.medicine_confirm_yes) { _, _ ->
                MedicineRepository.markTakenForDate(this, medicine.id, todayKey)
                speakIfEnabled(getString(R.string.medicine_marked_taken_speech, medicine.name))
                Toast.makeText(this, getString(R.string.medicine_marked_taken), Toast.LENGTH_SHORT).show()
                updateNextMedicineBanner()
            }
            .setNegativeButton(R.string.sos_cancel, null)
            .show()
    }

    private fun findInstalledWhatsAppPackage(): String? {
        return WHATSAPP_PACKAGES.firstOrNull { pkg ->
            try {
                packageManager.getLaunchIntentForPackage(pkg) != null
            } catch (_: Exception) {
                false
            }
        }
    }

    private fun setupDynamicGrid() {
        try {
            val config = ConfigLoader.loadConfig(this) ?: return

            val hasValidSos = config.sosConfiguration.contacts.any { PhoneUtils.isValidPhoneNumber(it) }
            sosSetupHint.visibility = if (hasValidSos) View.GONE else View.VISIBLE

            val rawItems = config.gridLayout.pages.firstOrNull()?.items ?: emptyList()
            val hiddenIds = SeniorPrefs.getHiddenShortcuts(this)
            val whatsAppPkg = findInstalledWhatsAppPackage()

            // SOS lives in the protected bottom thumb-zone hold bar so it is never exposed in the middle grid
            allVisibleItems = rawItems
                .filterNot { it.id in hiddenIds || it.action.equals("SOS", ignoreCase = true) }
                .map { item ->
                    if (item.action.equals("MESSAGES_SMART", ignoreCase = true)) {
                        if (whatsAppPkg != null) {
                            item.copy(label = "WhatsApp")
                        } else {
                            item.copy(label = getString(R.string.messages_label))
                        }
                    } else {
                        item
                    }
                }

            val isLowVision = config.userProfile.visionLevel.equals("low_vision", ignoreCase = true)
            val rawSpan = config.gridLayout.columns
            currentSpanCount = when {
                rawSpan == 1 -> 1
                isLowVision && rawSpan > 2 -> 2
                rawSpan > 0 -> rawSpan.coerceAtMost(2)
                else -> 2
            }

            pageSize = if (currentSpanCount == 1) 4 else 6
            val totalPages = totalPageCount()
            if (currentPageIndex >= totalPages) {
                currentPageIndex = 0
            }

            val padding = if (isLowVision || SeniorPrefs.isTremorGuardEnabled(this)) {
                resources.getDimensionPixelSize(R.dimen.grid_padding_low_vision)
            } else {
                resources.getDimensionPixelSize(R.dimen.grid_padding_default)
            }
            recyclerView.setPadding(padding, padding / 2, padding, padding / 2)

            renderCurrentPage()
        } catch (e: Exception) {
            CrashReporter.recordException("MainActivity.setupDynamicGrid", e)
            Toast.makeText(this, getString(R.string.error_generic_friendly), Toast.LENGTH_SHORT).show()
        }
    }

    private fun totalPageCount(): Int {
        if (allVisibleItems.isEmpty()) return 1
        return ((allVisibleItems.size - 1) / pageSize) + 1
    }

    private fun renderCurrentPage() {
        val paginated = SeniorPrefs.isPaginatedHomeEnabled(this)
        val totalPages = totalPageCount()
        val itemsToDisplay = if (paginated && totalPages > 1) {
            val start = currentPageIndex * pageSize
            val end = minOf(start + pageSize, allVisibleItems.size)
            allVisibleItems.subList(start, end)
        } else {
            allVisibleItems
        }

        val layoutManager = GridLayoutManager(this, currentSpanCount)
        layoutManager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int): Int {
                val itemSpan = itemsToDisplay.getOrNull(position)?.colSpan ?: 1
                return itemSpan.coerceIn(1, currentSpanCount)
            }
        }
        recyclerView.layoutManager = layoutManager

        val fontScale = SeniorPrefs.getFontTier(this).multiplier
        val palette = SeniorPrefs.getPalette(this)
        val tremorGuard = SeniorPrefs.isTremorGuardEnabled(this)

        adapter = DynamicGridAdapter(
            context = this,
            items = itemsToDisplay,
            fontScale = fontScale,
            palette = palette,
            tremorGuard = tremorGuard
        ) { item ->
            handleItemClick(item)
        }
        recyclerView.adapter = adapter

        if (paginated && totalPages > 1) {
            paginationBar.visibility = View.VISIBLE
            pageIndicatorText.text = getString(R.string.home_page_indicator, currentPageIndex + 1, totalPages)
            btnPrevPage.isEnabled = currentPageIndex > 0
            btnPrevPage.alpha = if (currentPageIndex > 0) 1.0f else 0.4f
            btnNextPage.isEnabled = currentPageIndex < totalPages - 1
            btnNextPage.alpha = if (currentPageIndex < totalPages - 1) 1.0f else 0.4f
        } else {
            paginationBar.visibility = View.GONE
        }
    }

    private fun handleItemClick(item: GridItem) {
        speakIfEnabled(item.label)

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
                    "MESSAGES_SMART" -> {
                        val wa = findInstalledWhatsAppPackage()
                        if (wa != null) {
                            launchApp(wa)
                        } else {
                            startActivity(Intent(this, SmsActivity::class.java))
                        }
                    }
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
                    else -> Toast.makeText(this, getString(R.string.error_action_unavailable), Toast.LENGTH_SHORT).show()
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
                Toast.makeText(this, getString(R.string.error_open_app), Toast.LENGTH_SHORT).show()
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
            val statusText = getString(statusRes)
            speakIfEnabled(statusText)
            Toast.makeText(this, statusText, Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.error_flashlight), Toast.LENGTH_SHORT).show()
            isFlashlightOn = false
        }
    }
}
