package com.abb.launcher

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
import android.util.TypedValue
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.app.ActivityCompat
import com.abb.launcher.model.LauncherConfig
import com.abb.launcher.utils.ConfigLoader
import com.abb.launcher.utils.HardwareUtils
import com.abb.launcher.utils.PhoneUtils
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

class SOSActivity : AppCompatActivity() {

    companion object {
        private const val DEFAULT_DELAY_SECONDS = 5
        private const val GPS_TIMEOUT_MS = 10_000L
        private const val CALL_DELAY_MS = 1_500L
    }

    // Views Containers
    private lateinit var sosMenuContainer: ConstraintLayout
    private lateinit var sosActiveContainer: LinearLayout

    // Menu Views
    private lateinit var btnBack: LinearLayout
    private lateinit var btnSosCall: FrameLayout
    private lateinit var btnNotifyFamily: LinearLayout
    private lateinit var btnShareLocation: LinearLayout
    private lateinit var textBatteryLevel: TextView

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

    private var countDownTimer: CountDownTimer? = null
    private var toneGenerator: ToneGenerator? = null
    private var activeLocationCallback: LocationCallback? = null
    private var gpsTimeoutRunnable: Runnable? = null
    private var pendingCallRunnable: Runnable? = null

    private var isEmergencyTriggered = false
    private var contacts: List<String> = emptyList()
    private var triggerDelaySeconds: Int = DEFAULT_DELAY_SECONDS
    private var messageTemplate: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableLockScreenDisplay()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_sos)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        initViews()
        loadSosConfiguration()
        updateBatteryLevel()

        val isAutoSos = intent.getBooleanExtra("AUTO_SOS", false)
        if (isAutoSos && contacts.isNotEmpty()) {
            showActiveState()
            statusTitle.text = getString(R.string.fall_detected_title)
            startEmergencyCountdown()
        } else {
            showMenuState()
            if (isAutoSos && contacts.isEmpty()) {
                Toast.makeText(this, getString(R.string.msg_no_contacts_config), Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        loadSosConfiguration()
        updateBatteryLevel()
    }

    override fun onDestroy() {
        super.onDestroy()
        cleanupTimersAndCallbacks()
        toneGenerator?.release()
        toneGenerator = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                audioManager.clearCommunicationDevice()
            } catch (_: Exception) {}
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

        applyAccessibilityScale(config)
        updateMainSosButtonLabel()
    }

    private fun updateMainSosButtonLabel() {
        val primary = contacts.firstOrNull()
        textSosMainLabel.text = if (primary != null) {
            getString(R.string.sos_call_configured_contact, primary)
        } else {
            getString(R.string.sos_configure_contact_cta)
        }
    }

    private fun initViews() {
        sosMenuContainer = findViewById(R.id.sosMenuContainer)
        sosActiveContainer = findViewById(R.id.sosActiveContainer)

        btnBack = findViewById(R.id.btnBack)
        btnSosCall = findViewById(R.id.btnSosCall)
        btnNotifyFamily = findViewById(R.id.btnNotifyFamily)
        btnShareLocation = findViewById(R.id.btnShareLocation)
        textBatteryLevel = findViewById(R.id.textBatteryLevel)

        statusTitle = findViewById(R.id.statusTitle)
        countdownText = findViewById(R.id.countdownText)
        cancelButton = findViewById(R.id.cancelButton)
        locationStatus = findViewById(R.id.locationStatus)
        titleEmergency = findViewById(R.id.titleEmergency)
        subtitleEmergency = findViewById(R.id.subtitleEmergency)
        textSosMainLabel = findViewById(R.id.textSosMainLabel)
        textNotifyFamily = findViewById(R.id.textNotifyFamily)
        textShareLocation = findViewById(R.id.textShareLocation)

        btnBack.setOnClickListener { finish() }

        btnSosCall.setOnClickListener {
            if (contacts.isEmpty()) {
                promptConfigureEmergencyContact()
                return@setOnClickListener
            }
            showActiveState()
            statusTitle.text = getString(R.string.sos_sending_help)
            startEmergencyCountdown()
        }

        btnNotifyFamily.setOnClickListener {
            if (contacts.isEmpty()) {
                promptConfigureEmergencyContact()
                return@setOnClickListener
            }
            Toast.makeText(this, getString(R.string.sos_notifying_family), Toast.LENGTH_SHORT).show()
            getLocationAndSendSms(contacts)
        }

        btnShareLocation.setOnClickListener {
            showCurrentLocationDialog()
        }

        cancelButton.setOnClickListener {
            cancelEmergency()
        }
    }

    private fun promptConfigureEmergencyContact() {
        AlertDialog.Builder(this)
            .setTitle(R.string.no_contact_configured)
            .setMessage(R.string.configure_emergency_contact)
            .setPositiveButton(R.string.sos_configure) { _, _ ->
                startActivity(Intent(this, SetupWizardActivity::class.java))
            }
            .setNegativeButton(R.string.sos_cancel, null)
            .show()
    }

    private fun applyAccessibilityScale(config: LauncherConfig?) {
        val rawScale = config?.visualSettings?.fontScale ?: 1.0f
        val systemScale = resources.configuration.fontScale.coerceAtLeast(1.0f)
        // Avoid double-scaling when Android system font size is already enlarged
        val effectiveScale = (rawScale / systemScale).coerceIn(1.0f, 1.35f)

        fun TextView.scaleFrom(baseSp: Float) {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, baseSp * effectiveScale)
        }

        titleEmergency.scaleFrom(36f)
        subtitleEmergency.scaleFrom(18f)
        textSosMainLabel.scaleFrom(22f)
        textNotifyFamily.scaleFrom(20f)
        textShareLocation.scaleFrom(20f)
        textBatteryLevel.scaleFrom(18f)

        statusTitle.scaleFrom(30f)
        countdownText.scaleFrom(72f)
        cancelButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f * effectiveScale)
        locationStatus.scaleFrom(20f)
    }

    private fun updateBatteryLevel() {
        val pct = HardwareUtils.readBatteryPercentage(this)
        textBatteryLevel.text = pct?.let { "$it%" } ?: "--%"
    }

    private fun showMenuState() {
        sosMenuContainer.visibility = View.VISIBLE
        sosActiveContainer.visibility = View.GONE
    }

    private fun showActiveState() {
        sosMenuContainer.visibility = View.GONE
        sosActiveContainer.visibility = View.VISIBLE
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
        showMenuState()
        countdownText.text = triggerDelaySeconds.toString()
        statusTitle.text = getString(R.string.sos_sending_help)
        locationStatus.text = getString(R.string.status_gps_fetching)
        cancelButton.text = getString(R.string.sos_cancel).uppercase()
    }

    private fun startEmergencyCountdown() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

        toneGenerator?.release()
        toneGenerator = try {
            ToneGenerator(AudioManager.STREAM_ALARM, 100)
        } catch (_: Exception) {
            null
        }

        countDownTimer?.cancel()
        val totalMillis = triggerDelaySeconds * 1000L
        countdownText.text = triggerDelaySeconds.toString()

        countDownTimer = object : CountDownTimer(totalMillis, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                countdownText.text = ((millisUntilFinished / 1000L) + 1L).toString()
                vibrateOnce(vibrator, 200L)
                toneGenerator?.startTone(ToneGenerator.TONE_CDMA_PIP, 150)
            }

            override fun onFinish() {
                countdownText.text = getString(R.string.sos_label)
                vibrateOnce(vibrator, 800L)
                toneGenerator?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 500)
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

            val coords = String.format("%.5f, %.5f", location.latitude, location.longitude)
            val mapsUrl = "https://maps.google.com/?q=${location.latitude},${location.longitude}"
            AlertDialog.Builder(this)
                .setTitle(R.string.sos_my_location_title)
                .setMessage(getString(R.string.sos_my_location_body, coords))
                .setPositiveButton(R.string.sos_open_map) { _, _ ->
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mapsUrl)))
                    } catch (_: Exception) {
                        Toast.makeText(this, getString(R.string.error_location), Toast.LENGTH_SHORT).show()
                    }
                }
                .setNeutralButton(R.string.sos_send_to_family) { _, _ ->
                    if (contacts.isEmpty()) {
                        promptConfigureEmergencyContact()
                    } else {
                        sendSmsToAll(contacts, createMessage(location))
                    }
                }
                .setNegativeButton(R.string.close_button, null)
                .show()
        }.addOnFailureListener {
            Toast.makeText(this, getString(R.string.error_location), Toast.LENGTH_LONG).show()
        }
    }

    @SuppressLint("MissingPermission")
    private fun getLocationAndSendSms(targetContacts: List<String>) {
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
        if (!hasSmsPermission()) {
            Toast.makeText(this, getString(R.string.permission_sms), Toast.LENGTH_LONG).show()
            return
        }

        var sentCount = 0
        for (phone in targetContacts) {
            if (PhoneUtils.sendSms(this, phone, message)) {
                sentCount++
            }
        }

        if (sentCount > 0 && sosMenuContainer.visibility == View.VISIBLE) {
            Toast.makeText(this, getString(R.string.msg_sms_sent), Toast.LENGTH_LONG).show()
        }
    }

    private fun makeEmergencyCall(number: String) {
        if (!hasCallPermission()) {
            Toast.makeText(this, getString(R.string.permission_call), Toast.LENGTH_LONG).show()
            return
        }

        pendingCallRunnable?.let { mainHandler.removeCallbacks(it) }
        val callRunnable = Runnable {
            if (isFinishing || isDestroyed) return@Runnable
            try {
                com.abb.launcher.utils.CrashReporter.log("SOS emergency call triggered")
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
                com.abb.launcher.utils.CrashReporter.recordException("SOSActivity.makeEmergencyCall", e)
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

    private fun hasSmsPermission(): Boolean {
        return ActivityCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun hasCallPermission(): Boolean {
        return ActivityCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED
    }
}