package com.telafacil.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.ContactsContract
import android.speech.tts.TextToSpeech
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.telafacil.launcher.model.FavoriteContact
import com.telafacil.launcher.utils.BatteryStatusHelper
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
import java.text.Normalizer
import java.util.Locale

/**
 * Agenda própria do Tela Fácil: todos os contatos do aparelho (READ_CONTACTS),
 * na mesma identidade visual dos Favoritos — lista grande e legível, busca
 * simples por nome/número, foto ou inicial do contato e tocar para ligar.
 * Não abre o app de contatos do Android.
 */
class AgendaActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    companion object {
        private const val REQUEST_READ_CONTACTS = 200
    }

    private lateinit var agendaRoot: LinearLayout
    private lateinit var agendaHeader: LinearLayout
    private lateinit var agendaTitle: TextView
    private lateinit var searchInput: EditText
    private lateinit var recyclerView: RecyclerView
    private lateinit var emptyText: TextView
    private lateinit var batteryLevel: TextView

    private var allContacts: List<FavoriteContact> = emptyList()
    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_agenda)

        tts = TextToSpeech(this, this)
        agendaRoot = findViewById(R.id.agendaRoot)
        agendaHeader = findViewById(R.id.agendaHeader)
        agendaTitle = findViewById(R.id.agendaTitle)
        searchInput = findViewById(R.id.agendaSearch)
        recyclerView = findViewById(R.id.agendaRecyclerView)
        emptyText = findViewById(R.id.agendaEmptyText)
        batteryLevel = findViewById(R.id.agendaBatteryLevel)
        recyclerView.layoutManager = LinearLayoutManager(this)

        TouchGuard.attachSafeClick(findViewById(R.id.agendaBackButton), this, "agenda_back") {
            finish()
        }
        searchInput.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = renderFiltered(s?.toString().orEmpty())
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
        })

        applyTheme()
        updateBatteryLevel()
        loadContactsOrRequestPermission()
    }

    override fun onResume() {
        super.onResume()
        applyTheme()
        updateBatteryLevel()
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

    private fun speakIfEnabled(text: String) {
        if (isTtsReady && SeniorPrefs.isTtsFeedbackEnabled(this)) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "agenda_${System.currentTimeMillis()}")
        }
    }

    private fun applyTheme() {
        val palette = SeniorPrefs.getPalette(this)
        SeniorThemePalette.applySystemBars(this, palette)
        agendaRoot.setBackgroundColor(palette.backgroundColor)
        agendaHeader.setBackgroundColor(palette.surfaceColor)
        agendaTitle.setTextColor(palette.primaryTextColor)
        emptyText.setTextColor(palette.primaryTextColor)
        SeniorOptionDialog.styleSecondaryButton(findViewById<AppCompatButton>(R.id.agendaBackButton), palette)
        searchInput.background = SeniorOptionDialog.roundedBoxDrawable(
            context = this,
            fillColor = palette.backgroundColor,
            strokeColor = palette.borderColor,
            cornerDp = 18,
            strokeDp = 2
        )
        searchInput.setTextColor(palette.primaryTextColor)
        searchInput.setHintTextColor(palette.secondaryTextColor)
        renderFiltered(searchInput.text?.toString().orEmpty())
    }

    private fun updateBatteryLevel() {
        val pct = HardwareUtils.readBatteryPercentage(this)
        val charging = HardwareUtils.isBatteryCharging(this)
        batteryLevel.text = BatteryStatusHelper.formatSimpleLabel(pct, charging)
    }

    private fun loadContactsOrRequestPermission() {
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
        loadContacts()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_READ_CONTACTS) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                loadContacts()
            } else {
                emptyText.text = getString(R.string.agenda_permission_needed)
                emptyText.visibility = View.VISIBLE
                recyclerView.visibility = View.GONE
            }
        }
    }

    private fun loadContacts() {
        lifecycleScope.launch(Dispatchers.IO) {
            val contacts = mutableListOf<FavoriteContact>()
            val seenNumbers = mutableSetOf<String>()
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
                        if (name.isNullOrBlank() || num.isNullOrBlank()) continue
                        val key = PhoneUtils.normalizeForComparison(num)
                        if (key.isEmpty() || !seenNumbers.add(key)) continue
                        val photo = (if (photoIdx != -1) cursor.getString(photoIdx) else null)
                            ?: (if (thumbIdx != -1) cursor.getString(thumbIdx) else null)
                        contacts.add(FavoriteContact(name = name, phone = num, photoUri = photo))
                    }
                }
            } catch (_: Exception) {
                // Lista vazia -> mensagem amigável abaixo
            }
            withContext(Dispatchers.Main) {
                allContacts = contacts
                renderFiltered(searchInput.text?.toString().orEmpty())
            }
        }
    }

    private fun normalizeForSearch(text: String): String =
        Normalizer.normalize(text.lowercase(Locale.getDefault()), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")

    private fun renderFiltered(query: String) {
        val q = normalizeForSearch(query.trim())
        val digitsQuery = query.filter { it.isDigit() }
        val filtered = if (q.isEmpty()) {
            allContacts
        } else {
            allContacts.filter { contact ->
                normalizeForSearch(contact.name).contains(q) ||
                    (digitsQuery.isNotEmpty() && contact.phone.filter { it.isDigit() }.contains(digitsQuery))
            }
        }
        if (filtered.isEmpty()) {
            emptyText.text = getString(
                if (allContacts.isEmpty()) R.string.agenda_empty else R.string.agenda_no_results
            )
            emptyText.visibility = View.VISIBLE
            recyclerView.visibility = View.GONE
        } else {
            emptyText.visibility = View.GONE
            recyclerView.visibility = View.VISIBLE
            recyclerView.adapter = AgendaAdapter(filtered, SeniorPrefs.getPalette(this)) { contact ->
                requestCallWithSafetyCheck(contact)
            }
        }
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
            val action = if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE)
                == PackageManager.PERMISSION_GRANTED
            ) {
                Intent.ACTION_CALL
            } else {
                Intent.ACTION_DIAL
            }
            startActivity(Intent(action, PhoneUtils.buildTelUri(number)))
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.error_call_failed), Toast.LENGTH_SHORT).show()
        }
    }

    private inner class AgendaAdapter(
        private val contacts: List<FavoriteContact>,
        private val palette: SeniorThemePalette,
        private val onCallClick: (FavoriteContact) -> Unit
    ) : RecyclerView.Adapter<AgendaAdapter.ViewHolder>() {

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val card: MaterialCardView = view.findViewById(R.id.agendaContactCard)
            val photo: ImageView = view.findViewById(R.id.agendaContactPhoto)
            val initial: TextView = view.findViewById(R.id.agendaContactInitial)
            val name: TextView = view.findViewById(R.id.agendaContactName)
            val phone: TextView = view.findViewById(R.id.agendaContactPhone)
            val callButton: AppCompatButton = view.findViewById(R.id.btnCallAgendaContact)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_agenda_contact, parent, false)
            return ViewHolder(view)
        }

        override fun getItemCount(): Int = contacts.size

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val contact = contacts[position]
            holder.card.setCardBackgroundColor(palette.surfaceColor)
            holder.card.strokeColor = palette.borderColor
            holder.name.text = contact.name
            holder.name.setTextColor(palette.primaryTextColor)
            holder.phone.text = contact.phone
            holder.phone.setTextColor(palette.secondaryTextColor)
            holder.initial.text = contact.name.trim().firstOrNull()?.uppercase() ?: "?"
            holder.initial.setTextColor(palette.primaryTextColor)
            SeniorOptionDialog.stylePrimaryButton(holder.callButton, palette)
            if (!contact.photoUri.isNullOrBlank()) {
                holder.photo.visibility = View.VISIBLE
                holder.initial.visibility = View.GONE
                Glide.with(holder.itemView.context)
                    .load(contact.photoUri)
                    .circleCrop()
                    .into(holder.photo)
            } else {
                Glide.with(holder.itemView.context).clear(holder.photo)
                holder.photo.visibility = View.GONE
                holder.initial.visibility = View.VISIBLE
            }
            TouchGuard.attachSafeClick(holder.callButton, this@AgendaActivity, "agenda_call_${contact.id}") {
                onCallClick(contact)
            }
            TouchGuard.attachSafeClick(holder.itemView, this@AgendaActivity, "agenda_row_${contact.id}") {
                onCallClick(contact)
            }
        }
    }
}
