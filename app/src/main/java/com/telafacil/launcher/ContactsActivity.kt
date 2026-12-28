package com.telafacil.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.telafacil.launcher.model.FavoriteContact
import com.telafacil.launcher.utils.BatteryStatusHelper
import com.telafacil.launcher.utils.CaregiverLockDialog
import com.telafacil.launcher.utils.FavoriteContactsRepository
import com.telafacil.launcher.utils.HardwareUtils
import com.telafacil.launcher.utils.PhoneUtils
import com.telafacil.launcher.utils.SeniorOptionDialog
import com.telafacil.launcher.utils.SeniorPrefs
import com.telafacil.launcher.utils.SeniorThemePalette
import com.telafacil.launcher.utils.TouchGuard
import com.bumptech.glide.Glide
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class ContactsActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    companion object {
        const val EXTRA_PREFILL_PHONE = "extra_prefill_phone"
        private const val REQUEST_READ_CONTACTS = 100
        private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")
    }

    private lateinit var contactsRoot: LinearLayout
    private lateinit var contactsHeader: LinearLayout
    private lateinit var contactsFooter: LinearLayout
    private lateinit var contactsTitle: TextView
    private lateinit var recyclerView: RecyclerView
    private lateinit var backButton: AppCompatButton
    private lateinit var btnAddFavorite: AppCompatButton
    private lateinit var emptyText: TextView
    private lateinit var textBatteryLevel: TextView

    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    // State for manual in-app photo picker
    private var pendingPhotoPath: String? = null
    private var pendingPhotoStatusLabel: TextView? = null

    private val pickPhotoLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val savedPath = copyPhotoToInternalStorage(uri)
            if (savedPath != null) {
                pendingPhotoPath = savedPath
                pendingPhotoStatusLabel?.text = getString(R.string.favorites_photo_selected)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_contacts)

        tts = TextToSpeech(this, this)
        initViews()
        applyTheme()
        renderFavorites()

        val prefillPhone = intent.getStringExtra(EXTRA_PREFILL_PHONE)?.trim().orEmpty()
        if (prefillPhone.isNotEmpty()) {
            showManualAddDialog(prefillPhone = prefillPhone)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isTtsReady = com.telafacil.launcher.utils.SeniorTtsHelper.configureBestPortugueseVoice(this, tts)
        }
    }

    override fun onResume() {
        super.onResume()
        applyTheme()
        updateBatteryLevel()
        val fontScale = com.telafacil.launcher.utils.FontScaleHelper.relativeScale(this)
        com.telafacil.launcher.utils.FontScaleHelper.applyToViewTree(contactsHeader, fontScale)
        com.telafacil.launcher.utils.FontScaleHelper.applyToViewTree(contactsFooter, fontScale)
        com.telafacil.launcher.utils.FontScaleHelper.applyToViewTree(emptyText, fontScale)
        renderFavorites()
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    private fun speakIfEnabled(text: String) {
        if (isTtsReady && SeniorPrefs.isTtsFeedbackEnabled(this)) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "fav_${System.currentTimeMillis()}")
        }
    }

    private fun applyTheme() {
        val palette = SeniorPrefs.getPalette(this)
        SeniorThemePalette.applySystemBars(this, palette)
        contactsRoot.setBackgroundColor(palette.backgroundColor)
        contactsHeader.setBackgroundColor(palette.surfaceColor)
        contactsFooter.setBackgroundColor(palette.surfaceColor)
        contactsTitle.setTextColor(palette.primaryTextColor)
        emptyText.setTextColor(palette.primaryTextColor)
        SeniorOptionDialog.styleSecondaryButton(backButton, palette)
        SeniorOptionDialog.stylePrimaryButton(btnAddFavorite, palette)
        SeniorOptionDialog.styleSecondaryButton(findViewById<AppCompatButton>(R.id.btnOpenAgenda), palette)
    }

    private fun initViews() {
        contactsRoot = findViewById(R.id.contactsRoot)
        contactsHeader = findViewById(R.id.contactsHeader)
        contactsFooter = findViewById(R.id.contactsFooter)
        contactsTitle = findViewById(R.id.contactsTitle)
        recyclerView = findViewById(R.id.contactsRecyclerView)
        backButton = findViewById(R.id.backButton)
        btnAddFavorite = findViewById(R.id.btnAddFavorite)
        emptyText = findViewById(R.id.emptyText)
        textBatteryLevel = findViewById(R.id.textBatteryLevel)

        recyclerView.layoutManager = LinearLayoutManager(this)
        updateBatteryLevel()

        TouchGuard.attachSafeClick(backButton, this, "contacts_back") { finish() }

        TouchGuard.attachSafeClick(findViewById(R.id.btnOpenAgenda), this, "contacts_open_agenda") {
            startActivity(Intent(this, AgendaActivity::class.java))
        }

        TouchGuard.attachSafeClick(btnAddFavorite, this, "contacts_add_favorite") {
            CaregiverLockDialog.runWithCaregiverGuard(this) {
                showAddFavoriteChoiceDialog()
            }
        }
    }

    private fun updateBatteryLevel() {
        val pct = HardwareUtils.readBatteryPercentage(this)
        val charging = HardwareUtils.isBatteryCharging(this)
        textBatteryLevel.text = BatteryStatusHelper.formatSimpleLabel(pct, charging)
    }

    private fun renderFavorites() {
        val favorites = FavoriteContactsRepository.getFavorites(this)
        if (favorites.isEmpty()) {
            emptyText.visibility = View.VISIBLE
            recyclerView.visibility = View.GONE
        } else {
            emptyText.visibility = View.GONE
            recyclerView.visibility = View.VISIBLE
            val palette = SeniorPrefs.getPalette(this)
            val mode = SeniorPrefs.getFavoritesDisplayMode(this)
            val sizeTier = SeniorPrefs.getFavoritesSizeTier(this)
            if (mode == com.telafacil.launcher.utils.FavoritesDisplayMode.PHOTO_NAME_PILLS) {
                val minCellDp = when (sizeTier) {
                    com.telafacil.launcher.utils.FavoritesSizeTier.COMPACT -> 115
                    com.telafacil.launcher.utils.FavoritesSizeTier.MEDIUM -> 150
                    com.telafacil.launcher.utils.FavoritesSizeTier.LARGE -> 185
                }
                val cols = (resources.configuration.screenWidthDp / minCellDp).coerceIn(2, 4)
                recyclerView.layoutManager = androidx.recyclerview.widget.GridLayoutManager(this, cols)
                recyclerView.adapter = FavoritesPillAdapter(
                    contacts = favorites,
                    palette = palette,
                    sizeTier = sizeTier,
                    onPillClick = { contact -> requestCallWithSafetyCheck(contact) },
                    onPillLongClick = { contact -> showFavoritePillActions(contact) }
                )
            } else {
                recyclerView.layoutManager = LinearLayoutManager(this)
                recyclerView.adapter = FavoritesAdapter(
                    contacts = favorites,
                    palette = palette,
                    sizeTier = sizeTier,
                    onCallClick = { contact -> requestCallWithSafetyCheck(contact) },
                    onMessageClick = { contact -> openMessageForContact(contact) },
                    onRemoveClick = { contact ->
                        CaregiverLockDialog.runWithCaregiverGuard(this) {
                            confirmRemoveFavorite(contact)
                        }
                    }
                )
            }
        }
    }

    private fun showFavoritePillActions(contact: FavoriteContact) {
        SeniorOptionDialog.show(
            context = this,
            title = contact.name,
            subtitle = contact.phone,
            options = listOf(
                SeniorOptionDialog.Option(
                    title = getString(R.string.favorites_call_button),
                    iconRes = R.drawable.ic_call
                ) { requestCallWithSafetyCheck(contact) },
                SeniorOptionDialog.Option(
                    title = getString(R.string.favorites_message_button),
                    iconRes = R.drawable.ic_chat
                ) { openMessageForContact(contact) },
                SeniorOptionDialog.Option(
                    title = getString(R.string.favorites_remove_button),
                    iconRes = android.R.drawable.ic_delete
                ) {
                    CaregiverLockDialog.runWithCaregiverGuard(this) {
                        confirmRemoveFavorite(contact)
                    }
                }
            )
        )
    }

    private fun showAddFavoriteChoiceDialog() {
        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.favorites_add_choice_title),
            options = listOf(
                SeniorOptionDialog.Option(
                    title = getString(R.string.favorites_pick_from_phone),
                    iconRes = R.drawable.ic_contacts
                ) { openInAppPhoneContactsPicker() },
                SeniorOptionDialog.Option(
                    title = getString(R.string.favorites_enter_manually),
                    iconRes = R.drawable.ic_person_add
                ) { showManualAddDialog() }
            )
        )
    }

    private fun openInAppPhoneContactsPicker() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.READ_CONTACTS),
                REQUEST_READ_CONTACTS
            )
            return
        }

        lifecycleScope.launch(Dispatchers.IO) {
            val phoneContacts = mutableListOf<FavoriteContact>()
            try {
                val projection = arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.PHOTO_URI,
                    ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI
                )
                contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projection,
                    null,
                    null,
                    "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
                )?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    val photoIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
                    val thumbIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)

                    while (cursor.moveToNext()) {
                        val name = if (nameIdx != -1) cursor.getString(nameIdx) else null
                        val num = if (numIdx != -1) cursor.getString(numIdx) else null
                        val photo = (if (photoIdx != -1) cursor.getString(photoIdx) else null)
                            ?: (if (thumbIdx != -1) cursor.getString(thumbIdx) else null)
                        if (name.isNullOrBlank() || num.isNullOrBlank()) continue
                        if (phoneContacts.none { PhoneUtils.numbersMatch(it.phone, num) }) {
                            phoneContacts.add(FavoriteContact(name = name, phone = num, photoUri = photo))
                        }
                    }
                }
            } catch (_: Exception) {
                // Fall back gracefully to empty list -> manual entry prompt
            }

            withContext(Dispatchers.Main) {
                if (phoneContacts.isEmpty()) {
                    Toast.makeText(
                        this@ContactsActivity,
                        getString(R.string.favorites_no_phone_contacts),
                        Toast.LENGTH_LONG
                    ).show()
                    showManualAddDialog()
                    return@withContext
                }

                SeniorOptionDialog.show(
                    context = this@ContactsActivity,
                    title = getString(R.string.favorites_pick_from_phone),
                    options = phoneContacts.map { chosen ->
                        SeniorOptionDialog.Option(
                            title = chosen.name,
                            iconRes = R.drawable.ic_contacts
                        ) {
                            FavoriteContactsRepository.addOrUpdate(this@ContactsActivity, chosen)
                            speakIfEnabled("${chosen.name} adicionado aos favoritos")
                            Toast.makeText(this@ContactsActivity, getString(R.string.favorites_saved), Toast.LENGTH_SHORT).show()
                            renderFavorites()
                        }
                    }
                )
            }
        }
    }

    private fun showManualAddDialog(prefillPhone: String = "") {
        pendingPhotoPath = null
        val palette = SeniorPrefs.getPalette(this)
        val density = resources.displayMetrics.density

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val nameInput = EditText(this).apply {
            hint = getString(R.string.favorites_name_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            SeniorOptionDialog.styleEditText(this, palette)
        }
        val inputLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = (10 * density).toInt()
        }

        val phoneInput = EditText(this).apply {
            hint = getString(R.string.favorites_phone_hint)
            inputType = InputType.TYPE_CLASS_PHONE
            SeniorOptionDialog.styleEditText(this, palette)
            if (prefillPhone.isNotEmpty()) setText(prefillPhone)
        }

        val photoStatus = TextView(this).apply {
            textSize = 16f
            setTextColor(palette.secondaryTextColor)
            setPadding(0, (8 * density).toInt(), 0, 0)
            text = ""
        }
        pendingPhotoStatusLabel = photoStatus

        val btnChoosePhoto = AppCompatButton(this).apply {
            text = getString(R.string.favorites_choose_photo)
            textSize = 18f
            stateListAnimator = null
            minimumHeight = (64 * density).toInt()
            SeniorOptionDialog.styleSecondaryButton(this, palette)
            setOnClickListener {
                pickPhotoLauncher.launch("image/*")
            }
        }

        container.addView(nameInput, inputLp)
        container.addView(
            phoneInput,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (12 * density).toInt() }
        )
        container.addView(
            btnChoosePhoto,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        container.addView(photoStatus)

        var dialogRef: androidx.appcompat.app.AlertDialog? = null
        dialogRef = SeniorOptionDialog.showCustom(
            context = this,
            title = getString(R.string.favorites_add_choice_title),
            contentView = container,
            actions = listOf(
                SeniorOptionDialog.ActionButton(
                    label = getString(R.string.save_button),
                    isPrimary = true,
                    dismissOnClick = false
                ) {
                    val name = nameInput.text.toString().trim()
                    val phone = phoneInput.text.toString().trim()
                    if (name.isEmpty() || !PhoneUtils.isValidPhoneNumber(phone)) {
                        Toast.makeText(this, getString(R.string.favorites_fill_name_phone), Toast.LENGTH_LONG).show()
                        return@ActionButton
                    }
                    val favorite = FavoriteContact(
                        name = name,
                        phone = phone,
                        photoUri = pendingPhotoPath
                    )
                    FavoriteContactsRepository.addOrUpdate(this, favorite)
                    speakIfEnabled("$name adicionado aos favoritos")
                    Toast.makeText(this, getString(R.string.favorites_saved), Toast.LENGTH_SHORT).show()
                    renderFavorites()
                    dialogRef?.dismiss()
                },
                SeniorOptionDialog.ActionButton(
                    label = getString(R.string.sos_cancel)
                )
            )
        )
    }

    private fun copyPhotoToInternalStorage(sourceUri: Uri): String? {
        return try {
            val dir = File(filesDir, "fav_photos").apply { mkdirs() }
            val dest = File(dir, "fav_${System.currentTimeMillis()}.jpg")
            val inputStream = contentResolver.openInputStream(sourceUri) ?: return null
            inputStream.use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            dest.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    private fun confirmRemoveFavorite(contact: FavoriteContact) {
        SeniorOptionDialog.showConfirm(
            context = this,
            title = getString(R.string.favorites_remove_confirm_title),
            message = getString(R.string.favorites_remove_confirm_msg, contact.name),
            positiveLabel = getString(R.string.favorites_remove_button),
            isDestructive = true,
            onPositive = {
                FavoriteContactsRepository.removeById(this, contact.id)
                Toast.makeText(this, getString(R.string.favorites_removed), Toast.LENGTH_SHORT).show()
                renderFavorites()
            }
        )
    }

    private fun requestCallWithSafetyCheck(contact: FavoriteContact) {
        speakIfEnabled("Ligar para ${contact.name}")
        if (SeniorPrefs.isConfirmBeforeCall(this)) {
            SeniorOptionDialog.showConfirm(
                context = this,
                title = getString(R.string.confirm_call_title),
                message = getString(R.string.confirm_call_contact_message, contact.name, contact.phone),
                positiveLabel = getString(R.string.confirm_call_yes),
                negativeLabel = getString(R.string.confirm_call_no),
                onPositive = { makeCall(contact.phone) }
            )
        } else {
            makeCall(contact.phone)
        }
    }

    private fun makeCall(number: String) {
        try {
            val telUri = PhoneUtils.buildTelUri(number)
            val action = if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE)
                == PackageManager.PERMISSION_GRANTED
            ) {
                Intent.ACTION_CALL
            } else {
                Intent.ACTION_DIAL
            }
            startActivity(Intent(action, telUri))
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.error_call_failed), Toast.LENGTH_SHORT).show()
        }
    }

    private fun openMessageForContact(contact: FavoriteContact) {
        speakIfEnabled("Mensagem para ${contact.name}")
        val whatsAppPkg = WHATSAPP_PACKAGES.firstOrNull { pkg ->
            try {
                packageManager.getLaunchIntentForPackage(pkg) != null
            } catch (_: Exception) {
                false
            }
        }
        val digitsOnly = contact.phone.filter { it.isDigit() }
        if (whatsAppPkg != null && digitsOnly.length >= 8) {
            val waDigits = if (digitsOnly.length in 10..11) "55$digitsOnly" else digitsOnly
            try {
                val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$waDigits")).apply {
                    setPackage(whatsAppPkg)
                }
                startActivity(waIntent)
                return
            } catch (_: Exception) {
                // Fall back to built-in SMS module
            }
        }
        try {
            val smsIntent = Intent(this, SmsActivity::class.java).apply {
                putExtra(SmsActivity.EXTRA_PHONE, contact.phone)
                putExtra(SmsActivity.EXTRA_NAME, contact.name)
            }
            startActivity(smsIntent)
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.favorites_open_message_error), Toast.LENGTH_LONG).show()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_READ_CONTACTS) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                openInAppPhoneContactsPicker()
            } else {
                // Even without READ_CONTACTS permission, user can add favorites manually right here!
                showManualAddDialog()
            }
        }
    }

    inner class FavoritesAdapter(
        private val contacts: List<FavoriteContact>,
        private val palette: SeniorThemePalette,
        private val sizeTier: com.telafacil.launcher.utils.FavoritesSizeTier,
        private val onCallClick: (FavoriteContact) -> Unit,
        private val onMessageClick: (FavoriteContact) -> Unit,
        private val onRemoveClick: (FavoriteContact) -> Unit
    ) : RecyclerView.Adapter<FavoritesAdapter.ViewHolder>() {

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val card: MaterialCardView = view.findViewById(R.id.contactCard)
            val inner: LinearLayout = view.findViewById(R.id.contactCardInner)
            val photoContainer: View = view.findViewById(R.id.photoContainer)
            val nameText: TextView = view.findViewById(R.id.contactName)
            val phoneText: TextView = view.findViewById(R.id.contactPhone)
            val photoImage: ImageView = view.findViewById(R.id.contactPhoto)
            val photoPlaceholder: ImageView = view.findViewById(R.id.contactPhotoPlaceholder)
            val btnCall: AppCompatButton = view.findViewById(R.id.btnCallFavorite)
            val btnMessage: AppCompatButton = view.findViewById(R.id.btnMessageFavorite)
            val btnRemove: TextView = view.findViewById(R.id.btnRemoveFavorite)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_contact, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val contact = contacts[position]
            val ctx = holder.itemView.context
            val density = ctx.resources.displayMetrics.density

            val (photoDp, btnHeightDp, padDp, nameSp, phoneSp) = when (sizeTier) {
                com.telafacil.launcher.utils.FavoritesSizeTier.COMPACT -> listOf(64, 52, 10, 19, 15)
                com.telafacil.launcher.utils.FavoritesSizeTier.MEDIUM -> listOf(80, 60, 12, 22, 17)
                com.telafacil.launcher.utils.FavoritesSizeTier.LARGE -> listOf(100, 72, 16, 25, 19)
            }
            val padPx = (padDp * density).toInt()
            holder.inner.setPadding(padPx, padPx, padPx, padPx)
            holder.photoContainer.layoutParams = holder.photoContainer.layoutParams.apply {
                width = (photoDp * density).toInt()
                height = (photoDp * density).toInt()
            }
            val btnHeightPx = (btnHeightDp * density).toInt()
            holder.btnCall.layoutParams = holder.btnCall.layoutParams.apply { height = btnHeightPx }
            holder.btnCall.minimumHeight = btnHeightPx
            holder.btnMessage.layoutParams = holder.btnMessage.layoutParams.apply { height = btnHeightPx }
            holder.btnMessage.minimumHeight = btnHeightPx
            val effectiveScale = com.telafacil.launcher.utils.FontScaleHelper.relativeScale(ctx)
            holder.nameText.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, nameSp.toFloat() * effectiveScale)
            holder.phoneText.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, phoneSp.toFloat() * effectiveScale)

            holder.card.setCardBackgroundColor(palette.surfaceColor)
            holder.card.strokeColor = palette.borderColor
            holder.nameText.text = contact.name
            holder.nameText.setTextColor(palette.primaryTextColor)
            holder.phoneText.text = contact.phone
            holder.phoneText.setTextColor(palette.secondaryTextColor)
            holder.photoPlaceholder.imageTintList = android.content.res.ColorStateList.valueOf(palette.accentButtonBg)

            SeniorOptionDialog.stylePrimaryButton(holder.btnCall, palette)
            SeniorOptionDialog.styleSecondaryButton(holder.btnMessage, palette)

            if (!contact.photoUri.isNullOrBlank()) {
                holder.photoImage.visibility = View.VISIBLE
                holder.photoPlaceholder.visibility = View.GONE
                Glide.with(ctx)
                    .load(contact.photoUri)
                    .circleCrop()
                    .placeholder(R.drawable.ic_person)
                    .error(R.drawable.ic_person)
                    .into(holder.photoImage)
            } else {
                Glide.with(ctx).clear(holder.photoImage)
                holder.photoImage.visibility = View.GONE
                holder.photoPlaceholder.visibility = View.VISIBLE
            }

            holder.btnCall.contentDescription = "${getString(R.string.favorites_call_button)} ${contact.name}"
            holder.btnMessage.contentDescription = "${getString(R.string.favorites_message_button)} ${contact.name}"

            TouchGuard.attachSafeClick(holder.btnCall, ctx, "fav_call_${contact.id}") {
                onCallClick(contact)
            }
            TouchGuard.attachSafeClick(holder.btnMessage, ctx, "fav_msg_${contact.id}") {
                onMessageClick(contact)
            }
            TouchGuard.attachSafeClick(holder.btnRemove, ctx, "fav_del_${contact.id}") {
                onRemoveClick(contact)
            }
        }

        override fun getItemCount() = contacts.size
    }

    inner class FavoritesPillAdapter(
        private val contacts: List<FavoriteContact>,
        private val palette: SeniorThemePalette,
        private val sizeTier: com.telafacil.launcher.utils.FavoritesSizeTier,
        private val onPillClick: (FavoriteContact) -> Unit,
        private val onPillLongClick: (FavoriteContact) -> Unit
    ) : RecyclerView.Adapter<FavoritesPillAdapter.PillViewHolder>() {

        inner class PillViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val card: MaterialCardView = view.findViewById(R.id.pillCard)
            val photo: ImageView = view.findViewById(R.id.pillPhoto)
            val placeholder: ImageView = view.findViewById(R.id.pillPhotoPlaceholder)
            val name: TextView = view.findViewById(R.id.pillName)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PillViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_favorite_pill, parent, false)
            return PillViewHolder(view)
        }

        override fun onBindViewHolder(holder: PillViewHolder, position: Int) {
            val contact = contacts[position]
            val ctx = holder.itemView.context
            val density = ctx.resources.displayMetrics.density
            val (photoDp, nameSp) = when (sizeTier) {
                com.telafacil.launcher.utils.FavoritesSizeTier.COMPACT -> 60 to 15f
                com.telafacil.launcher.utils.FavoritesSizeTier.MEDIUM -> 76 to 18f
                com.telafacil.launcher.utils.FavoritesSizeTier.LARGE -> 96 to 20f
            }
            (holder.photo.parent as? View)?.let { frame ->
                frame.layoutParams = frame.layoutParams.apply {
                    width = (photoDp * density).toInt()
                    height = (photoDp * density).toInt()
                }
            }
            val effectiveScale = com.telafacil.launcher.utils.FontScaleHelper.relativeScale(ctx)
            holder.name.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, nameSp * effectiveScale)

            holder.card.setCardBackgroundColor(palette.surfaceColor)
            holder.card.strokeColor = palette.borderColor
            holder.name.text = contact.name
            holder.name.setTextColor(palette.primaryTextColor)
            holder.card.contentDescription = contact.name

            if (!contact.photoUri.isNullOrBlank()) {
                holder.photo.visibility = View.VISIBLE
                holder.placeholder.visibility = View.GONE
                Glide.with(ctx)
                    .load(contact.photoUri)
                    .circleCrop()
                    .placeholder(R.drawable.ic_person)
                    .error(R.drawable.ic_person)
                    .into(holder.photo)
            } else {
                Glide.with(ctx).clear(holder.photo)
                holder.photo.visibility = View.GONE
                holder.placeholder.visibility = View.VISIBLE
                holder.placeholder.imageTintList = android.content.res.ColorStateList.valueOf(palette.accentButtonBg)
            }

            TouchGuard.attachSafeClick(holder.card, ctx, "fav_pill_${contact.id}") {
                onPillClick(contact)
            }
            holder.card.setOnLongClickListener {
                onPillLongClick(contact)
                true
            }
        }

        override fun getItemCount() = contacts.size
    }
}
