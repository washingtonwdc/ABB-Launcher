package com.telafacil.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.telafacil.launcher.utils.DialerBuffer
import com.telafacil.launcher.utils.PhoneUtils
import com.telafacil.launcher.utils.SeniorOptionDialog
import com.telafacil.launcher.utils.SeniorPrefs
import com.telafacil.launcher.utils.SeniorThemePalette
import com.telafacil.launcher.utils.TouchGuard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DialerActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    companion object {
        private const val REQUEST_CALL_PHONE = 1
        private const val MAX_DIGITS = 20
        private const val STATE_NUMBER = "dialer_number"
    }

    private lateinit var dialerRoot: LinearLayout
    private lateinit var dialerFavoritesSection: LinearLayout
    private lateinit var dialerFavoritesTitle: TextView
    private lateinit var dialerFavoritesContainer: LinearLayout
    private lateinit var digitsDisplay: TextView
    private lateinit var headerTime: TextView
    private lateinit var undoButton: AppCompatButton
    private val buffer = DialerBuffer(MAX_DIGITS)

    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dialer)

        tts = TextToSpeech(this, this)
        dialerRoot = findViewById(R.id.dialerRoot)
        dialerFavoritesSection = findViewById(R.id.dialerFavoritesSection)
        dialerFavoritesTitle = findViewById(R.id.dialerFavoritesTitle)
        dialerFavoritesContainer = findViewById(R.id.dialerFavoritesContainer)
        digitsDisplay = findViewById(R.id.digitsDisplay)
        headerTime = findViewById(R.id.headerTime)
        undoButton = findViewById(R.id.undoButton)

        applyTheme()
        updateClock()
        setupDialpad()
        setupActions()
        buffer.restore(savedInstanceState?.getString(STATE_NUMBER))
        syncDisplay()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_NUMBER, buffer.text)
    }

    override fun onResume() {
        super.onResume()
        applyTheme()
        updateClock()
        com.telafacil.launcher.utils.FontScaleHelper.applyToActivity(this)
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isTtsReady = com.telafacil.launcher.utils.SeniorTtsHelper.configureBestPortugueseVoice(this, tts)
        }
    }

    private fun applyTheme() {
        val palette = SeniorPrefs.getPalette(this)
        SeniorThemePalette.applySystemBars(this, palette)
        dialerRoot.setBackgroundColor(palette.backgroundColor)
        headerTime.setTextColor(palette.primaryTextColor)
        digitsDisplay.setTextColor(palette.primaryTextColor)
        digitsDisplay.setHintTextColor(palette.secondaryTextColor)

        (digitsDisplay.parent as? View)?.backgroundTintList =
            android.content.res.ColorStateList.valueOf(palette.surfaceColor)

        val backBtn = findViewById<AppCompatButton>(R.id.backDialerButton)
        SeniorOptionDialog.styleSecondaryButton(backBtn, palette)

        val plusBtn = findViewById<AppCompatButton>(R.id.plusButton)
        SeniorOptionDialog.styleSecondaryButton(plusBtn, palette)

        val backspaceBtn = findViewById<AppCompatButton>(R.id.backspaceButton)
        SeniorOptionDialog.styleSecondaryButton(backspaceBtn, palette)

        SeniorOptionDialog.styleSecondaryButton(undoButton, palette)

        val favBtn = findViewById<AppCompatButton>(R.id.addContactButton)
        SeniorOptionDialog.styleSecondaryButton(favBtn, palette)
        favBtn.setTextColor(palette.accentButtonBg)

        val callBtn = findViewById<AppCompatButton>(R.id.callButton)
        SeniorOptionDialog.stylePrimaryButton(callBtn, palette)

        val dialpadGrid = findViewById<ViewGroup>(R.id.dialpadGrid)
        for (i in 0 until dialpadGrid.childCount) {
            val child = dialpadGrid.getChildAt(i) as? AppCompatButton ?: continue
            child.backgroundTintList = android.content.res.ColorStateList.valueOf(palette.surfaceColor)
            child.setTextColor(palette.primaryTextColor)
        }

        setupFavoritesBar(palette)
    }

    private fun setupFavoritesBar(palette: SeniorThemePalette) {
        val favorites = com.telafacil.launcher.utils.FavoriteContactsRepository.getFavorites(this)
        if (favorites.isEmpty()) {
            dialerFavoritesSection.visibility = View.GONE
            return
        }
        dialerFavoritesSection.visibility = View.VISIBLE
        dialerFavoritesTitle.setTextColor(palette.secondaryTextColor)
        dialerFavoritesContainer.removeAllViews()

        com.telafacil.launcher.utils.PillLayoutHelper.configurePillRow(dialerFavoritesContainer)

        favorites.forEachIndexed { idx, contact ->
            val btn = com.telafacil.launcher.utils.PillLayoutHelper.createStandardPillButton(
                context = this,
                label = contact.name,
                backgroundColor = palette.surfaceColor,
                textColor = palette.primaryTextColor,
                heightDp = com.telafacil.launcher.utils.PillLayoutHelper.STANDARD_PILL_HEIGHT_DP,
                textSp = 17f,
                maxLines = 1,
                minWidthDp = 96,
                paddingHorizontalDp = 16,
                marginEndDp = 8
            ).apply {
                SeniorOptionDialog.styleSecondaryButton(this, palette)
            }
            TouchGuard.attachSafeClick(btn, this, "dial_fav_$idx") {
                if (SeniorPrefs.isConfirmBeforeCall(this) && !PhoneUtils.isEmergencyNumber(contact.phone)) {
                    SeniorOptionDialog.showConfirm(
                        context = this,
                        title = getString(R.string.confirm_call_title),
                        message = getString(R.string.confirm_call_number_message, "${contact.name} (${contact.phone})"),
                        positiveLabel = getString(R.string.confirm_call_yes),
                        negativeLabel = getString(R.string.confirm_call_no),
                        onPositive = { proceedWithCall(contact.phone) }
                    )
                } else {
                    proceedWithCall(contact.phone)
                }
            }
            dialerFavoritesContainer.addView(btn)
        }
    }

    private fun speakIfEnabled(text: String) {
        if (!SeniorPrefs.isTtsFeedbackEnabled(this)) return
        com.telafacil.launcher.utils.SeniorTtsHelper.speak(
            this,
            tts,
            isTtsReady,
            text,
            "dial_${System.currentTimeMillis()}"
        )
    }

    private fun speakDigit(digit: String) {
        val spoken = when (digit) {
            "*" -> "asterisco"
            "#" -> "jogo da velha"
            "+" -> "mais"
            else -> digit
        }
        speakIfEnabled(spoken)
    }

    private fun updateClock() {
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        headerTime.text = timeFormat.format(Date())
    }

    private fun syncDisplay() {
        digitsDisplay.text = buffer.text
        undoButton.visibility = if (buffer.canUndo) View.VISIBLE else View.GONE
    }

    private fun setupDialpad() {
        val parent = findViewById<ViewGroup>(R.id.dialpadGrid)
        for (i in 0 until parent.childCount) {
            val view = parent.getChildAt(i)
            val tag = view.tag?.toString()
            if (view is TextView && tag != null) {
                TouchGuard.attachSafeClick(view, this, "dial_key_$tag", isDialpad = true) {
                    appendDigit(tag)
                }
                if (tag == "0") {
                    view.setOnLongClickListener {
                        TouchGuard.performGentleHaptic(it, SeniorPrefs.isHapticFeedbackEnabled(this))
                        appendDigit("+")
                        true
                    }
                }
            }
        }
    }

    private fun setupActions() {
        TouchGuard.attachSafeClick(findViewById(R.id.backDialerButton), this, "dial_back") {
            finish()
        }

        TouchGuard.attachSafeClick(findViewById(R.id.plusButton), this, "dial_plus") {
            SeniorOptionDialog.show(
                context = this,
                title = getString(R.string.dialer_add_menu_title),
                options = listOf(
                    SeniorOptionDialog.Option(
                        title = getString(R.string.dialer_add_save_contact),
                        iconRes = R.drawable.ic_contacts
                    ) {
                        com.telafacil.launcher.utils.CaregiverLockDialog.runWithCaregiverGuard(this) {
                            val intent = Intent(this, ContactsActivity::class.java).apply {
                                if (buffer.text.isNotBlank()) {
                                    putExtra(ContactsActivity.EXTRA_PREFILL_PHONE, buffer.text)
                                }
                            }
                            startActivity(intent)
                        }
                    },
                    SeniorOptionDialog.Option(
                        title = getString(R.string.dialer_add_plus_symbol),
                        iconRes = R.drawable.ic_call
                    ) {
                        appendDigit("+")
                    }
                )
            )
        }

        val backspaceButton = findViewById<View>(R.id.backspaceButton)
        TouchGuard.attachSafeClick(backspaceButton, this, "dial_backspace", isDialpad = true) {
            if (buffer.backspace()) {
                syncDisplay()
                speakIfEnabled(getString(R.string.dialer_deleted_speech))
            }
        }

        backspaceButton.setOnLongClickListener {
            TouchGuard.performGentleHaptic(it, SeniorPrefs.isHapticFeedbackEnabled(this))
            if (buffer.clearAll()) {
                syncDisplay()
                speakIfEnabled(getString(R.string.dialer_deleted_speech))
            }
            true
        }

        TouchGuard.attachSafeClick(undoButton, this, "dial_undo", isDialpad = true) {
            if (buffer.undo()) {
                syncDisplay()
                speakIfEnabled(getString(R.string.dialer_undone_speech))
            }
        }

        TouchGuard.attachSafeClick(findViewById(R.id.callButton), this, "dial_call") {
            makeCallWithOptionalConfirmation()
        }

        // Save directly into Favorites when a number is typed, or pick a Favorite to call when empty
        TouchGuard.attachSafeClick(findViewById(R.id.addContactButton), this, "dial_save_favorite") {
            if (buffer.text.isNotBlank()) {
                com.telafacil.launcher.utils.CaregiverLockDialog.runWithCaregiverGuard(this) {
                    val intent = Intent(this, ContactsActivity::class.java).apply {
                        putExtra(ContactsActivity.EXTRA_PREFILL_PHONE, buffer.text)
                    }
                    startActivity(intent)
                }
                return@attachSafeClick
            }
            val favorites = com.telafacil.launcher.utils.FavoriteContactsRepository.getFavorites(this)
            if (favorites.isEmpty()) {
                com.telafacil.launcher.utils.CaregiverLockDialog.runWithCaregiverGuard(this) {
                    startActivity(Intent(this, ContactsActivity::class.java))
                }
                return@attachSafeClick
            }
            SeniorOptionDialog.show(
                context = this,
                title = getString(R.string.dialer_pick_favorite_title),
                options = favorites.map { contact ->
                    SeniorOptionDialog.Option(
                        title = contact.name,
                        subtitle = contact.phone,
                        iconRes = R.drawable.ic_call
                    ) {
                        if (SeniorPrefs.isConfirmBeforeCall(this) && !PhoneUtils.isEmergencyNumber(contact.phone)) {
                            SeniorOptionDialog.showConfirm(
                                context = this,
                                title = getString(R.string.confirm_call_title),
                                message = getString(R.string.confirm_call_number_message, "${contact.name} (${contact.phone})"),
                                positiveLabel = getString(R.string.confirm_call_yes),
                                negativeLabel = getString(R.string.confirm_call_no),
                                onPositive = { proceedWithCall(contact.phone) }
                            )
                        } else {
                            proceedWithCall(contact.phone)
                        }
                    }
                }
            )
        }
    }

    private fun appendDigit(digit: String) {
        if (buffer.append(digit)) {
            syncDisplay()
            speakDigit(digit)
        }
    }

    private fun makeCallWithOptionalConfirmation() {
        val number = buffer.text.trim()
        if (number.isEmpty()) {
            Toast.makeText(this, getString(R.string.error_enter_number), Toast.LENGTH_SHORT).show()
            return
        }
        // Antes qualquer texto (ex.: "*", "12", "+") ia para a ligação e falhava
        // sem explicação. Agora valida e avisa em linguagem simples.
        if (!PhoneUtils.isValidPhoneNumber(number)) {
            Toast.makeText(this, getString(R.string.dialer_invalid_number), Toast.LENGTH_LONG).show()
            speakIfEnabled(getString(R.string.dialer_invalid_number))
            return
        }

        if (SeniorPrefs.isConfirmBeforeCall(this) && !PhoneUtils.isEmergencyNumber(number)) {
            SeniorOptionDialog.showConfirm(
                context = this,
                title = getString(R.string.confirm_call_title),
                message = getString(R.string.confirm_call_number_message, number),
                positiveLabel = getString(R.string.confirm_call_yes),
                negativeLabel = getString(R.string.confirm_call_no),
                onPositive = { proceedWithCall(number) }
            )
        } else {
            proceedWithCall(number)
        }
    }

    private var pendingCallNumber: String? = null

    private fun proceedWithCall(number: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startCallIntent(number)
        } else {
            pendingCallNumber = number
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.CALL_PHONE),
                REQUEST_CALL_PHONE
            )
        }
    }

    private fun startCallIntent(number: String) {
        try {
            val intent = Intent(Intent.ACTION_CALL, PhoneUtils.buildTelUri(number))
            startActivity(intent)
        } catch (_: Exception) {
            // Sem permissão/telefonia para ACTION_CALL: abre o discador do
            // sistema já com o número, em vez de só mostrar erro.
            openSystemDialer(number)
        }
    }

    private fun openSystemDialer(number: String) {
        try {
            startActivity(Intent(Intent.ACTION_DIAL, PhoneUtils.buildTelUri(number)))
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.error_call_failed), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CALL_PHONE) {
            val number = pendingCallNumber ?: buffer.text.trim()
            pendingCallNumber = null
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                if (number.isNotEmpty()) startCallIntent(number)
            } else {
                Toast.makeText(this, getString(R.string.permission_call), Toast.LENGTH_LONG).show()
                if (number.isNotEmpty()) openSystemDialer(number)
            }
        }
    }
}
