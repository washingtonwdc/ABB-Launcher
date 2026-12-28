package com.telafacil.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.graphics.ColorUtils
import com.telafacil.launcher.utils.SeniorOptionDialog
import com.telafacil.launcher.utils.SeniorPrefs
import com.telafacil.launcher.utils.SeniorThemePalette
import com.telafacil.launcher.utils.TouchGuard
import com.telafacil.launcher.utils.WallpaperHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LockScreenActivity : AppCompatActivity() {

    companion object {
        @Volatile
        var isCurrentlyShowing: Boolean = false
            private set
    }

    private lateinit var lockWallpaperContainer: FrameLayout
    private lateinit var lockWallpaperImage: ImageView
    private lateinit var lockWallpaperScrim: View
    private lateinit var lockRoot: LinearLayout
    private lateinit var lockBatteryPill: LinearLayout
    private lateinit var lockBatteryIcon: ImageView
    private lateinit var lockBatteryText: TextView
    private lateinit var lockClockText: TextView
    private lateinit var lockDateText: TextView
    private lateinit var lockHintText: TextView
    private lateinit var btnLockUnlock: AppCompatButton
    private lateinit var btnLockSos: AppCompatButton

    private val timeAndBatteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            updateClockAndDate()
            updateBattery()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

        setContentView(R.layout.activity_lock_screen)

        lockWallpaperContainer = findViewById(R.id.lockWallpaperContainer)
        lockWallpaperImage = findViewById(R.id.lockWallpaperImage)
        lockWallpaperScrim = findViewById(R.id.lockWallpaperScrim)
        lockRoot = findViewById(R.id.lockRoot)
        lockBatteryPill = findViewById(R.id.lockBatteryPill)
        lockBatteryIcon = findViewById(R.id.lockBatteryIcon)
        lockBatteryText = findViewById(R.id.lockBatteryText)
        lockClockText = findViewById(R.id.lockClockText)
        lockDateText = findViewById(R.id.lockDateText)
        lockHintText = findViewById(R.id.lockHintText)
        btnLockUnlock = findViewById(R.id.btnLockUnlock)
        btnLockSos = findViewById(R.id.btnLockSos)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Keep lock screen active until user taps Unlock or SOS
            }
        })

        TouchGuard.attachSafeClick(btnLockUnlock, this, "lock_unlock") {
            finish()
        }

        TouchGuard.attachSafeClick(btnLockSos, this, "lock_sos") {
            startActivity(Intent(this, SOSActivity::class.java))
            finish()
        }

        applyThemeAndWallpaper()
        updateClockAndDate()
        updateBattery()
    }

    override fun onStart() {
        super.onStart()
        isCurrentlyShowing = true
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(timeAndBatteryReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(timeAndBatteryReceiver, filter)
        }
    }

    override fun onStop() {
        isCurrentlyShowing = false
        try {
            unregisterReceiver(timeAndBatteryReceiver)
        } catch (_: Exception) {
        }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        applyThemeAndWallpaper()
        updateClockAndDate()
        updateBattery()
    }

    private fun applyThemeAndWallpaper() {
        val palette = SeniorPrefs.getPalette(this)
        SeniorThemePalette.applySystemBars(this, palette)

        WallpaperHelper.applyToBackground(
            context = this,
            imageView = lockWallpaperImage,
            scrimView = lockWallpaperScrim,
            rootView = lockWallpaperContainer,
            palette = palette
        )
        val hasWallpaper = WallpaperHelper.hasActiveWallpaper(this)
        lockRoot.setBackgroundColor(if (hasWallpaper) Color.TRANSPARENT else palette.backgroundColor)

        val surfaceColor = if (hasWallpaper) {
            ColorUtils.setAlphaComponent(palette.surfaceColor, 224)
        } else {
            palette.surfaceColor
        }
        lockBatteryPill.backgroundTintList = ColorStateList.valueOf(surfaceColor)
        lockBatteryText.setTextColor(palette.primaryTextColor)
        lockBatteryIcon.imageTintList = ColorStateList.valueOf(palette.accentButtonBg)

        lockClockText.setTextColor(palette.primaryTextColor)
        lockDateText.setTextColor(palette.secondaryTextColor)
        lockHintText.setTextColor(palette.secondaryTextColor)

        if (hasWallpaper) {
            val isDarkTheme = palette.theme != com.telafacil.launcher.utils.SeniorTheme.LIGHT_HIGH_CONTRAST
            val shadow = if (isDarkTheme) 0xCC000000.toInt() else 0xCCFFF8EC.toInt()
            lockClockText.setShadowLayer(10f, 0f, 2f, shadow)
            lockDateText.setShadowLayer(6f, 0f, 1f, shadow)
            lockHintText.setShadowLayer(6f, 0f, 1f, shadow)
        } else {
            lockClockText.setShadowLayer(0f, 0f, 0f, 0)
            lockDateText.setShadowLayer(0f, 0f, 0f, 0)
            lockHintText.setShadowLayer(0f, 0f, 0f, 0)
        }

        SeniorOptionDialog.stylePrimaryButton(btnLockUnlock, palette)
    }

    private fun updateClockAndDate() {
        val now = Date()
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateFmt = SimpleDateFormat("EEEE, d 'de' MMMM", Locale("pt", "BR"))
        lockClockText.text = timeFmt.format(now)
        val rawDate = dateFmt.format(now)
        lockDateText.text = rawDate.replaceFirstChar { it.uppercase() }
    }

    private fun updateBattery() {
        val bm = getSystemService(BATTERY_SERVICE) as? BatteryManager
        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 100
        lockBatteryText.text = "$pct%"
    }
}
