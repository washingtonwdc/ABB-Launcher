package com.telafacil.launcher

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import com.google.android.material.card.MaterialCardView
import com.telafacil.launcher.utils.SeniorOptionDialog
import com.telafacil.launcher.utils.SeniorPrefs
import com.telafacil.launcher.utils.SeniorThemePalette
import com.telafacil.launcher.utils.TouchGuard

class OnboardingActivity : AppCompatActivity() {

    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        completeAndClose()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            setContentView(R.layout.activity_onboarding)
        } catch (e: Throwable) {
            completeAndClose()
            return
        }

        val palette = SeniorPrefs.getPalette(this)
        SeniorThemePalette.applySystemBars(this, palette)

        findViewById<ScrollView>(R.id.onboardingRoot).setBackgroundColor(palette.backgroundColor)
        findViewById<TextView>(R.id.onboardingTitle).setTextColor(palette.primaryTextColor)
        findViewById<TextView>(R.id.onboardingSubtitle).setTextColor(palette.secondaryTextColor)

        val permCard = findViewById<MaterialCardView>(R.id.onboardingPermissionsCard)
        permCard.setCardBackgroundColor(palette.surfaceColor)
        permCard.strokeColor = palette.borderColor

        val imageCard = findViewById<MaterialCardView>(R.id.onboardingImageCard)
        imageCard.setCardBackgroundColor(palette.surfaceColor)
        imageCard.strokeColor = palette.borderColor

        findViewById<TextView>(R.id.onboardingPermCallsText).setTextColor(palette.primaryTextColor)
        findViewById<TextView>(R.id.onboardingPermLocationText).setTextColor(palette.primaryTextColor)
        findViewById<TextView>(R.id.onboardingPermLaterText).setTextColor(palette.secondaryTextColor)

        val btnAllow = findViewById<AppCompatButton>(R.id.btnAllowAndStart)
        val btnLater = findViewById<AppCompatButton>(R.id.btnConfigureLater)
        SeniorOptionDialog.stylePrimaryButton(btnAllow, palette)
        SeniorOptionDialog.styleSecondaryButton(btnLater, palette)

        TouchGuard.attachSafeClick(btnAllow, this, "onboarding_allow") {
            val needed = mutableListOf(
                Manifest.permission.CALL_PHONE,
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.SEND_SMS,
                Manifest.permission.ACCESS_FINE_LOCATION
            ).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.filter {
                ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
            }

            if (needed.isEmpty()) {
                completeAndClose()
            } else {
                permissionsLauncher.launch(needed.toTypedArray())
            }
        }

        TouchGuard.attachSafeClick(btnLater, this, "onboarding_later") {
            completeAndClose()
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                completeAndClose()
            }
        })
    }

    private fun completeAndClose() {
        SeniorPrefs.setOnboardingCompleted(this, true)
        finish()
    }
}
