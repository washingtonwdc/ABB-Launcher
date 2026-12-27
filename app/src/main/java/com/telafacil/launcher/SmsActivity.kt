package com.telafacil.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.os.Bundle
import android.provider.Telephony
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.telafacil.launcher.utils.FavoriteContactsRepository
import com.telafacil.launcher.utils.PhoneUtils
import com.telafacil.launcher.utils.SeniorOptionDialog
import com.telafacil.launcher.utils.SeniorPrefs
import com.telafacil.launcher.utils.SeniorThemePalette
import com.telafacil.launcher.utils.TouchGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SmsActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_PHONE = "extra_sms_phone"
        const val EXTRA_NAME = "extra_sms_name"
        private const val MAX_MESSAGES = 60
    }

    data class SmsEntry(
        val id: String,
        val address: String,
        val displayName: String,
        val body: String,
        val timestampMs: Long,
        val isSent: Boolean
    )

    private lateinit var smsRoot: LinearLayout
    private lateinit var smsHeader: LinearLayout
    private lateinit var smsTitle: TextView
    private lateinit var backButton: AppCompatButton
    private lateinit var newMessageButton: AppCompatButton
    private lateinit var smsPermissionCard: MaterialCardView
    private lateinit var smsPermissionHint: TextView
    private lateinit var btnGrantSmsPermission: AppCompatButton
    private lateinit var smsRecyclerView: RecyclerView
    private lateinit var emptyMessagesText: TextView

    private val messages = mutableListOf<SmsEntry>()
    private lateinit var smsAdapter: SmsAdapter

    private val smsPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        refreshPermissionAndMessages()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sms)

        smsRoot = findViewById(R.id.smsRoot)
        smsHeader = findViewById(R.id.smsHeader)
        smsTitle = findViewById(R.id.smsTitle)
        backButton = findViewById(R.id.backButton)
        newMessageButton = findViewById(R.id.newMessageButton)
        smsPermissionCard = findViewById(R.id.smsPermissionCard)
        smsPermissionHint = findViewById(R.id.smsPermissionHint)
        btnGrantSmsPermission = findViewById(R.id.btnGrantSmsPermission)
        smsRecyclerView = findViewById(R.id.smsRecyclerView)
        emptyMessagesText = findViewById(R.id.emptyMessagesText)

        smsAdapter = SmsAdapter(messages) { entry ->
            openComposeDialog(
                prefillName = entry.displayName,
                prefillPhone = entry.address
            )
        }
        smsRecyclerView.layoutManager = LinearLayoutManager(this)
        smsRecyclerView.adapter = smsAdapter

        TouchGuard.attachSafeClick(backButton, this, "sms_back") { finish() }
        TouchGuard.attachSafeClick(newMessageButton, this, "sms_new") {
            openComposeDialog(prefillName = null, prefillPhone = null)
        }
        TouchGuard.attachSafeClick(btnGrantSmsPermission, this, "sms_grant_perm") {
            requestSmsPermissions()
        }

        applyTheme()
        refreshPermissionAndMessages()

        val extraPhone = intent?.getStringExtra(EXTRA_PHONE)?.trim().orEmpty()
        if (extraPhone.isNotEmpty()) {
            val extraName = intent?.getStringExtra(EXTRA_NAME)?.trim()?.takeIf { it.isNotEmpty() }
            openComposeDialog(prefillName = extraName, prefillPhone = extraPhone)
        }
    }

    override fun onResume() {
        super.onResume()
        applyTheme()
        refreshPermissionAndMessages()
        com.telafacil.launcher.utils.FontScaleHelper.applyToActivity(this)
    }

    private fun hasReadSmsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestSmsPermissions() {
        val needed = listOf(Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS).filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isNotEmpty()) {
            smsPermissionsLauncher.launch(needed.toTypedArray())
        } else {
            refreshPermissionAndMessages()
        }
    }

    private fun applyTheme() {
        val palette = SeniorPrefs.getPalette(this)
        SeniorThemePalette.applySystemBars(this, palette)
        smsRoot.setBackgroundColor(palette.backgroundColor)
        smsHeader.setBackgroundColor(palette.surfaceColor)
        smsTitle.setTextColor(palette.primaryTextColor)
        smsPermissionCard.setCardBackgroundColor(palette.surfaceColor)
        smsPermissionCard.strokeColor = palette.borderColor
        smsPermissionHint.setTextColor(palette.primaryTextColor)
        emptyMessagesText.setTextColor(palette.secondaryTextColor)
        SeniorOptionDialog.styleSecondaryButton(backButton, palette)
        SeniorOptionDialog.stylePrimaryButton(newMessageButton, palette)
        SeniorOptionDialog.stylePrimaryButton(btnGrantSmsPermission, palette)
        smsAdapter.notifyDataSetChanged()
    }

    private fun refreshPermissionAndMessages() {
        val canRead = hasReadSmsPermission()
        smsPermissionCard.visibility = if (canRead) View.GONE else View.VISIBLE

        if (!canRead) {
            smsRecyclerView.visibility = View.GONE
            emptyMessagesText.visibility = View.VISIBLE
            emptyMessagesText.text = getString(R.string.sms_permission_hint)
            return
        }

        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) { querySmsMessages() }
            if (isFinishing || isDestroyed) return@launch
            messages.clear()
            messages.addAll(loaded)
            smsAdapter.notifyDataSetChanged()
            if (messages.isEmpty()) {
                smsRecyclerView.visibility = View.GONE
                emptyMessagesText.visibility = View.VISIBLE
                emptyMessagesText.text = getString(R.string.sms_empty_inbox)
            } else {
                smsRecyclerView.visibility = View.VISIBLE
                emptyMessagesText.visibility = View.GONE
            }
        }
    }

    private fun querySmsMessages(): List<SmsEntry> {
        val contactNames = FavoriteContactsRepository.getAllContactsIncludingFavorites(this)
        val result = mutableListOf<SmsEntry>()
        try {
            val uri = Telephony.Sms.CONTENT_URI
            val projection = arrayOf(
                Telephony.Sms._ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE,
                Telephony.Sms.TYPE
            )
            contentResolver.query(
                uri,
                projection,
                null,
                null,
                "${Telephony.Sms.DATE} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(Telephony.Sms._ID)
                val addrIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
                val typeIdx = cursor.getColumnIndex(Telephony.Sms.TYPE)

                while (cursor.moveToNext() && result.size < MAX_MESSAGES) {
                    val id = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else result.size.toString()
                    val address = if (addrIdx >= 0) cursor.getString(addrIdx)?.trim().orEmpty() else ""
                    val body = if (bodyIdx >= 0) cursor.getString(bodyIdx)?.trim().orEmpty() else ""
                    val dateMs = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                    val type = if (typeIdx >= 0) cursor.getInt(typeIdx) else Telephony.Sms.MESSAGE_TYPE_INBOX
                    if (address.isEmpty() && body.isEmpty()) continue

                    val matchedContact = contactNames.firstOrNull {
                        PhoneUtils.numbersMatch(it.phone, address)
                    }
                    result.add(
                        SmsEntry(
                            id = id,
                            address = address,
                            displayName = matchedContact?.name ?: address.ifEmpty { getString(R.string.unknown_contact) },
                            body = body,
                            timestampMs = dateMs,
                            isSent = type == Telephony.Sms.MESSAGE_TYPE_SENT
                        )
                    )
                }
            }
        } catch (_: Exception) {
            // Return whatever was collected
        }
        return result
    }

    private fun openComposeDialog(prefillName: String?, prefillPhone: String?) {
        if (!PhoneUtils.hasSendSmsPermission(this)) {
            requestSmsPermissions()
        }

        val palette = SeniorPrefs.getPalette(this)
        val density = resources.displayMetrics.density
        val pad = (8 * density).toInt()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val pickContactBtn = AppCompatButton(this).apply {
            text = getString(R.string.sms_pick_contact_btn)
            isAllCaps = false
            textSize = 18f
            minHeight = (56 * density).toInt()
            SeniorOptionDialog.styleSecondaryButton(this, palette)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (10 * density).toInt() }
        }
        container.addView(pickContactBtn)

        val phoneInput = EditText(this).apply {
            hint = getString(R.string.call_filter_number_hint)
            inputType = InputType.TYPE_CLASS_PHONE
            setText(prefillPhone.orEmpty())
            SeniorOptionDialog.styleEditText(this, palette)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (10 * density).toInt() }
        }
        container.addView(phoneInput)

        val bodyInput = EditText(this).apply {
            hint = getString(R.string.sms_message_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 3
            maxLines = 5
            SeniorOptionDialog.styleEditText(this, palette)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (10 * density).toInt() }
        }
        container.addView(bodyInput)

        val quickRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            com.telafacil.launcher.utils.PillLayoutHelper.configurePillRow(this)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        listOf(
            getString(R.string.sms_quick_ok),
            getString(R.string.sms_quick_call_me),
            getString(R.string.sms_quick_help)
        ).forEachIndexed { idx, quickText ->
            val chip = com.telafacil.launcher.utils.PillLayoutHelper.createStandardPillButton(
                context = this,
                label = quickText,
                backgroundColor = palette.surfaceColor,
                textColor = palette.primaryTextColor,
                heightDp = com.telafacil.launcher.utils.PillLayoutHelper.STANDARD_PILL_HEIGHT_DP,
                textSp = 13.5f,
                maxLines = 2,
                paddingHorizontalDp = 6,
                marginEndDp = 0,
                weight = 1f
            ).apply {
                SeniorOptionDialog.styleSecondaryButton(this, palette)
                (layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                    if (idx > 0) lp.marginStart = (6 * density).toInt()
                    layoutParams = lp
                }
                setOnClickListener {
                    bodyInput.setText(quickText)
                    bodyInput.setSelection(quickText.length)
                }
            }
            quickRow.addView(chip)
        }
        container.addView(quickRow)

        pickContactBtn.setOnClickListener {
            showPickContactForSms { chosenPhone ->
                phoneInput.setText(chosenPhone)
            }
        }

        val title = if (!prefillName.isNullOrBlank()) {
            getString(R.string.sms_reply_title, prefillName)
        } else {
            getString(R.string.sms_compose_title)
        }

        var dialogRef: androidx.appcompat.app.AlertDialog? = null
        dialogRef = SeniorOptionDialog.showCustom(
            context = this,
            title = title,
            contentView = container,
            actions = listOf(
                SeniorOptionDialog.ActionButton(
                    label = getString(R.string.sms_send_button),
                    isPrimary = true,
                    dismissOnClick = false
                ) {
                    val number = phoneInput.text?.toString()?.trim().orEmpty()
                    val body = bodyInput.text?.toString()?.trim().orEmpty()
                    if (!PhoneUtils.isValidPhoneNumber(number)) {
                        Toast.makeText(this, getString(R.string.dialer_invalid_number), Toast.LENGTH_SHORT).show()
                        return@ActionButton
                    }
                    if (body.isEmpty()) {
                        Toast.makeText(this, getString(R.string.sms_empty_body_error), Toast.LENGTH_SHORT).show()
                        return@ActionButton
                    }
                    val ok = PhoneUtils.sendSms(this, number, body)
                    if (ok) {
                        Toast.makeText(this, getString(R.string.sms_sent_success), Toast.LENGTH_SHORT).show()
                        dialogRef?.dismiss()
                        smsRoot.postDelayed({ refreshPermissionAndMessages() }, 600L)
                    } else {
                        Toast.makeText(this, getString(R.string.sms_sent_failed), Toast.LENGTH_SHORT).show()
                    }
                },
                SeniorOptionDialog.ActionButton(label = getString(R.string.sos_cancel))
            )
        )
    }

    private fun showPickContactForSms(onPicked: (String) -> Unit) {
        val loading = SeniorOptionDialog.showLoading(
            context = this,
            title = getString(R.string.sms_pick_contact_btn),
            message = getString(R.string.shortcut_loading_apps)
        )
        lifecycleScope.launch {
            val allContacts = withContext(Dispatchers.IO) {
                FavoriteContactsRepository.getAllContactsIncludingFavorites(this@SmsActivity)
            }
            if (isFinishing || isDestroyed) return@launch
            if (loading.isShowing) loading.dismiss()
            if (allContacts.isEmpty()) {
                Toast.makeText(this@SmsActivity, getString(R.string.call_filter_no_contacts), Toast.LENGTH_SHORT).show()
                return@launch
            }
            SeniorOptionDialog.showSearchableOptions(
                context = this@SmsActivity,
                title = getString(R.string.sms_pick_contact_btn),
                subtitle = getString(R.string.shortcut_pick_contact_subtitle),
                searchHint = getString(R.string.call_filter_search_contact_hint),
                options = allContacts.map { contact ->
                    SeniorOptionDialog.Option(
                        title = contact.name,
                        subtitle = contact.phone,
                        iconRes = R.drawable.ic_contacts
                    ) {
                        onPicked(contact.phone)
                    }
                }
            )
        }
    }

    inner class SmsAdapter(
        private val items: List<SmsEntry>,
        private val onClick: (SmsEntry) -> Unit
    ) : RecyclerView.Adapter<SmsAdapter.ViewHolder>() {

        private val dateFormat = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val card: MaterialCardView = view.findViewById(R.id.smsItemCard)
            val direction: TextView = view.findViewById(R.id.smsItemDirection)
            val sender: TextView = view.findViewById(R.id.smsItemSender)
            val date: TextView = view.findViewById(R.id.smsItemDate)
            val body: TextView = view.findViewById(R.id.smsItemBody)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_sms_message, parent, false)
            return ViewHolder(v)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            val palette = SeniorPrefs.getPalette(this@SmsActivity)
            holder.card.setCardBackgroundColor(palette.surfaceColor)
            holder.card.strokeColor = palette.borderColor
            holder.sender.text = item.displayName
            holder.sender.setTextColor(palette.primaryTextColor)
            holder.date.text = if (item.timestampMs > 0L) dateFormat.format(Date(item.timestampMs)) else ""
            holder.date.setTextColor(palette.secondaryTextColor)
            holder.body.text = item.body
            holder.body.setTextColor(palette.primaryTextColor)

            if (item.isSent) {
                holder.direction.text = getString(R.string.sms_sent_badge)
                holder.direction.backgroundTintList = ColorStateList.valueOf(palette.borderColor)
                holder.direction.setTextColor(palette.primaryTextColor)
            } else {
                holder.direction.text = getString(R.string.sms_received_badge)
                holder.direction.backgroundTintList = ColorStateList.valueOf(palette.accentButtonBg)
                holder.direction.setTextColor(palette.accentButtonText)
            }

            TouchGuard.attachSafeClick(holder.card, this@SmsActivity, "sms_item_${item.id}") {
                onClick(item)
            }
        }
    }
}
