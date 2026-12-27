package com.telafacil.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.telafacil.launcher.model.LauncherConfig
import com.telafacil.launcher.utils.BatteryStatusHelper
import com.telafacil.launcher.utils.ConfigLoader
import com.telafacil.launcher.utils.CrashReporter
import com.telafacil.launcher.utils.HardwareUtils
import com.telafacil.launcher.utils.PhoneUtils
import com.telafacil.launcher.utils.SeniorOptionDialog
import com.telafacil.launcher.utils.SeniorPrefs
import com.telafacil.launcher.utils.SosHoldHelper
import com.telafacil.launcher.utils.TouchGuard
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.util.Locale

class SOSActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    companion object {
        @Volatile
        var isCurrentlyShowing: Boolean = false
            private set

        const val EXTRA_HOLD_CONFIRMED = "HOLD_CONFIRMED"
        const val EXTRA_TEST_MODE = "TEST_MODE"
        private const val DEFAULT_DELAY_SECONDS = 5
        private const val GPS_TIMEOUT_MS = 10_000L
        private const val CALL_DELAY_MS = 1_500L
        private const val HOLD_TICK_MS = 40L
    }

    // Views Containers
    private lateinit var sosMenuContainer: LinearLayout
    private lateinit var sosActiveContainer: LinearLayout

    // Menu Views
    private lateinit var testModeBanner: TextView
    private lateinit var activeTestBanner: TextView
    private lateinit var btnBack: LinearLayout
    private lateinit var btnSosCall: FrameLayout
    private lateinit var btnNotifyFamily: LinearLayout
    private lateinit var btnShareLocation: LinearLayout
    private lateinit var textBatteryLevel: TextView
    private lateinit var holdHintText: TextView
    private lateinit var sosHoldProgressBar: ProgressBar

    // Active Views
    private lateinit var statusTitle: TextView
    private lateinit var countdownText: TextView
    private lateinit var cancelButton: AppCompatButton
    private lateinit var locationStatus: TextView
    private lateinit var titleEmergency: TextView
    private lateinit var subtitleEmergency: TextView
    private lateinit var textSosMainLabel: TextView
    private lateinit var textNotifyFamily: TextView
    private lateinit var textShareLocation: TextView

    private lateinit var audioManager: AudioManager
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private val mainHandler = Handler(Looper.getMainLooper())

    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var countDownTimer: CountDownTimer? = null
    private var toneGenerator: ToneGenerator? = null
    private var activeLocationCallback: LocationCallback? = null
    private var gpsTimeoutRunnable: Runnable? = null
    private var pendingCallRunnable: Runnable? = null

    private var isEmergencyTriggered = false
    private var isTestMode = false
    private var contacts: List<String> = emptyList()
    private var triggerDelaySeconds: Int = DEFAULT_DELAY_SECONDS
    private var messageTemplate: String = ""

    // Hold-to-SOS state
    private var isHoldingSos = false
    private var holdStartMs = 0L
    private var lastHoldSecTick = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableLockScreenDisplay()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_sos)

        isTestMode = intent.getBooleanExtra(EXTRA_TEST_MODE, false)
        tts = TextToSpeech(this, this)
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        initViews()
        loadSosConfiguration()
        updateBatteryLevel()

        val isAutoSos = intent.getBooleanExtra("AUTO_SOS", false)
        val isHoldConfirmed = intent.getBooleanExtra(EXTRA_HOLD_CONFIRMED, false)

        when {
            isAutoSos && contacts.isNotEmpty() -> {
                showActiveState()
                statusTitle.text = getString(R.string.fall_detected_title)
                startEmergencyCountdown()
            }
            isHoldConfirmed && (contacts.isNotEmpty() || isTestMode) -> {
                showActiveState()
                statusTitle.text = getString(R.string.sos_sending_help)
                startEmergencyCountdown()
            }
            else -> {
                showMenuState()
                if ((isAutoSos || isHoldConfirmed) && contacts.isEmpty() && !isTestMode) {
                    promptConfigureEmergencyContact()
                }
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isTtsReady = com.telafacil.launcher.utils.SeniorTtsHelper.configureBestPortugueseVoice(this, tts)
        }
    }

    override fun onResume() {
        super.onResume()
        isCurrentlyShowing = true
        loadSosConfiguration()
        updateBatteryLevel()
    }

    override fun onPause() {
        isCurrentlyShowing = false
        super.onPause()
        cancelHoldGesture(announce = false)
    }

    override fun onDestroy() {
        super.onDestroy()
        cancelHoldGesture(announce = false)
        cleanupTimersAndCallbacks()
        tts?.stop()
        tts?.shutdown()
        tts = null
        toneGenerator?.release()
        toneGenerator = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                audioManager.clearCommunicationDevice()
            } catch (_: Exception) {}
        }
        try {
            audioManager.mode = AudioManager.MODE_NORMAL
        } catch (_: Exception) {}
    }

    private fun speakPrompt(text: String) {
        if (SeniorPrefs.isTtsFeedbackEnabled(this)) {
            com.telafacil.launcher.utils.SeniorTtsHelper.speak(
                this,
                tts,
                isTtsReady,
                text,
                "sos_${System.currentTimeMillis()}"
            )
        }
    }

    private fun enableLockScreenDisplay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    private fun loadSosConfiguration() {
        val config = ConfigLoader.loadConfig(this)
        val sosConfig = config?.sosConfiguration
        contacts = sosConfig?.contacts?.filter { PhoneUtils.isValidPhoneNumber(it) } ?: emptyList()
        triggerDelaySeconds = (sosConfig?.triggerDelay ?: DEFAULT_DELAY_SECONDS).coerceIn(3, 15)
        messageTemplate = sosConfig?.messageTemplate?.takeIf { it.isNotBlank() }
            ?: getString(R.string.msg_sos_default_prefix)

        val testBannerVis = if (isTestMode) View.VISIBLE else View.GONE
        testModeBanner.visibility = testBannerVis
        activeTestBanner.visibility = testBannerVis

        applyAccessibilityScale(config)
        updateMainSosButtonLabel()
    }

    private fun updateMainSosButtonLabel() {
        val holdSeconds = SeniorPrefs.getSosHoldSeconds(this)
        holdHintText.text = getString(R.string.sos_hold_hint_seconds, holdSeconds)
        subtitleEmergency.text = getString(R.string.sos_hold_instruction)

        val primary = contacts.firstOrNull()
        textSosMainLabel.text = when {
            isTestMode -> getString(R.string.sos_hold_instruction)
            primary != null -> getString(R.string.sos_hold_instruction)
            else -> getString(R.string.sos_configure_contact_cta)
        }
    }

    private fun initViews() {
        sosMenuContainer = findViewById(R.id.sosMenuContainer)
        sosActiveContainer = findViewById(R.id.sosActiveContainer)

        testModeBanner = findViewById(R.id.testModeBanner)
        activeTestBanner = findViewById(R.id.activeTestBanner)
        btnBack = findViewById(R.id.btnBack)
        btnSosCall = findViewById(R.id.btnSosCall)
        btnNotifyFamily = findViewById(R.id.btnNotifyFamily)
        btnShareLocation = findViewById(R.id.btnShareLocation)
        textBatteryLevel = findViewById(R.id.textBatteryLevel)
        holdHintText = findViewById(R.id.holdHintText)
        sosHoldProgressBar = findViewById(R.id.sosHoldProgressBar)

        statusTitle = findViewById(R.id.statusTitle)
        countdownText = findViewById(R.id.countdownText)
        cancelButton = findViewById(R.id.cancelButton)
        locationStatus = findViewById(R.id.locationStatus)
        titleEmergency = findViewById(R.id.titleEmergency)
        subtitleEmergency = findViewById(R.id.subtitleEmergency)
        textSosMainLabel = findViewById(R.id.textSosMainLabel)
        textNotifyFamily = findViewById(R.id.textNotifyFamily)
        textShareLocation = findViewById(R.id.textShareLocation)

        TouchGuard.attachSafeClick(btnBack, this, "sos_back") { finish() }

        setupHoldToSosButton()

        TouchGuard.attachSafeClick(btnNotifyFamily, this, "sos_notify_family") {
            if (isTestMode) {
                Toast.makeText(this, getString(R.string.sos_test_completed_body), Toast.LENGTH_LONG).show()
                return@attachSafeClick
            }
            if (contacts.isEmpty()) {
                promptConfigureEmergencyContact()
                return@attachSafeClick
            }
            Toast.makeText(this, getString(R.string.sos_notifying_family), Toast.LENGTH_SHORT).show()
            getLocationAndSendSms(contacts)
        }

        TouchGuard.attachSafeClick(btnShareLocation, this, "sos_share_location") {
            showCurrentLocationDialog()
        }

        cancelButton.setOnClickListener {
            cancelEmergency()
        }
    }

    private val sosHoldTickRunnable = object : Runnable {
        override fun run() {
            if (!isHoldingSos) return
            val holdSeconds = SeniorPrefs.getSosHoldSeconds(this@SOSActivity)
            val totalMs = SosHoldHelper.holdDurationMs(holdSeconds)
            val elapsed = System.currentTimeMillis() - holdStartMs
            val progress = SosHoldHelper.calculateProgressPercent(elapsed, totalMs)
            sosHoldProgressBar.progress = progress

            val remainingSec = (((totalMs - elapsed) + 999L) / 1000L).toInt().coerceAtLeast(1)
            holdHintText.text = getString(R.string.sos_hold_progress_label, remainingSec)

            if (remainingSec != lastHoldSecTick) {
                lastHoldSecTick = remainingSec
                vibrateOnce(getSystemVibrator(), 120L)
            }

            if (elapsed >= totalMs) {
                isHoldingSos = false
                sosHoldProgressBar.progress = 100
                onHoldSosCompleted()
            } else {
                mainHandler.postDelayed(this, HOLD_TICK_MS)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupHoldToSosButton() {
        btnSosCall.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (contacts.isEmpty() && !isTestMode) {
                        promptConfigureEmergencyContact()
                        return@setOnTouchListener true
                    }
                    isHoldingSos = true
                    holdStartMs = System.currentTimeMillis()
                    lastHoldSecTick = -1
                    sosHoldProgressBar.progress = 0
                    val holdSeconds = SeniorPrefs.getSosHoldSeconds(this)
                    holdHintText.text = getString(R.string.sos_hold_progress_label, holdSeconds)
                    speakPrompt(getString(R.string.sos_hold_instruction))
                    vibrateOnce(getSystemVibrator(), 100L)
                    mainHandler.removeCallbacks(sosHoldTickRunnable)
                    mainHandler.post(sosHoldTickRunnable)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    view.performClick()
                    if (isHoldingSos) {
                        val elapsed = System.currentTimeMillis() - holdStartMs
                        cancelHoldGesture(announce = true, shortTap = elapsed < 600L)
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (isHoldingSos) {
                        cancelHoldGesture(announce = true, shortTap = false)
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun cancelHoldGesture(announce: Boolean, shortTap: Boolean = false) {
        isHoldingSos = false
        mainHandler.removeCallbacks(sosHoldTickRunnable)
        sosHoldProgressBar.progress = 0
        val holdSeconds = SeniorPrefs.getSosHoldSeconds(this)
        holdHintText.text = getString(R.string.sos_hold_hint_seconds, holdSeconds)
        if (announce) {
            val msg = if (shortTap) {
                getString(R.string.sos_hold_short_tap_warning, holdSeconds)
            } else {
                getString(R.string.sos_hold_cancelled)
            }
            speakPrompt(msg)
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private fun onHoldSosCompleted() {
        if (contacts.isEmpty() && !isTestMode) {
            promptConfigureEmergencyContact()
            return
        }
        showActiveState()
        statusTitle.text = getString(R.string.sos_sending_help)
        startEmergencyCountdown()
    }

    private fun promptConfigureEmergencyContact() {
        SeniorOptionDialog.showConfirm(
            context = this,
            title = getString(R.string.no_contact_configured),
            message = getString(R.string.configure_emergency_contact),
            positiveLabel = getString(R.string.sos_configure),
            onPositive = {
                startActivity(Intent(this, SetupWizardActivity::class.java))
            }
        )
    }

    private fun applyAccessibilityScale(config: LauncherConfig?) {
        val rawScale = config?.visualSettings?.fontScale ?: 1.0f
        val systemScale = resources.configuration.fontScale.coerceAtLeast(1.0f)
        val effectiveScale = (rawScale / systemScale).coerceIn(1.0f, 1.30f)

        fun TextView.scaleFrom(baseSp: Float) {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, baseSp * effectiveScale)
        }

        titleEmergency.scaleFrom(32f)
        subtitleEmergency.scaleFrom(24f)
        textSosMainLabel.scaleFrom(19f)
        textNotifyFamily.scaleFrom(19f)
        textShareLocation.scaleFrom(19f)

        statusTitle.scaleFrom(28f)
        countdownText.scaleFrom(72f)
        cancelButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f * effectiveScale)
        locationStatus.scaleFrom(19f)
    }

    private fun updateBatteryLevel() {
        val pct = HardwareUtils.readBatteryPercentage(this)
        val charging = HardwareUtils.isBatteryCharging(this)
        textBatteryLevel.text = BatteryStatusHelper.formatSimpleLabel(pct, charging)
    }

    private fun showMenuState() {
        sosMenuContainer.visibility = View.VISIBLE
        sosActiveContainer.visibility = View.GONE
        sosActiveContainer.setBackgroundColor(ContextCompat.getColor(this, R.color.abb_sos))
        sosHoldProgressBar.progress = 0
        updateMainSosButtonLabel()
    }

    private fun showActiveState() {
        sosMenuContainer.visibility = View.GONE
        sosActiveContainer.visibility = View.VISIBLE
        sosActiveContainer.setBackgroundColor(ContextCompat.getColor(this, R.color.abb_sos))
    }

    private fun cleanupTimersAndCallbacks() {
        countDownTimer?.cancel()
        countDownTimer = null

        pendingCallRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingCallRunnable = null

        gpsTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        gpsTimeoutRunnable = null

        activeLocationCallback?.let {
            fusedLocationClient.removeLocationUpdates(it)
            activeLocationCallback = null
        }
    }

    private fun cancelEmergency() {
        cleanupTimersAndCallbacks()
        isEmergencyTriggered = false
        speakPrompt(getString(R.string.sos_hold_cancelled))
        showMenuState()
        countdownText.text = triggerDelaySeconds.toString()
        statusTitle.text = getString(R.string.sos_sending_help)
        locationStatus.text = getString(R.string.status_gps_fetching)
        cancelButton.text = getString(R.string.sos_cancel).uppercase()
    }

    private fun getSystemVibrator(): Vibrator {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }

    private fun startEmergencyCountdown() {
        val vibrator = getSystemVibrator()

        toneGenerator?.release()
        toneGenerator = try {
            ToneGenerator(AudioManager.STREAM_ALARM, 100)
        } catch (_: Exception) {
            null
        }

        countDownTimer?.cancel()
        val totalMillis = triggerDelaySeconds * 1000L
        countdownText.text = triggerDelaySeconds.toString()
        if (isTestMode) {
            locationStatus.text = getString(R.string.sos_test_banner)
        }

        countDownTimer = object : CountDownTimer(totalMillis, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                val secs = ((millisUntilFinished / 1000L) + 1L).toInt()
                countdownText.text = secs.toString()
                vibrateOnce(vibrator, 200L)
                toneGenerator?.startTone(ToneGenerator.TONE_CDMA_PIP, 150)
            }

            override fun onFinish() {
                countdownText.text = if (isTestMode) "✓" else getString(R.string.sos_label)
                vibrateOnce(vibrator, 600L)
                toneGenerator?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 400)
                triggerEmergencyActions(contacts)
            }
        }.start()
    }

    private fun vibrateOnce(vibrator: Vibrator, durationMs: Long) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(durationMs)
            }
        } catch (_: Exception) {}
    }

    private fun triggerEmergencyActions(targetContacts: List<String>) {
        if (isEmergencyTriggered) return
        isEmergencyTriggered = true

        // Guaranteed simulation safety: NEVER places real call or sends real SMS in test mode
        if (!SosHoldHelper.shouldDispatchRealEmergency(isTestMode, targetContacts.size)) {
            if (isTestMode) {
                SeniorPrefs.setSosTestCompleted(this, true)
                sosActiveContainer.setBackgroundColor(ContextCompat.getColor(this, R.color.abb_primary))
                statusTitle.text = getString(R.string.sos_test_completed_title)
                locationStatus.text = getString(R.string.sos_test_completed_body)
                cancelButton.text = getString(R.string.close_button)
                speakPrompt(getString(R.string.sos_test_completed_speech))
            }
            return
        }

        statusTitle.text = getString(R.string.msg_sending_sos)
        cancelButton.text = getString(R.string.sos_end)

        getLocationAndSendSms(targetContacts)

        targetContacts.firstOrNull()?.let { primary ->
            makeEmergencyCall(primary)
        }
    }

    @SuppressLint("MissingPermission")
    private fun showCurrentLocationDialog() {
        if (!hasLocationPermission()) {
            Toast.makeText(this, getString(R.string.error_location), Toast.LENGTH_LONG).show()
            return
        }

        Toast.makeText(this, getString(R.string.status_gps_fetching), Toast.LENGTH_SHORT).show()
        fusedLocationClient.lastLocation.addOnSuccessListener { location ->
            if (location == null) {
                Toast.makeText(this, getString(R.string.error_location), Toast.LENGTH_LONG).show()
                return@addOnSuccessListener
            }

            val coords = String.format(Locale.US, "%.5f, %.5f", location.latitude, location.longitude)
            val mapsUrl = "https://maps.google.com/?q=${location.latitude},${location.longitude}"
            SeniorOptionDialog.showConfirm(
                context = this,
                title = getString(R.string.sos_my_location_title),
                message = getString(R.string.sos_my_location_body, coords),
                positiveLabel = getString(R.string.sos_open_map),
                onPositive = {
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mapsUrl)))
                    } catch (_: Exception) {
                        Toast.makeText(this, getString(R.string.error_location), Toast.LENGTH_SHORT).show()
                    }
                },
                neutralLabel = getString(R.string.sos_send_to_family),
                onNeutral = {
                    if (isTestMode) {
                        Toast.makeText(this, getString(R.string.sos_test_completed_body), Toast.LENGTH_LONG).show()
                    } else if (contacts.isEmpty()) {
                        promptConfigureEmergencyContact()
                    } else {
                        sendSmsToAll(contacts, createMessage(location))
                    }
                },
                negativeLabel = getString(R.string.close_button)
            )
        }.addOnFailureListener {
            Toast.makeText(this, getString(R.string.error_location), Toast.LENGTH_LONG).show()
        }
    }

    @SuppressLint("MissingPermission")
    private fun getLocationAndSendSms(targetContacts: List<String>) {
        if (isTestMode) return
        // Interruptor das Configurações: desligado = SMS de SOS sem localização.
        // Ligado (padrão) = SMS com o link do Google Maps; se a localização
        // estiver indisponível, o SMS sai mesmo assim avisando isso.
        if (!SeniorPrefs.isSosLocationSmsEnabled(this)) {
            sendSmsToAll(targetContacts, messageTemplate)
            return
        }
        if (!hasLocationPermission()) {
            sendSmsToAll(targetContacts, "$messageTemplate ${getString(R.string.status_sos_no_location)}")
            return
        }

        locationStatus.text = getString(R.string.status_gps_fetching)

        fusedLocationClient.lastLocation.addOnSuccessListener { location ->
            if (location != null) {
                sendSmsToAll(targetContacts, createMessage(location))
                locationStatus.text = getString(R.string.status_gps_sent_cache)
            } else {
                requestFreshLocationWithTimeout(targetContacts)
            }
        }.addOnFailureListener {
            sendSmsToAll(targetContacts, "$messageTemplate ${getString(R.string.status_sos_gps_error)}")
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestFreshLocationWithTimeout(targetContacts: List<String>) {
        var smsDispatched = false

        val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000L)
            .setWaitForAccurateLocation(false)
            .setMaxUpdates(1)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                if (smsDispatched) return
                smsDispatched = true
                gpsTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
                fusedLocationClient.removeLocationUpdates(this)
                activeLocationCallback = null

                val location = result.lastLocation
                if (location != null) {
                    sendSmsToAll(targetContacts, createMessage(location))
                    locationStatus.text = getString(R.string.status_gps_sent_fresh)
                } else {
                    sendSmsToAll(targetContacts, "$messageTemplate ${getString(R.string.status_sos_no_location)}")
                }
            }
        }

        val timeoutRunnable = Runnable {
            if (smsDispatched) return@Runnable
            smsDispatched = true
            fusedLocationClient.removeLocationUpdates(callback)
            activeLocationCallback = null
            sendSmsToAll(targetContacts, "$messageTemplate ${getString(R.string.status_sos_no_location)}")
            locationStatus.text = getString(R.string.status_sos_no_location)
        }

        activeLocationCallback = callback
        gpsTimeoutRunnable = timeoutRunnable
        mainHandler.postDelayed(timeoutRunnable, GPS_TIMEOUT_MS)
        fusedLocationClient.requestLocationUpdates(locationRequest, callback, Looper.getMainLooper())
    }

    private fun createMessage(location: Location): String {
        return "$messageTemplate https://maps.google.com/?q=${location.latitude},${location.longitude}"
    }

    private fun sendSmsToAll(targetContacts: List<String>, message: String) {
        if (isTestMode || !isEmergencyTriggered) return
        val validContacts = targetContacts.filter { PhoneUtils.isValidPhoneNumber(it) }
        if (validContacts.isEmpty()) return

        if (PhoneUtils.hasSendSmsPermission(this)) {
            var anySent = false
            validContacts.forEach { contact ->
                if (PhoneUtils.sendSms(this, contact, message)) {
                    anySent = true
                }
            }
            if (anySent) {
                Toast.makeText(this, getString(R.string.msg_sms_sent), Toast.LENGTH_LONG).show()
            }
        } else {
            val primary = validContacts.first()
            if (PhoneUtils.sendSms(this, primary, message)) {
                Toast.makeText(this, getString(R.string.msg_sms_sent), Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun makeEmergencyCall(number: String) {
        if (isTestMode) return
        if (!hasCallPermission()) {
            Toast.makeText(this, getString(R.string.permission_call), Toast.LENGTH_LONG).show()
            return
        }

        pendingCallRunnable?.let { mainHandler.removeCallbacks(it) }
        val callRunnable = Runnable {
            if (isFinishing || isDestroyed || isTestMode) return@Runnable
            try {
                CrashReporter.log("SOS emergency call triggered")
                audioManager.mode = AudioManager.MODE_IN_CALL
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val speakerDevice = audioManager.availableCommunicationDevices
                        .find { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    if (speakerDevice != null) {
                        audioManager.setCommunicationDevice(speakerDevice)
                    }
                } else {
                    @Suppress("DEPRECATION")
                    audioManager.isSpeakerphoneOn = true
                }

                val intent = Intent(Intent.ACTION_CALL, PhoneUtils.buildTelUri(number))
                startActivity(intent)
            } catch (e: Exception) {
                CrashReporter.recordException("SOSActivity.makeEmergencyCall", e)
                Toast.makeText(this, getString(R.string.error_call_failed), Toast.LENGTH_SHORT).show()
            }
        }

        pendingCallRunnable = callRunnable
        mainHandler.postDelayed(callRunnable, CALL_DELAY_MS)
    }

    private fun hasLocationPermission(): Boolean {
        return ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun hasSmsPermission(): Boolean = true

    private fun hasCallPermission(): Boolean {
        return ActivityCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED
    }
}