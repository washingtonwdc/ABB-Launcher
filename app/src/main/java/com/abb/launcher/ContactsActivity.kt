package com.abb.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.ContactsContract
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.abb.launcher.utils.HardwareUtils
import com.abb.launcher.utils.PhoneUtils
import com.bumptech.glide.Glide
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class ContactsActivity : AppCompatActivity() {

    companion object {
        private const val REQUEST_READ_CONTACTS = 100
    }

    private lateinit var recyclerView: RecyclerView
    private lateinit var backButton: ImageView
    private lateinit var emptyText: TextView
    private lateinit var textBatteryLevel: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_contacts)

        initViews()
        setupBottomNavigation()
        loadContacts()
    }

    override fun onResume() {
        super.onResume()
        updateBatteryLevel()
    }

    private fun initViews() {
        recyclerView = findViewById(R.id.contactsRecyclerView)
        backButton = findViewById(R.id.backButton)
        emptyText = findViewById(R.id.emptyText)
        textBatteryLevel = findViewById(R.id.textBatteryLevel)

        recyclerView.layoutManager = GridLayoutManager(this, 2)
        updateBatteryLevel()

        backButton.setOnClickListener { finish() }

        emptyText.setOnClickListener {
            openSystemContacts()
        }
    }

    private fun setupBottomNavigation() {
        findViewById<View>(R.id.navContactsHome).setOnClickListener {
            finish()
        }
        findViewById<View>(R.id.navContactsFavorites).setOnClickListener {
            recyclerView.smoothScrollToPosition(0)
        }
        findViewById<View>(R.id.navContactsSystem).setOnClickListener {
            openSystemContacts()
        }
        findViewById<View>(R.id.navContactsSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    private fun openSystemContacts() {
        try {
            val intent = Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI)
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.error_open_contacts), Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateBatteryLevel() {
        val pct = HardwareUtils.readBatteryPercentage(this)
        textBatteryLevel.text = pct?.let { "$it%" } ?: "--%"
    }

    private fun loadContacts() {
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
            val contacts = mutableListOf<Contact>()

            try {
                val projection = arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI
                )

                contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projection,
                    "${ContactsContract.CommonDataKinds.Phone.STARRED} = 1",
                    null,
                    "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
                )?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numberIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    val photoIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)

                    while (cursor.moveToNext()) {
                        val name = if (nameIdx != -1) cursor.getString(nameIdx) else null
                        val number = if (numberIdx != -1) cursor.getString(numberIdx) else null
                        val photoUri = if (photoIdx != -1) cursor.getString(photoIdx) else null

                        if (name.isNullOrBlank() || number.isNullOrBlank()) continue

                        if (contacts.none { PhoneUtils.numbersMatch(it.number, number) }) {
                            contacts.add(Contact(name, number, photoUri))
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            withContext(Dispatchers.Main) {
                if (contacts.isEmpty()) {
                    emptyText.text = getString(R.string.msg_add_favorites)
                    emptyText.visibility = View.VISIBLE
                    recyclerView.visibility = View.GONE
                } else {
                    emptyText.visibility = View.GONE
                    recyclerView.visibility = View.VISIBLE
                    recyclerView.adapter = ContactsAdapter(contacts) { contact ->
                        makeCall(contact.number)
                    }
                }
            }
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

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_READ_CONTACTS && grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            loadContacts()
        } else {
            emptyText.text = getString(R.string.permission_contacts)
            emptyText.visibility = View.VISIBLE
            recyclerView.visibility = View.GONE
            Toast.makeText(this, getString(R.string.permission_contacts), Toast.LENGTH_LONG).show()
        }
    }

    data class Contact(
        val name: String,
        val number: String,
        val photoThumbnailUri: String?
    )

    inner class ContactsAdapter(
        private val contacts: List<Contact>,
        private val onClick: (Contact) -> Unit
    ) : RecyclerView.Adapter<ContactsAdapter.ViewHolder>() {

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val card: MaterialCardView = view.findViewById(R.id.contactCard)
            val nameText: TextView = view.findViewById(R.id.contactName)
            val photoImage: ImageView = view.findViewById(R.id.contactPhoto)
            val photoPlaceholder: ImageView = view.findViewById(R.id.contactPhotoPlaceholder)
            val callButtonContainer: View = view.findViewById(R.id.callButtonContainer)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_contact, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val contact = contacts[position]
            holder.nameText.text = contact.name.uppercase(Locale.getDefault())

            if (!contact.photoThumbnailUri.isNullOrBlank()) {
                holder.photoImage.visibility = View.VISIBLE
                holder.photoPlaceholder.visibility = View.GONE
                Glide.with(holder.itemView.context)
                    .load(contact.photoThumbnailUri)
                    .circleCrop()
                    .into(holder.photoImage)
            } else {
                Glide.with(holder.itemView.context).clear(holder.photoImage)
                holder.photoImage.visibility = View.GONE
                holder.photoPlaceholder.visibility = View.VISIBLE
            }

            val borderColors = listOf(
                R.color.primary_blue_dark, R.color.pink_600, R.color.success_green_dark, R.color.orange_600
            )
            val colorIndex = (contact.name.hashCode() and 0x7fffffff) % borderColors.size
            holder.card.strokeColor = ContextCompat.getColor(holder.itemView.context, borderColors[colorIndex])

            holder.card.contentDescription = "${getString(R.string.call_contact)}: ${contact.name}"
            holder.card.setOnClickListener { onClick(contact) }
            holder.callButtonContainer.setOnClickListener { onClick(contact) }
        }

        override fun getItemCount() = contacts.size
    }
}
