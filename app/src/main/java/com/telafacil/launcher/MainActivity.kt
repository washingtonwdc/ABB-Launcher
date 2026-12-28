package com.telafacil.launcher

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
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.telafacil.launcher.features.health.FallDetectionService
import com.telafacil.launcher.features.health.Medicine
import com.telafacil.launcher.features.health.MedicineActivity
import com.telafacil.launcher.features.health.MedicineRepository
import com.telafacil.launcher.features.health.MedicineScheduleHelper
import com.telafacil.launcher.features.monitor.BatteryReceiver
import com.telafacil.launcher.features.tools.MagnifierActivity
import com.telafacil.launcher.model.GridItem
import com.telafacil.launcher.model.ItemType
import com.telafacil.launcher.ui.DynamicGridAdapter
import com.telafacil.launcher.utils.BatteryStatusHelper
import com.telafacil.launcher.utils.CaregiverLockDialog
import com.telafacil.launcher.utils.ConfigLoader
import com.telafacil.launcher.utils.CrashReporter
import com.telafacil.launcher.utils.CustomShortcut
import com.telafacil.launcher.utils.CustomShortcutType
import com.telafacil.launcher.utils.CustomShortcutsRepository
import com.telafacil.launcher.utils.FavoriteContactsRepository
import com.telafacil.launcher.utils.HardwareUtils
import com.telafacil.launcher.utils.HomeNotificationItem
import com.telafacil.launcher.utils.NotificationInboxRepository
import com.telafacil.launcher.utils.PhoneUtils
import com.telafacil.launcher.utils.SeniorOptionDialog
import com.telafacil.launcher.utils.SeniorPrefs
import com.telafacil.launcher.utils.SeniorTheme
import com.telafacil.launcher.utils.SeniorThemePalette
import com.telafacil.launcher.utils.SeniorTtsHelper
import com.telafacil.launcher.utils.SosHoldHelper
import com.telafacil.launcher.utils.TouchGuard
import com.google.android.material.card.MaterialCardView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    companion object {
        private const val REQUEST_PERMISSIONS_CODE = 100
        private const val PREF_PERMISSIONS_DISMISSED = "permissions_prompt_dismissed"
        private const val HOLD_TICK_MS = 40L
        private const val CLOCK_HOLD_MS = 700L
        private const val NOTIF_ROTATE_MS = 20_000L
        private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")
    }

    private sealed class BannerEntry {
        data class Med(val medicine: Medicine, val todayKey: String, val overdue: Boolean) : BannerEntry()
        data class MedTaken(val medicine: Medicine, val todayKey: String) : BannerEntry()
        data class Notif(val item: HomeNotificationItem) : BannerEntry()
        data class LowBattery(val percent: Int) : BannerEntry()
    }

    private var lowBatteryDismissed = false

    private val requiredPermissions: Array<String> by lazy {
        mutableListOf(
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.ACCESS_FINE_LOCATION
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    private lateinit var homeWallpaperContainer: android.widget.FrameLayout
    private lateinit var homeWallpaperImage: android.widget.ImageView
    private lateinit var homeWallpaperScrim: View
    private lateinit var mainRoot: LinearLayout
    private lateinit var clockHeader: LinearLayout
    private lateinit var homeBatteryPill: LinearLayout
    private lateinit var homeBatteryIcon: android.widget.ImageView
    private lateinit var homeBatteryText: TextView
    private lateinit var clockText: TextView
    private lateinit var btnGoogleAssistant: LinearLayout
    private lateinit var googleAssistantText: TextView
    private lateinit var dateText: TextView
    private lateinit var defaultLauncherHint: TextView
    private lateinit var sosSetupHint: TextView

    private val requestDefaultHomeLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) {
        updateDefaultLauncherBanner()
    }

    private var pendingContactShortcutSpan: Pair<Int, Int>? = null
    private var pendingWhatsAppAgendaPick = false

    private val contactsPermissionLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { _ ->
        val span = pendingContactShortcutSpan
        pendingContactShortcutSpan = null
        if (span != null) {
            showContactForShortcutPicker(span.first, span.second, skipPermissionRequest = true)
            return@registerForActivityResult
        }
        if (pendingWhatsAppAgendaPick) {
            pendingWhatsAppAgendaPick = false
            showWhatsAppPickFromAgenda(skipPermissionRequest = true)
        }
    }
    private lateinit var nextMedicineCard: MaterialCardView
    private lateinit var nextMedicineTitle: TextView
    private lateinit var btnNextNotification: TextView
    private lateinit var nextMedicineSubtitle: TextView
    private lateinit var btnMarkMedicineTaken: AppCompatButton
    private lateinit var homeEditModeBanner: LinearLayout
    private lateinit var homeEditModeText: TextView
    private lateinit var btnFinishHomeEdit: AppCompatButton
    private lateinit var recyclerView: RecyclerView
    private lateinit var paginationBar: LinearLayout
    private lateinit var btnPrevPage: AppCompatButton
    private lateinit var btnNextPage: AppCompatButton
    private lateinit var pageIndicatorText: TextView
    private lateinit var homeSosHoldCard: MaterialCardView
    private lateinit var homeSosHoldLabel: TextView
    private lateinit var homeSosHoldProgress: ProgressBar
    private var lastMarkedTakenMed: Medicine? = null

    private var adapter: DynamicGridAdapter? = null
    private var homeDragTouchHelper: androidx.recyclerview.widget.ItemTouchHelper? = null
    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var batteryReceiver: BatteryReceiver? = null
    private var isFlashlightOn = false

    private var allVisibleItems: List<GridItem> = emptyList()
    private var currentPageIndex: Int = 0
    private var pageSize: Int = 6
    private var currentSpanCount: Int = 2
    private var page1RecyclerHeightPx: Int = 0
    private var page1RecyclerOrientation: Int = android.content.res.Configuration.ORIENTATION_UNDEFINED

    private val holdHandler = Handler(Looper.getMainLooper())
    private var sosHoldActive = false
    private var sosHoldStartMs = 0L
    private var sosHoldLastSecondAnnounced = -1

    private var activeBannerEntries: List<BannerEntry> = emptyList()
    private var bannerIndex: Int = 0
    private val notifRotateRunnable = object : Runnable {
        override fun run() {
            if (currentPageIndex == 0 && activeBannerEntries.size > 1) {
                bannerIndex = (bannerIndex + 1) % activeBannerEntries.size
                renderBannerEntry()
            }
            holdHandler.postDelayed(this, NOTIF_ROTATE_MS)
        }
    }

    private val timeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_TIME_TICK) {
                updateClock()
                updateNotificationBanner()
            }
        }
    }

    private val notifInboxReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == com.telafacil.launcher.features.tools.NotificationReaderService.ACTION_INBOX_UPDATED) {
                updateNotificationBanner()
            }
        }
    }

    private var viewsInitialized = false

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
            viewsInitialized = true
            applySeniorTheme()
            updateClock()
            setupDynamicGrid()
            updateNotificationBanner()
            setupBackPressHandler()
            if (!SeniorPrefs.isOnboardingCompleted(this)) {
                startActivity(Intent(this, OnboardingActivity::class.java))
            }
            startFallDetectionIfEnabled()
            SeniorLockScreenService.syncState(this)
        } catch (e: Throwable) {
            CrashReporter.recordException("MainActivity.onCreate", e)
            val msg = "${e.javaClass.simpleName}: ${e.message ?: "erro desconhecido"}"
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            try {
                androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle(getString(R.string.app_name))
                    .setMessage("Erro ao iniciar:\n$msg")
                    .setPositiveButton(android.R.string.ok, null)
                    .show()
            } catch (_: Throwable) {}
        }
    }

    override fun onResume() {
        super.onResume()
        if (!viewsInitialized) return
        try {
            SeniorLockScreenService.syncState(this)
            ContextCompat.registerReceiver(
                this,
                timeReceiver,
                IntentFilter(Intent.ACTION_TIME_TICK),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            ContextCompat.registerReceiver(
                this,
                notifInboxReceiver,
                IntentFilter(com.telafacil.launcher.features.tools.NotificationReaderService.ACTION_INBOX_UPDATED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            if (isTtsReady) {
                SeniorTtsHelper.configureBestPortugueseVoice(this, tts)
            }
            applySeniorTheme()
            startClockDateLoop()
            updateHomeSosIdleLabel()
            setupDynamicGrid()
            updateNotificationBanner()
            holdHandler.removeCallbacks(notifRotateRunnable)
            holdHandler.postDelayed(notifRotateRunnable, NOTIF_ROTATE_MS)
        } catch (e: Throwable) {
            CrashReporter.recordException("MainActivity.onResume", e)
            Toast.makeText(
                this,
                "${e.javaClass.simpleName}: ${e.message ?: "erro ao retomar"}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            SeniorThemePalette.applySystemBars(this, SeniorPrefs.getPalette(this))
        }
    }

    override fun onPause() {
        super.onPause()
        cancelHomeSosHold(announceCancel = false)
        holdHandler.removeCallbacks(notifRotateRunnable)
        holdHandler.removeCallbacks(clockDateLoopRunnable)
        holdHandler.removeCallbacks(clockSpeakHoldRunnable)
        try {
            unregisterReceiver(timeReceiver)
        } catch (_: IllegalArgumentException) {
            // Not registered
        }
        try {
            unregisterReceiver(notifInboxReceiver)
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
        SeniorOptionDialog.showConfirm(
            context = this,
            title = getString(R.string.permissions_dialog_title),
            message = getString(R.string.permissions_dialog_message),
            positiveLabel = getString(R.string.understood_button),
            onPositive = {
                ActivityCompat.requestPermissions(this, permissions, REQUEST_PERMISSIONS_CODE)
            },
            negativeLabel = getString(R.string.not_now_button),
            onNegative = {
                getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(PREF_PERMISSIONS_DISMISSED, true)
                    .apply()
            }
        )
    }

    private fun maybePromptInitialFamilyPin() {
        val currentPin = SeniorPrefs.getCaregiverPin(this)
        if (com.telafacil.launcher.features.remote.RemoteCommandParser.isValidPin(currentPin) ||
            SeniorPrefs.isPinPromptDismissed(this)
        ) {
            maybePromptInitialFavorites()
            return
        }

        CaregiverLockDialog.showCreatePinDialog(
            context = this,
            titleRes = R.string.startup_pin_title,
            messageRes = R.string.startup_pin_message,
            positiveLabelRes = R.string.startup_pin_save,
            negativeLabelRes = R.string.startup_pin_later,
            cancelable = false,
            onPinSaved = { pin ->
                SeniorPrefs.setCaregiverPin(this, pin)
                SeniorPrefs.setCaregiverLockEnabled(this, true)
                SeniorPrefs.setPinPromptDismissed(this, true)
                Toast.makeText(this, getString(R.string.startup_pin_saved), Toast.LENGTH_LONG).show()
                maybePromptInitialFavorites()
            },
            onDeferredOrCanceled = {
                SeniorPrefs.setPinPromptDismissed(this, true)
                maybePromptInitialFavorites()
            }
        )
    }

    private fun maybePromptInitialFavorites() {
        if (FavoriteContactsRepository.getFavorites(this).isNotEmpty()) return
        if (SeniorPrefs.isFavoritesPromptDismissed(this)) return

        val hasReadContacts = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasReadContacts) {
            SeniorOptionDialog.showConfirm(
                context = this,
                title = getString(R.string.startup_favorites_title),
                message = getString(R.string.startup_favorites_message),
                positiveLabel = getString(R.string.startup_favorites_open),
                onPositive = {
                    SeniorPrefs.setFavoritesPromptDismissed(this, true)
                    startActivity(Intent(this, ContactsActivity::class.java))
                },
                negativeLabel = getString(R.string.startup_pin_later),
                onNegative = {
                    SeniorPrefs.setFavoritesPromptDismissed(this, true)
                }
            )
            return
        }

        Thread {
            val phoneContacts = mutableListOf<com.telafacil.launcher.model.FavoriteContact>()
            val seenNumbers = mutableSetOf<String>()
            try {
                val projection = arrayOf(
                    android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER,
                    android.provider.ContactsContract.CommonDataKinds.Phone.PHOTO_URI,
                    android.provider.ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI
                )
                contentResolver.query(
                    android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projection,
                    null,
                    null,
                    "${android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
                )?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numIdx = cursor.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER)
                    val photoIdx = cursor.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
                    val thumbIdx = cursor.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)
                    while (cursor.moveToNext()) {
                        val name = if (nameIdx != -1) cursor.getString(nameIdx) else null
                        val num = if (numIdx != -1) cursor.getString(numIdx) else null
                        if (name.isNullOrBlank() || num.isNullOrBlank()) continue
                        val key = PhoneUtils.normalizeForComparison(num)
                        if (key.isEmpty() || !seenNumbers.add(key)) continue
                        val photo = (if (photoIdx != -1) cursor.getString(photoIdx) else null)
                            ?: (if (thumbIdx != -1) cursor.getString(thumbIdx) else null)
                        phoneContacts.add(
                            com.telafacil.launcher.model.FavoriteContact(
                                name = name,
                                phone = num,
                                photoUri = photo
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                // Ignore read failure and fall back to manual option
            }

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (phoneContacts.isEmpty()) {
                    SeniorOptionDialog.showConfirm(
                        context = this,
                        title = getString(R.string.startup_favorites_title),
                        message = getString(R.string.startup_favorites_message),
                        positiveLabel = getString(R.string.startup_favorites_open),
                        onPositive = {
                            SeniorPrefs.setFavoritesPromptDismissed(this, true)
                            startActivity(Intent(this, ContactsActivity::class.java))
                        },
                        negativeLabel = getString(R.string.startup_pin_later),
                        onNegative = {
                            SeniorPrefs.setFavoritesPromptDismissed(this, true)
                        }
                    )
                    return@runOnUiThread
                }

                SeniorOptionDialog.showMultiChoice(
                    context = this,
                    title = getString(R.string.startup_favorites_title),
                    subtitle = getString(R.string.startup_favorites_message),
                    items = phoneContacts.map { it.name to false },
                    positiveLabel = getString(R.string.startup_favorites_save),
                    negativeLabel = getString(R.string.startup_pin_later),
                    onSave = { checked ->
                        var count = 0
                        phoneContacts.forEachIndexed { idx, contact ->
                            if (checked[idx]) {
                                FavoriteContactsRepository.addOrUpdate(this, contact)
                                count++
                            }
                        }
                        SeniorPrefs.setFavoritesPromptDismissed(this, true)
                        if (count > 0) {
                            Toast.makeText(
                                this,
                                getString(R.string.startup_favorites_saved, count),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    onCancel = {
                        SeniorPrefs.setFavoritesPromptDismissed(this, true)
                    }
                )
            }
        }.start()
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
            SeniorOptionDialog.showConfirm(
                context = this,
                title = getString(R.string.permissions_blocked_title),
                message = getString(R.string.permissions_blocked_message),
                positiveLabel = getString(R.string.open_settings_button),
                onPositive = {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", packageName, null)
                    )
                    startActivity(intent)
                },
                negativeLabel = getString(R.string.close_button)
            )
        } else {
            Toast.makeText(this, getString(R.string.permissions_configured), Toast.LENGTH_SHORT).show()
        }
    }

    private fun startFallDetectionIfEnabled() {
        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean(FallDetectionService.PREF_FALL_DETECTION_ENABLED, false)) return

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
            isTtsReady = SeniorTtsHelper.configureBestPortugueseVoice(this, tts)
        }
    }

    override fun onDestroy() {
        cancelHomeSosHold(announceCancel = false)
        holdHandler.removeCallbacks(notifRotateRunnable)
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
        homeWallpaperContainer = findViewById(R.id.homeWallpaperContainer)
        homeWallpaperImage = findViewById(R.id.homeWallpaperImage)
        homeWallpaperScrim = findViewById(R.id.homeWallpaperScrim)
        mainRoot = findViewById(R.id.mainRoot)
        clockHeader = findViewById(R.id.clockHeader)
        homeBatteryPill = findViewById(R.id.homeBatteryPill)
        homeBatteryIcon = findViewById(R.id.homeBatteryIcon)
        homeBatteryText = findViewById(R.id.homeBatteryText)
        clockText = findViewById(R.id.clockText)
        btnGoogleAssistant = findViewById(R.id.btnGoogleAssistant)
        googleAssistantText = findViewById(R.id.googleAssistantText)
        dateText = findViewById(R.id.dateText)
        defaultLauncherHint = findViewById(R.id.defaultLauncherHint)
        sosSetupHint = findViewById(R.id.sosSetupHint)
        nextMedicineCard = findViewById(R.id.nextMedicineCard)
        nextMedicineTitle = findViewById(R.id.nextMedicineTitle)
        btnNextNotification = findViewById(R.id.btnNextNotification)
        nextMedicineSubtitle = findViewById(R.id.nextMedicineSubtitle)
        btnMarkMedicineTaken = findViewById(R.id.btnMarkMedicineTaken)
        homeEditModeBanner = findViewById(R.id.homeEditModeBanner)
        homeEditModeText = findViewById(R.id.homeEditModeText)
        btnFinishHomeEdit = findViewById(R.id.btnFinishHomeEdit)
        TouchGuard.attachSafeClick(btnFinishHomeEdit, this, "home_finish_drag_edit") {
            SeniorPrefs.setHomeDragEditEnabled(this, false)
            if (CaregiverLockDialog.hasConfiguredPin(this)) {
                CaregiverLockDialog.lockNow()
            }
            renderCurrentPage()
        }
        recyclerView = findViewById(R.id.appsRecyclerView)
        recyclerView.addOnLayoutChangeListener { v, _, top, _, bottom, _, _, _, _ ->
            val h = (bottom - top) - v.paddingTop - v.paddingBottom
            if (h > 0 && currentPageIndex == 0 &&
                SeniorPrefs.getEffectiveHomeMode(this) != com.telafacil.launcher.utils.HomeScrollMode.INFINITE
            ) {
                page1RecyclerHeightPx = h
                page1RecyclerOrientation = resources.configuration.orientation
            }
        }
        paginationBar = findViewById(R.id.paginationBar)
        btnPrevPage = findViewById(R.id.btnPrevPage)
        btnNextPage = findViewById(R.id.btnNextPage)
        pageIndicatorText = findViewById(R.id.pageIndicatorText)
        homeSosHoldCard = findViewById(R.id.homeSosHoldCard)
        homeSosHoldLabel = findViewById(R.id.homeSosHoldLabel)
        homeSosHoldProgress = findViewById(R.id.homeSosHoldProgress)

        // Ao segurar o dedo no relógio por 1 segundo, o celular fala a hora; toque curto também fala
        var clockHoldTriggered = false
        val clockTouchHoldRunnable = Runnable {
            clockHoldTriggered = true
            clockSpeakHoldRunnable.run()
        }
        clockText.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    clockHoldTriggered = false
                    v.alpha = 0.72f
                    holdHandler.removeCallbacks(clockTouchHoldRunnable)
                    holdHandler.postDelayed(clockTouchHoldRunnable, 1000L)
                    true
                }
                android.view.MotionEvent.ACTION_UP -> {
                    holdHandler.removeCallbacks(clockTouchHoldRunnable)
                    v.alpha = 1.0f
                    if (!clockHoldTriggered) {
                        v.performClick()
                    }
                    true
                }
                android.view.MotionEvent.ACTION_CANCEL -> {
                    holdHandler.removeCallbacks(clockTouchHoldRunnable)
                    v.alpha = 1.0f
                    true
                }
                else -> false
            }
        }
        clockText.setOnClickListener {
            speakCurrentTimeOnly()
        }

        TouchGuard.attachSafeClick(btnGoogleAssistant, this, "home_google_assistant") {
            launchGoogleAssistant()
        }

        TouchGuard.attachSafeClick(btnNextNotification, this, "home_next_notif") {
            if (activeBannerEntries.size > 1) {
                bannerIndex = (bannerIndex + 1) % activeBannerEntries.size
                renderBannerEntry()
                holdHandler.removeCallbacks(notifRotateRunnable)
                holdHandler.postDelayed(notifRotateRunnable, NOTIF_ROTATE_MS)
            }
        }

        TouchGuard.attachSafeClick(defaultLauncherHint, this, "home_set_default_launcher") {
            try {
                requestDefaultHomeLauncher.launch(
                    com.telafacil.launcher.utils.DefaultLauncherHelper.createSetDefaultHomeIntent(this)
                )
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
            }
        }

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

        TouchGuard.attachSafeClick(pageIndicatorText, this, "home_page_indicator_tap") {
            showPageSwitcherDialog()
        }

        val swipeDetector = android.view.GestureDetector(
            this,
            object : android.view.GestureDetector.SimpleOnGestureListener() {
                override fun onFling(
                    e1: MotionEvent?,
                    e2: MotionEvent,
                    velocityX: Float,
                    velocityY: Float
                ): Boolean {
                    if (SeniorPrefs.getEffectiveHomeMode(this@MainActivity) != com.telafacil.launcher.utils.HomeScrollMode.SWIPE) {
                        return false
                    }
                    val startX = e1?.x ?: return false
                    val startY = e1.y
                    val dx = e2.x - startX
                    val dy = e2.y - startY
                    if (kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.2f &&
                        kotlin.math.abs(dx) > 90f &&
                        kotlin.math.abs(velocityX) > 150f
                    ) {
                        val totalPages = totalPageCount()
                        if (totalPages > 1) {
                            currentPageIndex = if (dx < 0) {
                                (currentPageIndex + 1) % totalPages
                            } else {
                                (currentPageIndex - 1 + totalPages) % totalPages
                            }
                            renderCurrentPage()
                            speakIfEnabled(getString(R.string.home_page_announced, currentPageIndex + 1))
                            return true
                        }
                    }
                    return false
                }
            }
        )
        var lastPinchTriggeredMs = 0L
        val pinchDetector = android.view.ScaleGestureDetector(
            this,
            object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: android.view.ScaleGestureDetector): Boolean {
                    val now = System.currentTimeMillis()
                    if (now - lastPinchTriggeredMs < 900L) return false
                    val factor = detector.scaleFactor
                    if (factor < 0.86f) {
                        lastPinchTriggeredMs = now
                        showPageSwitcherDialog()
                        return true
                    } else if (factor > 1.16f) {
                        lastPinchTriggeredMs = now
                        val mode = SeniorPrefs.getEffectiveHomeMode(this@MainActivity)
                        if (mode == com.telafacil.launcher.utils.HomeScrollMode.INFINITE) {
                            recyclerView.smoothScrollToPosition(0)
                        } else if (currentPageIndex != 0) {
                            currentPageIndex = 0
                            renderCurrentPage()
                            speakIfEnabled(getString(R.string.home_page_announced, 1))
                        } else {
                            showPageSwitcherDialog()
                        }
                        return true
                    }
                    return false
                }
            }
        )
        recyclerView.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                pinchDetector.onTouchEvent(e)
                if (e.pointerCount >= 2 || pinchDetector.isInProgress) {
                    return true
                }
                return swipeDetector.onTouchEvent(e)
            }

            override fun onTouchEvent(rv: RecyclerView, e: MotionEvent) {
                pinchDetector.onTouchEvent(e)
            }
        })

        setupHomeThumbSosHold()
    }

    private fun showPageSwitcherDialog() {
        val homeMode = SeniorPrefs.getEffectiveHomeMode(this)
        if (homeMode == com.telafacil.launcher.utils.HomeScrollMode.INFINITE) {
            val totalCount = adapter?.itemCount ?: 0
            SeniorOptionDialog.show(
                context = this,
                title = getString(R.string.home_pinch_pages_title),
                subtitle = getString(R.string.home_pinch_pages_subtitle),
                options = listOf(
                    SeniorOptionDialog.Option(
                        title = getString(R.string.home_pinch_infinite_top),
                        iconRes = R.drawable.ic_apps
                    ) {
                        if (totalCount > 0) recyclerView.smoothScrollToPosition(0)
                    },
                    SeniorOptionDialog.Option(
                        title = getString(R.string.home_pinch_infinite_shortcuts),
                        iconRes = R.drawable.ic_contacts
                    ) {
                        if (totalCount > 0) recyclerView.smoothScrollToPosition(totalCount - 1)
                    }
                )
            )
            return
        }

        val totalPages = totalPageCount()
        val options = (0 until totalPages).map { idx ->
            val isCustom = idx == totalPages - 1
            val title = if (isCustom) {
                getString(R.string.home_pinch_shortcuts_page, idx + 1)
            } else {
                getString(R.string.home_pinch_page_item, idx + 1)
            }
            val previewItems = if (isCustom) {
                buildCustomPageItems()
            } else {
                val start = idx * pageSize
                val end = minOf(start + pageSize, allVisibleItems.size)
                if (start < allVisibleItems.size) allVisibleItems.subList(start, end) else emptyList()
            }
            val subtitle = previewItems.take(3).joinToString(" • ") { it.label }
                .ifBlank { getString(R.string.shortcut_add_label) }
            SeniorOptionDialog.Option(
                title = title,
                subtitle = subtitle,
                selected = idx == currentPageIndex
            ) {
                currentPageIndex = idx
                renderCurrentPage()
                speakIfEnabled(getString(R.string.home_page_announced, idx + 1))
            }
        }
        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.home_pinch_pages_title),
            subtitle = getString(R.string.home_pinch_pages_subtitle),
            options = options
        )
    }

    private fun launchGoogleAssistant() {
        val voiceIntent = Intent(Intent.ACTION_VOICE_COMMAND).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val assistIntent = Intent(Intent.ACTION_ASSIST).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        try {
            when {
                voiceIntent.resolveActivity(packageManager) != null -> startActivity(voiceIntent)
                assistIntent.resolveActivity(packageManager) != null -> startActivity(assistIntent)
                else -> speakIfEnabled(getString(R.string.assistant_unavailable))
            }
        } catch (_: Exception) {
            speakIfEnabled(getString(R.string.assistant_unavailable))
        }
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

    private var sosBarNeedsSetup = false

    @SuppressLint("ClickableViewAccessibility")
    private fun setupHomeThumbSosHold() {
        updateHomeSosIdleLabel()
        homeSosHoldCard.setOnTouchListener { view, event ->
            if (sosBarNeedsSetup) {
                return@setOnTouchListener when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> true
                    MotionEvent.ACTION_UP -> {
                        TouchGuard.performGentleHaptic(view, SeniorPrefs.isHapticFeedbackEnabled(this))
                        view.performClick()
                        startActivity(Intent(this, SetupWizardActivity::class.java))
                        true
                    }
                    else -> false
                }
            }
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
        }
    }

    private fun updateHomeSosIdleLabel() {
        if (sosBarNeedsSetup) {
            homeSosHoldLabel.text = getString(R.string.home_sos_setup_hint)
            homeSosHoldCard.contentDescription = getString(R.string.home_sos_setup_hint)
        } else {
            val holdSeconds = SeniorPrefs.getSosHoldSeconds(this)
            homeSosHoldLabel.text = getString(R.string.sos_home_bar_label, holdSeconds)
            homeSosHoldCard.contentDescription =
                "${getString(R.string.sos_hold_instruction)}. ${getString(R.string.sos_hold_hint_seconds, holdSeconds)}"
        }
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

        com.telafacil.launcher.utils.WallpaperHelper.applyToBackground(
            context = this,
            imageView = homeWallpaperImage,
            scrimView = homeWallpaperScrim,
            rootView = homeWallpaperContainer,
            palette = palette
        )
        val hasWallpaper = com.telafacil.launcher.utils.WallpaperHelper.hasActiveWallpaper(this)
        mainRoot.setBackgroundColor(if (hasWallpaper) android.graphics.Color.TRANSPARENT else palette.backgroundColor)

        clockText.setTextColor(palette.primaryTextColor)
        dateText.setTextColor(palette.secondaryTextColor)
        if (hasWallpaper) {
            val isDarkTheme = palette.theme != com.telafacil.launcher.utils.SeniorTheme.LIGHT_HIGH_CONTRAST
            val shadowColor = if (isDarkTheme) 0xCC000000.toInt() else 0xCCFFF8EC.toInt()
            clockText.setShadowLayer(8f, 0f, 2f, shadowColor)
            dateText.setShadowLayer(6f, 0f, 1f, shadowColor)
        } else {
            clockText.setShadowLayer(0f, 0f, 0f, 0)
            dateText.setShadowLayer(0f, 0f, 0f, 0)
        }

        val surfaceColor = if (hasWallpaper) {
            androidx.core.graphics.ColorUtils.setAlphaComponent(palette.surfaceColor, 224)
        } else {
            palette.surfaceColor
        }
        val pillTint = ColorStateList.valueOf(surfaceColor)
        homeBatteryPill.backgroundTintList = pillTint
        homeBatteryText.setTextColor(palette.primaryTextColor)
        homeBatteryIcon.imageTintList = ColorStateList.valueOf(palette.accentButtonBg)

        btnGoogleAssistant.backgroundTintList = pillTint
        googleAssistantText.setTextColor(palette.primaryTextColor)

        nextMedicineCard.setCardBackgroundColor(surfaceColor)
        nextMedicineCard.strokeColor = palette.borderColor
        nextMedicineTitle.setTextColor(palette.secondaryTextColor)
        nextMedicineSubtitle.setTextColor(palette.primaryTextColor)
        btnNextNotification.backgroundTintList = pillTint
        btnNextNotification.setTextColor(palette.primaryTextColor)

        paginationBar.setBackgroundColor(surfaceColor)
        pageIndicatorText.setTextColor(palette.primaryTextColor)

        val effectiveScale = com.telafacil.launcher.utils.FontScaleHelper.relativeScale(this)
        clockText.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 52f * effectiveScale)
        dateText.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16f * effectiveScale)
        googleAssistantText.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16f * effectiveScale)
        homeBatteryText.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16f * effectiveScale)
    }

    private fun speakIfEnabled(text: String) {
        if (SeniorPrefs.isTtsFeedbackEnabled(this)) {
            SeniorTtsHelper.speak(this, tts, isTtsReady, text, "abb_${System.currentTimeMillis()}")
        }
    }

    private fun speakCurrentTimeOnly() {
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val timePhrase = if (minute == 0) {
            "Agora são $hour horas."
        } else {
            "Agora são $hour horas e $minute minutos."
        }
        if (isTtsReady) {
            tts?.speak(timePhrase, TextToSpeech.QUEUE_FLUSH, null, "abb_clock")
        }
    }

    private var showingDateInClock = false

    private val clockSpeakHoldRunnable = Runnable {
        clockText.alpha = 1.0f
        TouchGuard.performGentleHaptic(clockText, SeniorPrefs.isHapticFeedbackEnabled(this))
        speakCurrentTimeOnly()
    }

    private val clockDateLoopRunnable = object : Runnable {
        override fun run() {
            if (!SeniorPrefs.isClockDateLoopEnabled(this@MainActivity)) {
                showingDateInClock = false
                updateClock()
                return
            }
            showingDateInClock = !showingDateInClock
            updateClock()
            holdHandler.postDelayed(this, 5000L)
        }
    }

    private fun startClockDateLoop() {
        holdHandler.removeCallbacks(clockDateLoopRunnable)
        showingDateInClock = false
        updateClock()
        if (SeniorPrefs.isClockDateLoopEnabled(this)) {
            holdHandler.postDelayed(clockDateLoopRunnable, 5000L)
        }
    }

    private fun updateClock() {
        val now = Date()
        val ptBr = Locale("pt", "BR")
        val effectiveScale = com.telafacil.launcher.utils.FontScaleHelper.relativeScale(this)

        if (showingDateInClock && SeniorPrefs.isClockDateLoopEnabled(this)) {
            val shortDateFmt = SimpleDateFormat("EEE, d 'de' MMM", ptBr)
            val formattedShort = shortDateFmt.format(now).replaceFirstChar {
                if (it.isLowerCase()) it.titlecase(ptBr) else it.toString()
            }
            clockText.text = formattedShort
            clockText.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 22f * effectiveScale)
        } else {
            val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
            clockText.text = timeFormat.format(now)
            clockText.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 48f * effectiveScale)
        }
    }

    private fun updateHomeBattery() {
        val batteryIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1) ?: -1
        val status = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING ||
            status == android.os.BatteryManager.BATTERY_STATUS_FULL

        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else null
        homeBatteryText.text = if (pct != null) {
            if (isCharging) "$pct% ⚡" else "$pct%"
        } else {
            "--%"
        }
        homeBatteryPill.contentDescription = BatteryStatusHelper.formatSimpleLabel(pct, isCharging)
    }

    private fun updateNotificationBanner() {
        val entries = mutableListOf<BannerEntry>()

        val batteryIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1) ?: -1
        val status = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING ||
            status == android.os.BatteryManager.BATTERY_STATUS_FULL
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else null
        if (batteryPct != null && (batteryPct >= 20 || isCharging)) {
            lowBatteryDismissed = false
        }
        if (batteryPct != null && batteryPct < 15 && !isCharging && !lowBatteryDismissed) {
            entries.add(BannerEntry.LowBattery(batteryPct))
        }

        val medicines = if ("item_medicine" !in SeniorPrefs.getHiddenShortcuts(this)) {
            MedicineRepository.getMedicines(this)
        } else {
            emptyList()
        }
        val now = Calendar.getInstance()
        val todayKey = MedicineScheduleHelper.todayKey(now)
        val nextMed = MedicineScheduleHelper.findNextPendingMedicine(
            medicines = medicines,
            todayDateKey = todayKey,
            currentHour = now.get(Calendar.HOUR_OF_DAY),
            currentMinute = now.get(Calendar.MINUTE)
        )
        if (nextMed != null) {
            val overdue = MedicineScheduleHelper.isOverdue(
                nextMed,
                now.get(Calendar.HOUR_OF_DAY),
                now.get(Calendar.MINUTE)
            )
            entries.add(BannerEntry.Med(nextMed, todayKey, overdue))
        } else {
            val takenMed = lastMarkedTakenMed?.let { prev ->
                medicines.firstOrNull { it.id == prev.id && it.lastTakenDate == todayKey }
            } ?: medicines.firstOrNull { it.lastTakenDate == todayKey }
            if (takenMed != null) {
                entries.add(BannerEntry.MedTaken(takenMed, todayKey))
            }
        }

        NotificationInboxRepository.getItems(this).forEach { notif ->
            entries.add(BannerEntry.Notif(notif))
        }

        activeBannerEntries = entries
        if (bannerIndex >= activeBannerEntries.size) {
            bannerIndex = 0
        }
        renderBannerEntry()
    }

    private fun renderBannerEntry() {
        val wasVisible = nextMedicineCard.visibility == View.VISIBLE
        if (currentPageIndex != 0 || activeBannerEntries.isEmpty()) {
            nextMedicineCard.visibility = View.GONE
            if (wasVisible && ::recyclerView.isInitialized) {
                recyclerView.post { adapter?.notifyDataSetChanged() }
            }
            return
        }

        val palette = SeniorPrefs.getPalette(this)
        nextMedicineCard.visibility = View.VISIBLE
        if (!wasVisible && ::recyclerView.isInitialized) {
            recyclerView.post { adapter?.notifyDataSetChanged() }
        }
        if (activeBannerEntries.size > 1) {
            btnNextNotification.visibility = View.VISIBLE
            btnNextNotification.text = "${bannerIndex + 1} / ${activeBannerEntries.size} ▶"
        } else {
            btnNextNotification.visibility = View.GONE
        }

        when (val entry = activeBannerEntries[bannerIndex]) {
            is BannerEntry.LowBattery -> {
                val sosColor = ContextCompat.getColor(this, R.color.abb_sos)
                nextMedicineCard.strokeColor = sosColor
                nextMedicineTitle.text = getString(R.string.home_low_battery_title, entry.percent)
                nextMedicineTitle.setTextColor(sosColor)
                nextMedicineSubtitle.text = getString(R.string.home_low_battery_subtitle)
                btnMarkMedicineTaken.text = getString(R.string.home_low_battery_ok)
                btnMarkMedicineTaken.backgroundTintList = ColorStateList.valueOf(palette.accentButtonBg)
                btnMarkMedicineTaken.setTextColor(palette.accentButtonText)

                val dismissAction: (View) -> Unit = {
                    lowBatteryDismissed = true
                    updateNotificationBanner()
                }
                TouchGuard.attachSafeClick(nextMedicineCard, this, "home_low_battery_card", onClick = dismissAction)
                TouchGuard.attachSafeClick(btnMarkMedicineTaken, this, "home_low_battery_ok", onClick = dismissAction)
            }
            is BannerEntry.Med -> {
                nextMedicineCard.strokeColor = if (entry.overdue) {
                    ContextCompat.getColor(this, R.color.abb_sos)
                } else {
                    palette.borderColor
                }
                nextMedicineTitle.text = getString(
                    if (entry.overdue) R.string.home_overdue_medicine_label else R.string.home_next_medicine_label
                )
                nextMedicineTitle.setTextColor(
                    if (entry.overdue) ContextCompat.getColor(this, R.color.abb_sos)
                    else palette.secondaryTextColor
                )
                val formattedTime = String.format(
                    Locale.getDefault(),
                    "%02d:%02d",
                    entry.medicine.timeHour,
                    entry.medicine.timeMinute
                )
                nextMedicineSubtitle.text = "${entry.medicine.name} • $formattedTime"
                btnMarkMedicineTaken.text = getString(R.string.medicine_mark_taken_short)
                btnMarkMedicineTaken.backgroundTintList = ColorStateList.valueOf(palette.accentButtonBg)
                btnMarkMedicineTaken.setTextColor(palette.accentButtonText)

                TouchGuard.attachSafeClick(nextMedicineCard, this, "home_next_med_open") {
                    startActivity(Intent(this, MedicineActivity::class.java))
                }
                TouchGuard.attachSafeClick(btnMarkMedicineTaken, this, "home_mark_med_taken") {
                    confirmMarkMedicineTaken(entry.medicine, entry.todayKey)
                }
            }
            is BannerEntry.MedTaken -> {
                nextMedicineCard.strokeColor = palette.accentButtonBg
                nextMedicineTitle.text = getString(R.string.medicine_label)
                nextMedicineTitle.setTextColor(palette.secondaryTextColor)
                nextMedicineSubtitle.text = getString(R.string.home_medicine_taken_done, entry.medicine.name)
                btnMarkMedicineTaken.text = getString(R.string.home_medicine_undo)
                btnMarkMedicineTaken.backgroundTintList = ColorStateList.valueOf(palette.borderColor)
                btnMarkMedicineTaken.setTextColor(palette.primaryTextColor)

                TouchGuard.attachSafeClick(nextMedicineCard, this, "home_taken_med_open") {
                    startActivity(Intent(this, MedicineActivity::class.java))
                }
                TouchGuard.attachSafeClick(btnMarkMedicineTaken, this, "home_undo_med_taken") {
                    SeniorOptionDialog.showConfirm(
                        context = this,
                        title = getString(R.string.medicine_undo_taken_title),
                        message = getString(R.string.medicine_undo_taken_message, entry.medicine.name),
                        positiveLabel = getString(R.string.medicine_undo_yes),
                        negativeLabel = getString(R.string.sos_cancel),
                        onPositive = {
                            MedicineRepository.markTakenForDate(this, entry.medicine.id, null)
                            lastMarkedTakenMed = null
                            speakIfEnabled(getString(R.string.medicine_undo_taken_title))
                            updateNotificationBanner()
                        }
                    )
                }
            }
            is BannerEntry.Notif -> {
                nextMedicineCard.strokeColor = palette.borderColor
                nextMedicineTitle.setTextColor(palette.secondaryTextColor)
                nextMedicineTitle.text = entry.item.title
                nextMedicineSubtitle.text = entry.item.message
                btnMarkMedicineTaken.text = getString(R.string.home_notif_open)
                btnMarkMedicineTaken.backgroundTintList = ColorStateList.valueOf(palette.accentButtonBg)
                btnMarkMedicineTaken.setTextColor(palette.accentButtonText)

                val openAction: (View) -> Unit = {
                    NotificationInboxRepository.dismissById(this, entry.item.id)
                    entry.item.packageName?.let { launchApp(it) }
                    updateNotificationBanner()
                }
                TouchGuard.attachSafeClick(nextMedicineCard, this, "home_notif_open", onClick = openAction)
                TouchGuard.attachSafeClick(btnMarkMedicineTaken, this, "home_notif_btn", onClick = openAction)
            }
        }
    }

    private fun confirmMarkMedicineTaken(medicine: Medicine, todayKey: String) {
        SeniorOptionDialog.showConfirm(
            context = this,
            title = getString(R.string.medicine_confirm_taken_title),
            message = getString(R.string.medicine_confirm_taken_message, medicine.name, medicine.dosage),
            positiveLabel = getString(R.string.medicine_confirm_yes),
            onPositive = {
                MedicineRepository.markTakenForDate(this, medicine.id, todayKey)
                lastMarkedTakenMed = medicine
                speakIfEnabled(getString(R.string.medicine_marked_taken_speech, medicine.name))
                updateNotificationBanner()
            }
        )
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
            sosSetupHint.visibility = View.GONE
            sosBarNeedsSetup = !hasValidSos && SeniorPrefs.shouldShowSosSetupPrompt(this)
            updateHomeSosIdleLabel()

            val rawItems = config.gridLayout.pages.firstOrNull()?.items ?: emptyList()
            val hiddenIds = SeniorPrefs.getHiddenShortcuts(this)
            val whatsAppPkg = findInstalledWhatsAppPackage()

            allVisibleItems = rawItems
                .filterNot { it.id in hiddenIds || it.action.equals("SOS", ignoreCase = true) }
                .map { item ->
                    if (item.action.equals("MESSAGES_SMART", ignoreCase = true)) {
                        if (whatsAppPkg != null) item.copy(label = "WhatsApp")
                        else item.copy(label = getString(R.string.messages_label))
                    } else {
                        item
                    }
                }

            val isLandscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
            val isWideScreen = resources.configuration.screenWidthDp >= 600
            val gridPreset = SeniorPrefs.getHomeGridPreset(this)
            currentSpanCount = if (isLandscape || isWideScreen) maxOf(gridPreset.columns, 3) else gridPreset.columns
            pageSize = if (isLandscape) 6 else maxOf(gridPreset.pageSize, currentSpanCount * gridPreset.rows)
            val totalPages = totalPageCount()
            if (currentPageIndex >= totalPages) {
                currentPageIndex = 0
            }

            val isLowVision = config.userProfile.visionLevel.equals("low_vision", ignoreCase = true)
            val padding = if (isLowVision || SeniorPrefs.isTremorGuardEnabled(this)) {
                resources.getDimensionPixelSize(R.dimen.grid_padding_low_vision)
            } else {
                resources.getDimensionPixelSize(R.dimen.grid_padding_default)
            }
            recyclerView.setPadding(padding, padding / 3, padding, padding / 3)

            renderCurrentPage()
        } catch (e: Exception) {
            CrashReporter.recordException("MainActivity.setupDynamicGrid", e)
            Toast.makeText(this, getString(R.string.error_generic_friendly), Toast.LENGTH_SHORT).show()
        }
    }

    private fun basePageCount(): Int {
        if (allVisibleItems.isEmpty()) return 1
        return ((allVisibleItems.size - 1) / pageSize) + 1
    }

    private fun totalPageCount(): Int {
        // Always include the dedicated customizable Shortcuts page as the last page (Page 3)
        return basePageCount() + 1
    }

    private fun isCustomShortcutsPage(): Boolean = currentPageIndex == totalPageCount() - 1

    private fun buildCustomPageItems(): List<GridItem> {
        val shortcuts = CustomShortcutsRepository.getShortcuts(this)
        // Atalhos criados antes da foto existir herdam a foto do favorito
        val favoritePhotos = FavoriteContactsRepository.getFavorites(this)
            .associate { PhoneUtils.normalizeForComparison(it.phone) to it.photoUri }
        val result = shortcuts.map { sc ->
            val isSettingsShortcut = sc.packageName == "$packageName/.SettingsActivity"
            val isWhatsApp = sc.type == CustomShortcutType.WHATSAPP_CHAT
            GridItem(
                id = "${DynamicGridAdapter.CUSTOM_ID_PREFIX}${sc.id}",
                type = when {
                    isSettingsShortcut || isWhatsApp -> ItemType.SHORTCUT
                    sc.type == CustomShortcutType.APP -> ItemType.APP
                    else -> ItemType.SHORTCUT
                },
                label = sc.label,
                iconName = when {
                    isSettingsShortcut -> "ic_settings"
                    isWhatsApp -> "ic_chat"
                    sc.type == CustomShortcutType.CONTACT -> "ic_person"
                    else -> null
                },
                photoUri = if (sc.type == CustomShortcutType.CONTACT || isWhatsApp) {
                    sc.photoUri ?: sc.phone?.let { favoritePhotos[PhoneUtils.normalizeForComparison(it)] }
                } else null,
                packageName = if (isSettingsShortcut || isWhatsApp) null else sc.packageName,
                action = when {
                    isSettingsShortcut -> "SETTINGS"
                    isWhatsApp -> "WHATSAPP_CHAT:${sc.phone}"
                    sc.type == CustomShortcutType.CONTACT -> "CALL_CONTACT:${sc.phone}"
                    else -> null
                },
                rowSpan = sc.rowSpan,
                colSpan = sc.colSpan,
                backgroundColor = sc.backgroundColorHex
            )
        }.toMutableList()

        if (CustomShortcutsRepository.freeSlots(this, shortcuts) > 0) {
            result.add(
                GridItem(
                    id = "item_add_custom_shortcut",
                    type = ItemType.SHORTCUT,
                    label = getString(R.string.shortcut_add_label),
                    iconName = "ic_apps",
                    action = DynamicGridAdapter.ACTION_ADD_SHORTCUT,
                    colSpan = 1,
                    rowSpan = 1
                )
            )
        }
        return result
    }

    private fun updateDefaultLauncherBanner() {
        val show = currentPageIndex == 0 && !com.telafacil.launcher.utils.DefaultLauncherHelper.isDefaultHomeLauncher(this)
        defaultLauncherHint.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun renderCurrentPage() {
        val homeMode = SeniorPrefs.getEffectiveHomeMode(this)
        val totalPages = totalPageCount()
        val isPage1 = currentPageIndex == 0 || homeMode == com.telafacil.launcher.utils.HomeScrollMode.INFINITE

        // Relógio, data e notificações aparecem na Página 1 (ou no topo em rolagem contínua); barra SOS fica sempre acessível
        clockHeader.visibility = if (isPage1) View.VISIBLE else View.GONE
        homeSosHoldCard.visibility = View.VISIBLE
        updateDefaultLauncherBanner()
        renderBannerEntry()

        val itemsToDisplay = when {
            homeMode == com.telafacil.launcher.utils.HomeScrollMode.INFINITE -> {
                allVisibleItems + buildCustomPageItems()
            }
            isCustomShortcutsPage() -> buildCustomPageItems()
            totalPages > 1 -> {
                val start = currentPageIndex * pageSize
                val end = minOf(start + pageSize, allVisibleItems.size)
                if (start < allVisibleItems.size) allVisibleItems.subList(start, end) else emptyList()
            }
            else -> allVisibleItems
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

        val isLandscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val gridRows = if (isLandscape) 2 else SeniorPrefs.getHomeGridPreset(this).rows

        val allowDeleteShortcuts = isCustomShortcutsPage() ||
            homeMode == com.telafacil.launcher.utils.HomeScrollMode.INFINITE
        val dragEditEnabled = SeniorPrefs.isHomeDragEditEnabled(this)

        if (dragEditEnabled) {
            homeEditModeBanner.visibility = View.VISIBLE
            homeEditModeBanner.backgroundTintList = ColorStateList.valueOf(palette.surfaceColor)
            homeEditModeText.setTextColor(palette.primaryTextColor)
            btnFinishHomeEdit.backgroundTintList = ColorStateList.valueOf(palette.accentButtonBg)
            btnFinishHomeEdit.setTextColor(palette.accentButtonText)
        } else {
            homeEditModeBanner.visibility = View.GONE
        }

        val currentOrientation = resources.configuration.orientation
        val referenceHeightPx = if (
            currentPageIndex > 0 &&
            homeMode != com.telafacil.launcher.utils.HomeScrollMode.INFINITE
        ) {
            if (page1RecyclerOrientation == currentOrientation && page1RecyclerHeightPx > 0) {
                page1RecyclerHeightPx
            } else {
                val rvW = recyclerView.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
                val rvH = recyclerView.height - recyclerView.paddingTop - recyclerView.paddingBottom
                if (rvH > 0) {
                    if (clockHeader.measuredHeight <= 0) {
                        clockHeader.measure(
                            View.MeasureSpec.makeMeasureSpec(rvW, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                        )
                    }
                    (rvH - clockHeader.measuredHeight).coerceAtLeast(0)
                } else {
                    0
                }
            }
        } else {
            0
        }

        adapter = DynamicGridAdapter(
            context = this,
            initialItems = itemsToDisplay,
            fontScale = fontScale,
            palette = palette,
            tremorGuard = tremorGuard,
            spanCount = currentSpanCount,
            gridRows = gridRows,
            dragEditMode = dragEditEnabled,
            adaptToAvailableHeight = homeMode != com.telafacil.launcher.utils.HomeScrollMode.INFINITE,
            referenceAvailableHeightPx = referenceHeightPx,
            onDeleteShortcut = null,
            onDeleteShortHold = null,
            onTenSecondEditHold = { item ->
                showTileTenSecondActionsDialog(item)
            },
            onEditTileTap = { item ->
                showMoveItemToPageDialog(item)
            }
        ) { item ->
            handleItemClick(item)
        }
        recyclerView.setHasFixedSize(homeMode != com.telafacil.launcher.utils.HomeScrollMode.INFINITE)
        recyclerView.adapter = adapter
        configureHomeDragHelper(dragEditEnabled)

        when {
            homeMode == com.telafacil.launcher.utils.HomeScrollMode.BUTTONS && totalPages > 1 -> {
                paginationBar.visibility = View.VISIBLE
                btnPrevPage.visibility = View.VISIBLE
                btnNextPage.visibility = View.VISIBLE
                pageIndicatorText.text = getString(R.string.home_page_indicator, currentPageIndex + 1, totalPages)

                val hasPrev = currentPageIndex > 0
                val hasNext = currentPageIndex < totalPages - 1
                btnPrevPage.isEnabled = hasPrev
                btnNextPage.isEnabled = hasNext
                btnPrevPage.alpha = if (hasPrev) 1.0f else 0.45f
                btnNextPage.alpha = if (hasNext) 1.0f else 0.45f

                val inactiveBg = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.slate_200))
                val inactiveFg = ContextCompat.getColor(this, R.color.slate_900)
                val activeBg = ColorStateList.valueOf(palette.accentButtonBg)
                val activeFg = palette.accentButtonText

                btnPrevPage.backgroundTintList = if (hasPrev) activeBg else inactiveBg
                btnPrevPage.setTextColor(if (hasPrev) activeFg else inactiveFg)
                btnNextPage.backgroundTintList = if (hasNext) activeBg else inactiveBg
                btnNextPage.setTextColor(if (hasNext) activeFg else inactiveFg)
            }
            else -> {
                paginationBar.visibility = View.GONE
            }
        }
    }

    private fun configureHomeDragHelper(enabled: Boolean) {
        homeDragTouchHelper?.attachToRecyclerView(null)
        homeDragTouchHelper = null
        if (!enabled) return

        val callback = object : androidx.recyclerview.widget.ItemTouchHelper.SimpleCallback(
            androidx.recyclerview.widget.ItemTouchHelper.UP or
                androidx.recyclerview.widget.ItemTouchHelper.DOWN or
                androidx.recyclerview.widget.ItemTouchHelper.LEFT or
                androidx.recyclerview.widget.ItemTouchHelper.RIGHT,
            0
        ) {
            override fun isLongPressDragEnabled(): Boolean = true
            override fun isItemViewSwipeEnabled(): Boolean = false

            override fun getMovementFlags(
                rv: RecyclerView,
                viewHolder: RecyclerView.ViewHolder
            ): Int {
                val pos = viewHolder.bindingAdapterPosition
                val gridAdapter = adapter ?: return 0
                if (pos == RecyclerView.NO_POSITION || !gridAdapter.isDraggablePosition(pos)) {
                    return 0
                }
                return super.getMovementFlags(rv, viewHolder)
            }

            private var wasMoved = false

            override fun onMove(
                rv: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val gridAdapter = adapter ?: return false
                val fromPos = viewHolder.bindingAdapterPosition
                val toPos = target.bindingAdapterPosition
                if (fromPos == RecyclerView.NO_POSITION || toPos == RecyclerView.NO_POSITION) return false
                if (!gridAdapter.isDraggablePosition(fromPos) || !gridAdapter.isDraggablePosition(toPos)) {
                    return false
                }
                val current = gridAdapter.currentItems()
                val fromIsCustom = current.getOrNull(fromPos)?.id?.startsWith(DynamicGridAdapter.CUSTOM_ID_PREFIX) == true
                val toIsCustom = current.getOrNull(toPos)?.id?.startsWith(DynamicGridAdapter.CUSTOM_ID_PREFIX) == true
                if (fromIsCustom != toIsCustom) return false

                val moved = gridAdapter.moveItem(fromPos, toPos)
                if (moved) wasMoved = true
                return moved
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}

            override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(viewHolder, actionState)
                if (actionState == androidx.recyclerview.widget.ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
                    wasMoved = false
                    viewHolder.itemView.animate().scaleX(1.06f).scaleY(1.06f).alpha(0.92f).setDuration(120).start()
                    TouchGuard.performGentleHaptic(viewHolder.itemView, SeniorPrefs.isHapticFeedbackEnabled(this@MainActivity))
                }
            }

            override fun clearView(rv: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(rv, viewHolder)
                viewHolder.itemView.animate().scaleX(1.0f).scaleY(1.0f).alpha(1.0f).setDuration(120).start()
                if (wasMoved) {
                    wasMoved = false
                    persistHomeDragOrder()
                }
            }
        }
        val helper = androidx.recyclerview.widget.ItemTouchHelper(callback)
        helper.attachToRecyclerView(recyclerView)
        homeDragTouchHelper = helper
    }

    private fun showTileTenSecondActionsDialog(item: GridItem) {
        SeniorOptionDialog.show(
            context = this,
            title = item.label,
            subtitle = getString(R.string.home_tile_actions_subtitle),
            options = listOf(
                SeniorOptionDialog.Option(
                    title = getString(R.string.home_tile_action_move),
                    subtitle = getString(R.string.home_tile_action_move_desc),
                    iconRes = R.drawable.ic_apps
                ) {
                    CaregiverLockDialog.runAlwaysGuarded(this) {
                        SeniorPrefs.setHomeDragEditEnabled(this, true)
                        renderCurrentPage()
                        Toast.makeText(this, getString(R.string.home_edit_mode_entered), Toast.LENGTH_LONG).show()
                    }
                },
                SeniorOptionDialog.Option(
                    title = getString(R.string.home_tile_action_edit),
                    subtitle = getString(R.string.home_tile_action_edit_desc),
                    iconRes = R.drawable.ic_settings
                ) {
                    CaregiverLockDialog.runAlwaysGuarded(this) {
                        showEditTileDialog(item)
                    }
                },
                SeniorOptionDialog.Option(
                    title = getString(R.string.home_tile_action_delete),
                    subtitle = getString(R.string.home_tile_action_delete_desc),
                    iconRes = R.drawable.ic_call
                ) {
                    CaregiverLockDialog.runAlwaysGuarded(this) {
                        deleteOrHideTile(item)
                    }
                }
            )
        )
    }

    private fun showEditTileDialog(item: GridItem) {
        val density = resources.displayMetrics.density
        val palette = SeniorPrefs.getPalette(this)
        val input = android.widget.EditText(this).apply {
            setText(item.label)
            setSelection(text.length)
            hint = getString(R.string.home_tile_edit_hint)
            setTextColor(palette.primaryTextColor)
            setHintTextColor(palette.secondaryTextColor)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 20f)
            val pad = (14 * density).toInt()
            setPadding(pad, pad, pad, pad)
            background = SeniorOptionDialog.roundedBoxDrawable(
                context = this@MainActivity,
                fillColor = palette.backgroundColor,
                strokeColor = palette.borderColor,
                cornerDp = 16,
                strokeDp = 2
            )
        }
        val container = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            addView(input)
        }
        var dialogRef: androidx.appcompat.app.AlertDialog? = null
        dialogRef = SeniorOptionDialog.showCustom(
            context = this,
            title = getString(R.string.home_tile_edit_title, item.label),
            contentView = container,
            actions = listOf(
                SeniorOptionDialog.ActionButton(
                    label = getString(R.string.save_button),
                    isPrimary = true,
                    dismissOnClick = false
                ) {
                    val newLabel = input.text.toString().trim()
                    if (newLabel.isEmpty()) {
                        Toast.makeText(this, getString(R.string.home_tile_edit_hint), Toast.LENGTH_SHORT).show()
                        return@ActionButton
                    }
                    if (item.id.startsWith(DynamicGridAdapter.CUSTOM_ID_PREFIX)) {
                        val rawId = item.id.removePrefix(DynamicGridAdapter.CUSTOM_ID_PREFIX)
                        val existing = CustomShortcutsRepository.getShortcuts(this)
                        if (existing.any { it.id == rawId }) {
                            val updated = existing.map { sc ->
                                if (sc.id == rawId) sc.copy(label = newLabel) else sc
                            }
                            CustomShortcutsRepository.saveShortcuts(this, updated)
                        } else {
                            val config = ConfigLoader.loadConfig(this)
                            if (config != null) {
                                val updatedPages = config.gridLayout.pages.mapIndexed { idx, page ->
                                    if (idx == 0) {
                                        page.copy(items = page.items.map { g ->
                                            if (g.id == item.id) g.copy(label = newLabel) else g
                                        })
                                    } else page
                                }
                                ConfigLoader.saveConfig(this, config.copy(gridLayout = config.gridLayout.copy(pages = updatedPages)))
                            }
                        }
                    } else {
                        val config = ConfigLoader.loadConfig(this)
                        if (config != null) {
                            val updatedPages = config.gridLayout.pages.mapIndexed { idx, page ->
                                if (idx == 0) {
                                    page.copy(items = page.items.map { g ->
                                        if (g.id == item.id) g.copy(label = newLabel) else g
                                    })
                                } else page
                            }
                            ConfigLoader.saveConfig(this, config.copy(gridLayout = config.gridLayout.copy(pages = updatedPages)))
                        }
                    }
                    Toast.makeText(this, getString(R.string.home_tile_edit_saved), Toast.LENGTH_SHORT).show()
                    setupDynamicGrid()
                    dialogRef?.dismiss()
                },
                SeniorOptionDialog.ActionButton(label = getString(R.string.sos_cancel))
            )
        )
    }

    private fun deleteOrHideTile(item: GridItem) {
        if (item.action.equals("SOS", ignoreCase = true)) {
            Toast.makeText(this, getString(R.string.home_tile_delete_sos_blocked), Toast.LENGTH_LONG).show()
            return
        }
        if (item.id.startsWith(DynamicGridAdapter.CUSTOM_ID_PREFIX)) {
            val rawId = item.id.removePrefix(DynamicGridAdapter.CUSTOM_ID_PREFIX)
            CustomShortcutsRepository.removeById(this, rawId)
            val config = ConfigLoader.loadConfig(this)
            if (config != null) {
                val firstItems = config.gridLayout.pages.firstOrNull()?.items.orEmpty()
                if (firstItems.any { it.id == item.id }) {
                    val updatedPages = config.gridLayout.pages.mapIndexed { idx, page ->
                        if (idx == 0) page.copy(items = page.items.filterNot { it.id == item.id }) else page
                    }
                    ConfigLoader.saveConfig(this, config.copy(gridLayout = config.gridLayout.copy(pages = updatedPages)))
                }
            }
            speakIfEnabled(getString(R.string.shortcut_deleted))
            Toast.makeText(this, getString(R.string.home_tile_deleted, item.label), Toast.LENGTH_SHORT).show()
            setupDynamicGrid()
            return
        }
        val currentHidden = SeniorPrefs.getHiddenShortcuts(this)
        SeniorPrefs.setHiddenShortcuts(this, currentHidden + item.id)
        Toast.makeText(this, getString(R.string.home_tile_deleted, item.label), Toast.LENGTH_SHORT).show()
        setupDynamicGrid()
    }

    private fun showMoveItemToPageDialog(item: GridItem) {
        val isCustom = item.id.startsWith(DynamicGridAdapter.CUSTOM_ID_PREFIX)
        val mainPages = ((allVisibleItems.size + pageSize - 1) / pageSize).coerceAtLeast(1)
        val total = totalPageCount().coerceAtLeast(1)
        val pageRange = if (isCustom) (0 until total) else (0 until mainPages)
        val options = pageRange.map { pageIdx ->
            SeniorOptionDialog.Option(
                title = getString(R.string.home_move_to_page_option, pageIdx + 1),
                selected = pageIdx == currentPageIndex
            ) {
                moveItemToPage(item, pageIdx)
            }
        }
        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.home_move_to_page_title, item.label),
            subtitle = getString(R.string.home_move_to_page_subtitle),
            options = options
        )
    }

    private fun moveItemToPage(item: GridItem, targetPageIndex: Int) {
        if (targetPageIndex == currentPageIndex) return
        val isCustom = item.id.startsWith(DynamicGridAdapter.CUSTOM_ID_PREFIX)
        val mainPages = ((allVisibleItems.size + pageSize - 1) / pageSize).coerceAtLeast(1)

        if (!isCustom) {
            val clampedPage = targetPageIndex.coerceIn(0, mainPages - 1)
            val currentList = allVisibleItems.toMutableList()
            val fromIdx = currentList.indexOfFirst { it.id == item.id }
            if (fromIdx == -1) return
            val moved = currentList.removeAt(fromIdx)
            val targetIdx = (clampedPage * pageSize).coerceIn(0, currentList.size)
            currentList.add(targetIdx, moved)
            saveVisibleOrderToConfig(currentList)
            currentPageIndex = clampedPage
            renderCurrentPage()
        } else if (targetPageIndex < mainPages) {
            val rawId = item.id.removePrefix(DynamicGridAdapter.CUSTOM_ID_PREFIX)
            val config = ConfigLoader.loadConfig(this) ?: return
            config.gridLayout.pages.firstOrNull() ?: return
            val promotedItem = item.copy(id = "${DynamicGridAdapter.CUSTOM_ID_PREFIX}promoted_$rawId")
            val updatedVisible = allVisibleItems.toMutableList()
            val targetIdx = (targetPageIndex * pageSize).coerceIn(0, updatedVisible.size)
            updatedVisible.add(targetIdx, promotedItem)

            val newPages = config.gridLayout.pages.mapIndexed { idx, page ->
                if (idx == 0) page.copy(items = page.items + promotedItem) else page
            }
            ConfigLoader.saveConfig(this, config.copy(gridLayout = config.gridLayout.copy(pages = newPages)))
            CustomShortcutsRepository.removeById(this, rawId)
            allVisibleItems = updatedVisible
            saveVisibleOrderToConfig(updatedVisible)
            currentPageIndex = targetPageIndex
            renderCurrentPage()
        }
    }

    private fun persistHomeDragOrder() {
        val current = adapter?.currentItems() ?: return
        val homeMode = SeniorPrefs.getEffectiveHomeMode(this)

        if (homeMode == com.telafacil.launcher.utils.HomeScrollMode.INFINITE) {
            val visibleMain = current.filter {
                !it.id.startsWith(DynamicGridAdapter.CUSTOM_ID_PREFIX) &&
                    it.action != DynamicGridAdapter.ACTION_ADD_SHORTCUT
            }
            val customIds = current.filter { it.id.startsWith(DynamicGridAdapter.CUSTOM_ID_PREFIX) }
                .map { it.id.removePrefix(DynamicGridAdapter.CUSTOM_ID_PREFIX) }
            saveVisibleOrderToConfig(visibleMain)
            saveCustomOrderByIds(customIds)
            Toast.makeText(this, getString(R.string.home_drag_edit_saved), Toast.LENGTH_SHORT).show()
            return
        }

        if (isCustomShortcutsPage()) {
            val customIds = current.filter { it.id.startsWith(DynamicGridAdapter.CUSTOM_ID_PREFIX) }
                .map { it.id.removePrefix(DynamicGridAdapter.CUSTOM_ID_PREFIX) }
            saveCustomOrderByIds(customIds)
            Toast.makeText(this, getString(R.string.home_drag_edit_saved), Toast.LENGTH_SHORT).show()
            return
        }

        val start = currentPageIndex * pageSize
        if (start >= 0 && start < allVisibleItems.size) {
            val mutableAll = allVisibleItems.toMutableList()
            val end = minOf(start + current.size, mutableAll.size)
            for (i in 0 until (end - start)) {
                mutableAll[start + i] = current[i]
            }
            saveVisibleOrderToConfig(mutableAll)
            Toast.makeText(this, getString(R.string.home_drag_edit_saved), Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveCustomOrderByIds(orderedIds: List<String>) {
        val existing = CustomShortcutsRepository.getShortcuts(this).associateBy { it.id }
        val reordered = orderedIds.mapNotNull { existing[it] }
        val remaining = CustomShortcutsRepository.getShortcuts(this).filterNot { it.id in orderedIds }
        CustomShortcutsRepository.saveShortcuts(this, reordered + remaining)
    }

    private fun saveVisibleOrderToConfig(newVisible: List<GridItem>) {
        allVisibleItems = newVisible
        val config = ConfigLoader.loadConfig(this) ?: return
        val firstPage = config.gridLayout.pages.firstOrNull() ?: return
        val hiddenIds = SeniorPrefs.getHiddenShortcuts(this)
        val originalById = firstPage.items.associateBy { it.id }
        val orderedOriginals = newVisible.mapNotNull { originalById[it.id] }
        var visibleIdx = 0
        val updatedItems = firstPage.items.map { item ->
            val isHiddenOrSos = item.id in hiddenIds || item.action.equals("SOS", ignoreCase = true)
            if (isHiddenOrSos) {
                item
            } else if (visibleIdx < orderedOriginals.size) {
                orderedOriginals[visibleIdx++]
            } else {
                item
            }
        }
        val updatedPages = config.gridLayout.pages.mapIndexed { idx, page ->
            if (idx == 0) page.copy(items = updatedItems) else page
        }
        ConfigLoader.saveConfig(this, config.copy(gridLayout = config.gridLayout.copy(pages = updatedPages)))
    }

    private fun confirmDeleteCustomShortcut(item: GridItem) {
        val rawId = item.id.removePrefix(DynamicGridAdapter.CUSTOM_ID_PREFIX)
        CaregiverLockDialog.runAlwaysGuarded(this) {
            CustomShortcutsRepository.removeById(this, rawId)
            speakIfEnabled(getString(R.string.shortcut_deleted))
            renderCurrentPage()
        }
    }

    private fun openAddCustomShortcutDialog() {
        CaregiverLockDialog.runAlwaysGuarded(this) {
            val current = CustomShortcutsRepository.getShortcuts(this)
            val free = CustomShortcutsRepository.freeSlots(this, current)
            if (free <= 0) {
                speakIfEnabled(getString(R.string.shortcut_page_full))
                return@runAlwaysGuarded
            }

            com.telafacil.launcher.utils.SeniorOptionDialog.show(
                context = this,
                title = getString(R.string.shortcut_add_title),
                subtitle = getString(R.string.shortcut_add_subtitle),
                options = listOf(
                com.telafacil.launcher.utils.SeniorOptionDialog.Option(
                    title = getString(R.string.shortcut_type_contact),
                    subtitle = getString(R.string.shortcut_type_contact_desc),
                    iconRes = R.drawable.ic_contacts
                ) { showContactGridSizePicker(free) },
                com.telafacil.launcher.utils.SeniorOptionDialog.Option(
                    title = getString(R.string.shortcut_type_whatsapp),
                    subtitle = getString(R.string.shortcut_type_whatsapp_desc),
                    iconRes = R.drawable.ic_chat
                ) { showWhatsAppChatShortcutPicker() },
                com.telafacil.launcher.utils.SeniorOptionDialog.Option(
                    title = getString(R.string.shortcut_type_app),
                    subtitle = getString(R.string.shortcut_type_app_desc),
                    iconRes = R.drawable.ic_apps
                ) { showAppShortcutPicker() }
            )
        )
        }
    }

    private fun showWhatsAppChatShortcutPicker() {
        val favorites = FavoriteContactsRepository.getFavorites(this)
        val options = favorites.map { contact ->
            com.telafacil.launcher.utils.SeniorOptionDialog.Option(
                title = contact.name,
                subtitle = contact.phone,
                iconRes = R.drawable.ic_chat
            ) {
                CustomShortcutsRepository.addShortcut(
                    this,
                    CustomShortcut(
                        id = UUID.randomUUID().toString(),
                        type = CustomShortcutType.WHATSAPP_CHAT,
                        label = "WhatsApp: ${contact.name}",
                        phone = contact.phone,
                        photoUri = contact.photoUri,
                        colSpan = 1,
                        rowSpan = 1,
                        backgroundColorHex = "#166534"
                    )
                )
                renderCurrentPage()
            }
        } + listOf(
            com.telafacil.launcher.utils.SeniorOptionDialog.Option(
                title = getString(R.string.shortcut_whatsapp_pick_contacts),
                iconRes = R.drawable.ic_contacts
            ) {
                showWhatsAppPickFromAgenda()
            },
            com.telafacil.launcher.utils.SeniorOptionDialog.Option(
                title = getString(R.string.call_filter_add_manual),
                iconRes = android.R.drawable.ic_menu_edit
            ) {
                showManualWhatsAppChatDialog()
            }
        )

        com.telafacil.launcher.utils.SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.shortcut_type_whatsapp),
            subtitle = getString(R.string.shortcut_pick_contact_subtitle),
            options = options
        )
    }

    private fun showWhatsAppPickFromAgenda(skipPermissionRequest: Boolean = false) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            if (!skipPermissionRequest) {
                pendingWhatsAppAgendaPick = true
                contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                return
            }
            Toast.makeText(this, getString(R.string.call_filter_no_contacts), Toast.LENGTH_LONG).show()
            return
        }
        val loading = SeniorOptionDialog.showLoading(
            context = this,
            title = getString(R.string.shortcut_whatsapp_pick_contacts),
            message = getString(R.string.shortcut_loading_apps)
        )
        lifecycleScope.launch {
            val contacts = withContext(Dispatchers.IO) {
                val list = mutableListOf<Triple<String, String, String?>>()
                val seen = HashSet<String>()
                contentResolver.query(
                    android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(
                        android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER,
                        android.provider.ContactsContract.CommonDataKinds.Phone.PHOTO_URI
                    ),
                    null,
                    null,
                    "${android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
                )?.use { c ->
                    val nameIdx = c.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numIdx = c.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER)
                    val photoIdx = c.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
                    while (c.moveToNext()) {
                        val name = if (nameIdx >= 0) c.getString(nameIdx)?.trim().orEmpty() else ""
                        val num = if (numIdx >= 0) c.getString(numIdx)?.trim().orEmpty() else ""
                        val photo = if (photoIdx >= 0) c.getString(photoIdx) else null
                        if (num.isNotEmpty() && seen.add(PhoneUtils.normalizeForComparison(num))) {
                            list.add(Triple(if (name.isNotEmpty()) name else num, num, photo))
                        }
                    }
                }
                list
            }
            if (isFinishing || isDestroyed) return@launch
            if (loading.isShowing) loading.dismiss()
            if (contacts.isEmpty()) {
                Toast.makeText(this@MainActivity, getString(R.string.call_filter_no_contacts), Toast.LENGTH_LONG).show()
                return@launch
            }
            val options = contacts.map { (name, num, photo) ->
                SeniorOptionDialog.Option(
                    title = name,
                    subtitle = num,
                    iconRes = R.drawable.ic_chat
                ) {
                    CustomShortcutsRepository.addShortcut(
                        this@MainActivity,
                        CustomShortcut(
                            id = UUID.randomUUID().toString(),
                            type = CustomShortcutType.WHATSAPP_CHAT,
                            label = "WhatsApp: $name",
                            phone = num,
                            photoUri = photo,
                            colSpan = 1,
                            rowSpan = 1,
                            backgroundColorHex = "#166534"
                        )
                    )
                    renderCurrentPage()
                }
            }
            SeniorOptionDialog.showSearchableOptions(
                context = this@MainActivity,
                title = getString(R.string.shortcut_type_whatsapp),
                subtitle = getString(R.string.shortcut_pick_contact_subtitle),
                searchHint = getString(R.string.call_filter_search_contact_hint),
                options = options
            )
        }
    }

    private fun showManualWhatsAppChatDialog() {
        val palette = SeniorPrefs.getPalette(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val nameInput = android.widget.EditText(this).apply {
            hint = getString(R.string.call_filter_label_hint)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
            textSize = 18f
            setTextColor(palette.primaryTextColor)
            setHintTextColor(palette.secondaryTextColor)
            setPadding(24, 20, 24, 20)
        }
        val phoneInput = android.widget.EditText(this).apply {
            hint = getString(R.string.call_filter_number_hint)
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            textSize = 20f
            setTextColor(palette.primaryTextColor)
            setHintTextColor(palette.secondaryTextColor)
            setPadding(24, 20, 24, 20)
        }
        container.addView(nameInput)
        container.addView(phoneInput)

        var dialogRef: androidx.appcompat.app.AlertDialog? = null
        dialogRef = com.telafacil.launcher.utils.SeniorOptionDialog.showCustom(
            context = this,
            title = getString(R.string.shortcut_type_whatsapp),
            contentView = container,
            actions = listOf(
                com.telafacil.launcher.utils.SeniorOptionDialog.ActionButton(
                    label = getString(R.string.save_button),
                    isPrimary = true,
                    dismissOnClick = false
                ) {
                    val number = phoneInput.text?.toString()?.trim().orEmpty()
                    if (!PhoneUtils.isValidPhoneNumber(number)) {
                        Toast.makeText(this, getString(R.string.dialer_invalid_number), Toast.LENGTH_SHORT).show()
                        return@ActionButton
                    }
                    val labelName = nameInput.text?.toString()?.trim().orEmpty().ifEmpty { number }
                    CustomShortcutsRepository.addShortcut(
                        this,
                        CustomShortcut(
                            id = UUID.randomUUID().toString(),
                            type = CustomShortcutType.WHATSAPP_CHAT,
                            label = "WhatsApp: $labelName",
                            phone = number,
                            colSpan = 1,
                            rowSpan = 1,
                            backgroundColorHex = "#166534"
                        )
                    )
                    renderCurrentPage()
                    dialogRef?.dismiss()
                },
                com.telafacil.launcher.utils.SeniorOptionDialog.ActionButton(label = getString(R.string.sos_cancel))
            )
        )
    }

    private fun showContactGridSizePicker(freeSlots: Int) {
        val sizes = listOf(
            Triple(1, 1, getString(R.string.shortcut_size_1x1)),
            Triple(2, 1, getString(R.string.shortcut_size_2x1)),
            Triple(2, 2, getString(R.string.shortcut_size_2x2)),
            Triple(2, 3, getString(R.string.shortcut_size_2x3))
        ).filter { (c, r, _) -> c * r <= freeSlots }

        com.telafacil.launcher.utils.SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.shortcut_size_title, freeSlots),
            options = sizes.map { (colSpan, rowSpan, label) ->
                com.telafacil.launcher.utils.SeniorOptionDialog.Option(
                    title = label,
                    iconRes = R.drawable.ic_apps
                ) { showContactForShortcutPicker(colSpan, rowSpan) }
            }
        )
    }

    private fun showContactForShortcutPicker(
        colSpan: Int,
        rowSpan: Int,
        skipPermissionRequest: Boolean = false
    ) {
        val hasContactsPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasContactsPerm && !skipPermissionRequest) {
            pendingContactShortcutSpan = colSpan to rowSpan
            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
            return
        }

        val loading = SeniorOptionDialog.showLoading(
            context = this,
            title = getString(R.string.shortcut_type_contact),
            message = getString(R.string.shortcut_loading_apps)
        )
        lifecycleScope.launch {
            val allContacts = withContext(Dispatchers.IO) {
                FavoriteContactsRepository.getAllContactsIncludingFavorites(this@MainActivity)
            }
            if (isFinishing || isDestroyed) return@launch
            if (loading.isShowing) loading.dismiss()

            val currentPerm = ContextCompat.checkSelfPermission(
                this@MainActivity,
                Manifest.permission.READ_CONTACTS
            ) == PackageManager.PERMISSION_GRANTED

            if (allContacts.isEmpty()) {
                if (!currentPerm) {
                    SeniorOptionDialog.show(
                        context = this@MainActivity,
                        title = getString(R.string.shortcut_type_contact),
                        subtitle = getString(R.string.call_filter_no_contacts),
                        options = listOf(
                            SeniorOptionDialog.Option(
                                title = getString(R.string.shortcut_contacts_grant_permission),
                                subtitle = getString(R.string.shortcut_contacts_grant_permission_desc),
                                iconRes = R.drawable.ic_contacts
                            ) {
                                startActivity(
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", packageName, null)
                                    )
                                )
                            },
                            SeniorOptionDialog.Option(
                                title = getString(R.string.call_filter_add_manual),
                                iconRes = android.R.drawable.ic_menu_edit
                            ) {
                                showManualContactShortcutDialog(colSpan, rowSpan)
                            }
                        )
                    )
                } else {
                    showManualContactShortcutDialog(colSpan, rowSpan)
                }
                return@launch
            }

            val extraOptions = mutableListOf<SeniorOptionDialog.Option>()
            if (!currentPerm) {
                extraOptions.add(
                    SeniorOptionDialog.Option(
                        title = getString(R.string.shortcut_contacts_grant_permission),
                        subtitle = getString(R.string.shortcut_contacts_grant_permission_desc),
                        iconRes = R.drawable.ic_contacts
                    ) {
                        startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", packageName, null)
                            )
                        )
                    }
                )
            }
            extraOptions.add(
                SeniorOptionDialog.Option(
                    title = getString(R.string.call_filter_add_manual),
                    iconRes = android.R.drawable.ic_menu_edit
                ) {
                    showManualContactShortcutDialog(colSpan, rowSpan)
                }
            )

            val options = allContacts.map { contact ->
                SeniorOptionDialog.Option(
                    title = contact.name,
                    subtitle = contact.phone,
                    iconRes = R.drawable.ic_contacts
                ) {
                    CustomShortcutsRepository.addShortcut(
                        this@MainActivity,
                        CustomShortcut(
                            id = UUID.randomUUID().toString(),
                            type = CustomShortcutType.CONTACT,
                            label = contact.name,
                            phone = contact.phone,
                            photoUri = contact.photoUri,
                            colSpan = colSpan,
                            rowSpan = rowSpan,
                            backgroundColorHex = "#7A3E00"
                        )
                    )
                    renderCurrentPage()
                }
            } + extraOptions

            SeniorOptionDialog.showSearchableOptions(
                context = this@MainActivity,
                title = getString(R.string.shortcut_type_contact),
                subtitle = getString(R.string.shortcut_pick_contact_subtitle),
                searchHint = getString(R.string.call_filter_search_contact_hint),
                options = options
            )
        }
    }

    private fun showManualContactShortcutDialog(colSpan: Int, rowSpan: Int) {
        val palette = SeniorPrefs.getPalette(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val nameInput = android.widget.EditText(this).apply {
            hint = getString(R.string.call_filter_label_hint)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
            textSize = 18f
            SeniorOptionDialog.styleEditText(this, palette)
        }
        val phoneInput = android.widget.EditText(this).apply {
            hint = getString(R.string.call_filter_number_hint)
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            textSize = 20f
            SeniorOptionDialog.styleEditText(this, palette)
        }
        container.addView(nameInput)
        container.addView(phoneInput)

        var dialogRef: androidx.appcompat.app.AlertDialog? = null
        dialogRef = SeniorOptionDialog.showCustom(
            context = this,
            title = getString(R.string.shortcut_type_contact),
            contentView = container,
            actions = listOf(
                SeniorOptionDialog.ActionButton(
                    label = getString(R.string.save_button),
                    isPrimary = true,
                    dismissOnClick = false
                ) {
                    val number = phoneInput.text?.toString()?.trim().orEmpty()
                    if (!PhoneUtils.isValidPhoneNumber(number)) {
                        Toast.makeText(this, getString(R.string.dialer_invalid_number), Toast.LENGTH_SHORT).show()
                        return@ActionButton
                    }
                    val label = nameInput.text?.toString()?.trim().orEmpty().ifEmpty { number }
                    CustomShortcutsRepository.addShortcut(
                        this,
                        CustomShortcut(
                            id = UUID.randomUUID().toString(),
                            type = CustomShortcutType.CONTACT,
                            label = label,
                            phone = number,
                            colSpan = colSpan,
                            rowSpan = rowSpan,
                            backgroundColorHex = "#7A3E00"
                        )
                    )
                    renderCurrentPage()
                    dialogRef?.dismiss()
                },
                SeniorOptionDialog.ActionButton(label = getString(R.string.sos_cancel))
            )
        )
    }

    private fun showAppShortcutPicker() {
        var cancelled = false
        val loadingDialog = SeniorOptionDialog.showLoading(
            context = this,
            title = getString(R.string.shortcut_type_app),
            message = getString(R.string.shortcut_loading_apps),
            onCancel = { cancelled = true }
        )

        lifecycleScope.launch(Dispatchers.IO) {
            val mainIntent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
            val appItems = try {
                packageManager.queryIntentActivities(mainIntent, 0)
                    .asSequence()
                    .filter { it.activityInfo.packageName != packageName }
                    .mapNotNull { info ->
                        runCatching {
                            val label = info.loadLabel(packageManager).toString()
                            val icon = runCatching { info.loadIcon(packageManager) }.getOrNull()
                            Triple(label, info.activityInfo.packageName, icon)
                        }.getOrNull()
                    }
                    .distinctBy { it.second }
                    .sortedBy { it.first.lowercase(Locale.getDefault()) }
                    .toList()
            } catch (_: Exception) {
                emptyList()
            }

            withContext(Dispatchers.Main) {
                if (loadingDialog.isShowing) {
                    loadingDialog.dismiss()
                }
                if (cancelled || isFinishing || isDestroyed) return@withContext

                SeniorOptionDialog.showSearchableOptions(
                    context = this@MainActivity,
                    title = getString(R.string.shortcut_type_app),
                    subtitle = getString(R.string.shortcut_pick_app_subtitle),
                    searchHint = getString(R.string.shortcut_search_app_hint),
                    options = appItems.map { (appLabel, pkgName, appIcon) ->
                        SeniorOptionDialog.Option(
                            title = appLabel,
                            iconRes = R.drawable.ic_apps,
                            iconDrawable = appIcon
                        ) {
                            CustomShortcutsRepository.addShortcut(
                                this@MainActivity,
                                CustomShortcut(
                                    id = UUID.randomUUID().toString(),
                                    type = CustomShortcutType.APP,
                                    label = appLabel,
                                    packageName = pkgName,
                                    colSpan = 1,
                                    rowSpan = 1,
                                    backgroundColorHex = "#7A3E00"
                                )
                            )
                            renderCurrentPage()
                        }
                    }
                )
            }
        }
    }

    private fun openWhatsAppChat(rawPhone: String) {
        val digits = rawPhone.filter { it.isDigit() }
        if (digits.isEmpty()) {
            Toast.makeText(this, getString(R.string.shortcut_whatsapp_not_found), Toast.LENGTH_SHORT).show()
            return
        }
        val cleaned = if (digits.startsWith("0") && digits.length in 11..12) digits.drop(1) else digits
        val normalized = if (cleaned.length in 10..11) "55$cleaned" else cleaned
        val waUri = android.net.Uri.parse("https://api.whatsapp.com/send?phone=$normalized")
        val waPkg = findInstalledWhatsAppPackage()
        try {
            val intent = Intent(Intent.ACTION_VIEW, waUri).apply {
                if (waPkg != null) setPackage(waPkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (_: Exception) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, waUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
                Toast.makeText(this, getString(R.string.shortcut_whatsapp_not_found), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun handleItemClick(item: GridItem) {
        if (item.action == DynamicGridAdapter.ACTION_ADD_SHORTCUT) {
            openAddCustomShortcutDialog()
            return
        }

        speakIfEnabled(item.label)

        if (item.action?.startsWith("CALL_CONTACT:") == true) {
            val phone = item.action.removePrefix("CALL_CONTACT:")
            confirmAndCall(item.label, phone)
            return
        }

        if (item.action?.startsWith("WHATSAPP_CHAT:") == true) {
            val phone = item.action.removePrefix("WHATSAPP_CHAT:")
            openWhatsAppChat(phone)
            return
        }

        when (item.type) {
            ItemType.APP -> {
                item.packageName?.let { launchApp(it) }
            }
            ItemType.SHORTCUT -> {
                when (item.action) {
                    "SOS" -> startActivity(Intent(this, SOSActivity::class.java))
                    "CONTACTS" -> startActivity(Intent(this, ContactsActivity::class.java))
                    "AGENDA" -> startActivity(Intent(this, AgendaActivity::class.java))
                    "ALL_APPS" -> startActivity(Intent(this, AllAppsActivity::class.java))
                    "DIALER" -> startActivity(Intent(this, DialerActivity::class.java))
                    "MESSAGES_SMART" -> {
                        val wa = findInstalledWhatsAppPackage()
                        if (wa != null) launchApp(wa)
                        else startActivity(Intent(this, SmsActivity::class.java))
                    }
                    "SMS" -> startActivity(Intent(this, SmsActivity::class.java))
                    "SETTINGS", "SETUP", "FAMILY_AREA" -> {
                        val hasPin = com.telafacil.launcher.features.remote.RemoteCommandParser.isValidPin(
                            SeniorPrefs.getCaregiverPin(this)
                        )
                        if (hasPin) {
                            CaregiverLockDialog.runAlwaysGuarded(this) {
                                startActivity(Intent(this, SettingsActivity::class.java))
                            }
                        } else {
                            startActivity(Intent(this, SettingsActivity::class.java))
                        }
                    }
                    "MAGNIFIER" -> startActivity(Intent(this, MagnifierActivity::class.java))
                    "FLASHLIGHT" -> toggleFlashlight()
                    "MEDICINE" -> startActivity(Intent(this, MedicineActivity::class.java))
                    "REMINDERS" -> CaregiverLockDialog.runAlwaysGuarded(this) {
                        startActivity(Intent(this, com.telafacil.launcher.features.health.RemindersActivity::class.java))
                    }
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

    private fun confirmAndCall(name: String, phone: String) {
        val performCall = {
            val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$phone"))
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                startActivity(intent)
            } else {
                startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
            }
        }
        if (SeniorPrefs.isConfirmBeforeCall(this)) {
            SeniorOptionDialog.showConfirm(
                context = this,
                title = getString(R.string.confirm_call_title),
                message = getString(R.string.confirm_call_contact_message, name, phone),
                positiveLabel = getString(R.string.confirm_call_yes),
                negativeLabel = getString(R.string.confirm_call_no),
                onPositive = { performCall() }
            )
        } else {
            performCall()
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
            speakIfEnabled(getString(statusRes))
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.error_flashlight), Toast.LENGTH_SHORT).show()
            isFlashlightOn = false
        }
    }
}
