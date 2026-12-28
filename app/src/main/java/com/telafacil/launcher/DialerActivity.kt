package com.telafacil.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.bumptech.glide.Glide
import com.google.android.material.card.MaterialCardView
import com.telafacil.launcher.model.FavoriteContact
import com.telafacil.launcher.utils.CaregiverLockDialog
import com.telafacil.launcher.utils.DialerBuffer
import com.telafacil.launcher.utils.FavoriteContactsRepository
import com.telafacil.launcher.utils.FontScaleHelper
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
    private val dialHoldHandler = Handler(Looper.getMainLooper())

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

    override fun onPause() {
        dialHoldHandler.removeCallbacksAndMessages(null)
        super.onPause()
    }

    override fun onDestroy() {
        dialHoldHandler.removeCallbacksAndMessages(null)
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

        refreshDialpadKeyLabels(palette)
        setupFavoritesBar(palette)
    }

    private fun setupFavoritesBar(palette: SeniorThemePalette) {
        val favorites = FavoriteContactsRepository.getFavorites(this)
        if (favorites.isEmpty()) {
            dialerFavoritesSection.visibility = View.GONE
            return
        }
        dialerFavoritesSection.visibility = View.VISIBLE
        dialerFavoritesTitle.setTextColor(palette.secondaryTextColor)
        dialerFavoritesContainer.removeAllViews()

        val density = resources.displayMetrics.density
        val fontScale = FontScaleHelper.relativeScale(this)
        val photoSizePx = (48 * density).toInt()
        val padH = (10 * density).toInt()
        val padV = (6 * density).toInt()

        favorites.forEachIndexed { idx, contact ->
            val card = MaterialCardView(this).apply {
                radius = 18f * density
                strokeWidth = (2 * density).toInt()
                strokeColor = palette.borderColor
                setCardBackgroundColor(palette.surfaceColor)
                cardElevation = 2f * density
                isClickable = true
                isFocusable = true
                contentDescription = "${getString(R.string.favorites_call_button)} ${contact.name}"
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = (8 * density).toInt()
                }
            }

            val inner = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(padH, padV, padH, padV)
            }

            val photoFrame = FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(photoSizePx, photoSizePx)
            }

            val photoView = ImageView(this).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                scaleType = ImageView.ScaleType.CENTER_CROP
                contentDescription = null
            }

            val placeholderView = ImageView(this).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                setImageResource(R.drawable.ic_person)
                setBackgroundResource(R.drawable.bg_home_header_pill)
                backgroundTintList = android.content.res.ColorStateList.valueOf(palette.backgroundColor)
                imageTintList = android.content.res.ColorStateList.valueOf(palette.accentButtonBg)
                val iconPad = (10 * density).toInt()
                setPadding(iconPad, iconPad, iconPad, iconPad)
                contentDescription = null
            }

            if (!contact.photoUri.isNullOrBlank()) {
                photoView.visibility = View.VISIBLE
                placeholderView.visibility = View.GONE
                Glide.with(this)
                    .load(contact.photoUri)
                    .circleCrop()
                    .placeholder(R.drawable.ic_person)
                    .error(R.drawable.ic_person)
                    .into(photoView)
            } else {
                photoView.visibility = View.GONE
                placeholderView.visibility = View.VISIBLE
            }

            photoFrame.addView(photoView)
            photoFrame.addView(placeholderView)

            val shortName = contact.name.trim().split(Regex("\\s+")).firstOrNull().orEmpty()
                .ifEmpty { contact.name }
            val nameView = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = (3 * density).toInt()
                }
                text = shortName
                setTextColor(palette.primaryTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f * fontScale)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = (76 * density).toInt()
                gravity = Gravity.CENTER
            }

            inner.addView(photoFrame)
            inner.addView(nameView)
            card.addView(inner)

            TouchGuard.attachSafeClick(card, this, "dial_fav_$idx") {
                callFavoriteContact(contact)
            }
            dialerFavoritesContainer.addView(card)
        }
    }

    private fun callFavoriteContact(contact: FavoriteContact) {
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

    private fun refreshDialpadKeyLabels(palette: SeniorThemePalette) {
        val favorites = FavoriteContactsRepository.getFavorites(this)
        val byId = favorites.associateBy { it.id }
        val dialpadGrid = findViewById<ViewGroup>(R.id.dialpadGrid) ?: return
        for (i in 0 until dialpadGrid.childCount) {
            val btn = dialpadGrid.getChildAt(i) as? AppCompatButton ?: continue
            val tag = btn.tag?.toString() ?: continue
            if (tag.length == 1 && tag[0] in '1'..'9') {
                val contactId = SeniorPrefs.getSpeedDialContactId(this, tag)
                val contact = contactId?.let { byId[it] }
                if (contact != null) {
                    val firstName = contact.name.trim().split(Regex("\\s+")).firstOrNull().orEmpty()
                        .ifEmpty { contact.name }
                    val sub = "★ $firstName"
                    val full = "$tag\n$sub"
                    val span = SpannableString(full)
                    span.setSpan(AbsoluteSizeSpan(28, true), 0, tag.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    span.setSpan(AbsoluteSizeSpan(11, true), tag.length + 1, full.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    span.setSpan(ForegroundColorSpan(palette.accentButtonBg), tag.length + 1, full.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    btn.maxLines = 2
                    btn.setLineSpacing(0f, 0.85f)
                    btn.text = span
                    btn.contentDescription = "$tag, atalho ${contact.name}"
                } else {
                    btn.maxLines = 1
                    btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f)
                    btn.text = tag
                    btn.contentDescription = tag
                }
            }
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

    @SuppressLint("ClickableViewAccessibility")
    private fun setupDialpad() {
        val parent = findViewById<ViewGroup>(R.id.dialpadGrid)
        for (i in 0 until parent.childCount) {
            val view = parent.getChildAt(i)
            val tag = view.tag?.toString()
            if (view is TextView && tag != null) {
                if (tag.length == 1 && tag[0] in '1'..'9') {
                    var active = false
                    var reached3s = false
                    var reached10s = false
                    var startMs = 0L
                    val tick = object : Runnable {
                        override fun run() {
                            if (!active || !view.isAttachedToWindow) {
                                active = false
                                return
                            }
                            val elapsed = SystemClock.elapsedRealtime() - startMs
                            if (!reached3s && elapsed >= 3_000L) {
                                reached3s = true
                                TouchGuard.performGentleHaptic(view, SeniorPrefs.isHapticFeedbackEnabled(this@DialerActivity))
                            }
                            if (!reached10s && elapsed >= 10_000L) {
                                reached10s = true
                                active = false
                                view.isPressed = false
                                TouchGuard.performGentleHaptic(view, SeniorPrefs.isHapticFeedbackEnabled(this@DialerActivity))
                                CaregiverLockDialog.runWithCaregiverGuard(this@DialerActivity) {
                                    showAssignSpeedDialDialog(tag)
                                }
                            } else {
                                dialHoldHandler.postDelayed(this, 50L)
                            }
                        }
                    }
                    view.setOnTouchListener { v, event ->
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                active = true
                                reached3s = false
                                reached10s = false
                                startMs = SystemClock.elapsedRealtime()
                                v.isPressed = true
                                dialHoldHandler.removeCallbacks(tick)
                                dialHoldHandler.postDelayed(tick, 50L)
                                true
                            }
                            MotionEvent.ACTION_MOVE -> {
                                if (active && (event.x < 0f || event.x > v.width || event.y < 0f || event.y > v.height)) {
                                    active = false
                                    v.isPressed = false
                                    dialHoldHandler.removeCallbacks(tick)
                                }
                                true
                            }
                            MotionEvent.ACTION_UP -> {
                                v.isPressed = false
                                dialHoldHandler.removeCallbacks(tick)
                                if (active) {
                                    active = false
                                    if (reached3s && !reached10s) {
                                        handleSpeedDialHold3s(tag)
                                    } else if (!reached3s) {
                                        val tremorOn = SeniorPrefs.isTremorGuardEnabled(this)
                                        val interval = TouchGuard.intervalFor(tremorOn, isDialpad = true)
                                        if (TouchGuard.shouldAcceptClick("dial_key_$tag", SystemClock.elapsedRealtime(), interval)) {
                                            TouchGuard.performGentleHaptic(v, SeniorPrefs.isHapticFeedbackEnabled(this))
                                            appendDigit(tag)
                                            v.performClick()
                                        }
                                    }
                                }
                                true
                            }
                            MotionEvent.ACTION_CANCEL -> {
                                active = false
                                v.isPressed = false
                                dialHoldHandler.removeCallbacks(tick)
                                true
                            }
                            else -> false
                        }
                    }
                } else {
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
    }

    private fun handleSpeedDialHold3s(digit: String) {
        val contactId = SeniorPrefs.getSpeedDialContactId(this, digit)
        val contact = contactId?.let { id ->
            FavoriteContactsRepository.getFavorites(this).firstOrNull { it.id == id }
        }
        if (contact != null) {
            speakIfEnabled(getString(R.string.dialer_speed_dial_calling, contact.name))
            callFavoriteContact(contact)
        } else {
            CaregiverLockDialog.runWithCaregiverGuard(this) {
                showAssignSpeedDialDialog(digit)
            }
        }
    }

    private fun showSpeedDialKeysMenu() {
        val favoritesById = FavoriteContactsRepository.getFavorites(this).associateBy { it.id }
        val options = (1..9).map { num ->
            val digit = num.toString()
            val contact = SeniorPrefs.getSpeedDialContactId(this, digit)?.let { favoritesById[it] }
            SeniorOptionDialog.Option(
                title = getString(R.string.dialer_speed_dial_key_option, digit),
                subtitle = if (contact != null) {
                    getString(R.string.dialer_speed_dial_assigned, "${contact.name} (${contact.phone})")
                } else {
                    getString(R.string.dialer_speed_dial_unassigned, digit)
                },
                iconRes = R.drawable.ic_call,
                selected = contact != null
            ) {
                showAssignSpeedDialDialog(digit)
            }
        }
        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.dialer_speed_dial_pick_key_title),
            options = options
        )
    }

    private fun showAssignSpeedDialDialog(digit: String) {
        val favorites = FavoriteContactsRepository.getFavorites(this)
        val currentId = SeniorPrefs.getSpeedDialContactId(this, digit)
        if (favorites.isEmpty() && currentId == null) {
            Toast.makeText(this, getString(R.string.dialer_speed_dial_no_favorites), Toast.LENGTH_LONG).show()
            return
        }
        val options = favorites.map { contact ->
            SeniorOptionDialog.Option(
                title = contact.name,
                subtitle = contact.phone,
                iconRes = R.drawable.ic_call,
                selected = contact.id == currentId
            ) {
                SeniorPrefs.setSpeedDialContactId(this, digit, contact.id)
                val msg = getString(R.string.dialer_speed_dial_saved, digit, contact.name)
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                speakIfEnabled(msg)
                refreshDialpadKeyLabels(SeniorPrefs.getPalette(this))
                FontScaleHelper.applyToActivity(this)
            }
        }.toMutableList()

        if (currentId != null) {
            options.add(
                SeniorOptionDialog.Option(
                    title = getString(R.string.dialer_speed_dial_remove),
                    iconRes = null
                ) {
                    SeniorPrefs.setSpeedDialContactId(this, digit, null)
                    val msg = getString(R.string.dialer_speed_dial_removed, digit)
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                    refreshDialpadKeyLabels(SeniorPrefs.getPalette(this))
                    FontScaleHelper.applyToActivity(this)
                }
            )
        }

        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.dialer_speed_dial_assign_title, digit),
            subtitle = getString(R.string.dialer_speed_dial_assign_subtitle, digit),
            options = options
        )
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
                        CaregiverLockDialog.runWithCaregiverGuard(this) {
                            val intent = Intent(this, ContactsActivity::class.java).apply {
                                if (buffer.text.isNotBlank()) {
                                    putExtra(ContactsActivity.EXTRA_PREFILL_PHONE, buffer.text)
                                }
                            }
                            startActivity(intent)
                        }
                    },
                    SeniorOptionDialog.Option(
                        title = getString(R.string.dialer_speed_dial_menu),
                        iconRes = R.drawable.ic_call
                    ) {
                        CaregiverLockDialog.runWithCaregiverGuard(this) {
                            showSpeedDialKeysMenu()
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
