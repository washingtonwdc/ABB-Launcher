package com.abb.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.card.MaterialCardView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.*

class ContactsActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var backButton: ImageView
    private lateinit var emptyText: TextView
    private lateinit var textBatteryLevel: TextView
    private val scope = CoroutineScope(Dispatchers.Main + Job())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_contacts)

        initViews()
        loadContacts()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    private fun initViews() {
        recyclerView = findViewById(R.id.contactsRecyclerView)
        backButton = findViewById(R.id.backButton)
        emptyText = findViewById(R.id.emptyText)
        textBatteryLevel = findViewById(R.id.textBatteryLevel)

        recyclerView.layoutManager = GridLayoutManager(this, 2)
        
        updateBatteryLevel()

        backButton.setOnClickListener {
            finish()
        }
        
        // Se clicar no texto de vazio, abre contatos para adicionar
        emptyText.setOnClickListener {
            try {
                val intent = Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI)
                startActivity(intent)
            } catch (e: Exception) {
                Toast.makeText(this, getString(R.string.error_open_contacts), Toast.LENGTH_SHORT).show()
            }
        }
    }
    
    private fun updateBatteryLevel() {
        try {
            val batteryIntent = registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
            val level = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1) ?: -1
            val batteryPct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
            textBatteryLevel.text = "$batteryPct%"
        } catch (e: Exception) {
            textBatteryLevel.text = "--%"
        }
    }

    private fun loadContacts() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) 
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.READ_CONTACTS),
                100
            )
            return
        }

        scope.launch(Dispatchers.IO) {
            val contacts = mutableListOf<Contact>()
            
            try {
                val cursor: Cursor? = contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER,
                        ContactsContract.CommonDataKinds.Phone.STARRED
                    ),
                    "${ContactsContract.CommonDataKinds.Phone.STARRED} = 1", // Apenas favoritos
                    null,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
                )

                cursor?.use {
                    val nameIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numberIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)

                    while (it.moveToNext()) {
                        val name = it.getString(nameIndex) ?: continue
                        val number = it.getString(numberIndex) ?: continue
                        
                        // Evita duplicatas
                        if (contacts.none { c -> c.number.replace(" ", "") == number.replace(" ", "") }) {
                            contacts.add(Contact(name, number))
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
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) 
                == PackageManager.PERMISSION_GRANTED) {
                val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$number"))
                startActivity(intent)
            } else {
                // Abre o discador se não tem permissão
                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))
                startActivity(intent)
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Não foi possível iniciar a ligação", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.isNotEmpty() 
            && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            loadContacts()
        } else {
            Toast.makeText(this, getString(R.string.permission_contacts), Toast.LENGTH_LONG).show()
        }
    }

    data class Contact(
        val name: String,
        val number: String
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
            val callIcon: ImageView = view.findViewById(R.id.callIcon)
            val callButtonContainer: View = view.findViewById(R.id.callButtonContainer)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_contact, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val contact = contacts[position]
            holder.nameText.text = contact.name.uppercase()
            
            // Carregar foto do contato
            loadContactPhoto(holder, contact.number)
            
            // Cores de borda baseadas no nome
            val borderColors = listOf(
                R.color.primary_blue, R.color.pink_600, R.color.success_green, R.color.orange_500
            )
            val colorIndex = (contact.name.hashCode() and 0x7fffffff) % borderColors.size
            holder.card.strokeColor = ContextCompat.getColor(holder.itemView.context, borderColors[colorIndex])
            
            holder.card.setOnClickListener { onClick(contact) }
            holder.callButtonContainer.setOnClickListener { onClick(contact) }
        }
        
        private fun loadContactPhoto(holder: ViewHolder, phoneNumber: String) {
            scope.launch(Dispatchers.IO) {
                try {
                    val uri = Uri.withAppendedPath(
                        ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                        Uri.encode(phoneNumber)
                    )
                    val cursor = holder.itemView.context.contentResolver.query(
                        uri,
                        arrayOf(ContactsContract.PhoneLookup._ID),
                        null,
                        null,
                        null
                    )
                    
                    var contactId: Long? = null
                    cursor?.use {
                        if (it.moveToFirst()) {
                            contactId = it.getLong(0)
                        }
                    }
                    
                    if (contactId != null) {
                        val photoUri = Uri.withAppendedPath(
                            ContactsContract.Contacts.CONTENT_URI,
                            "$contactId"
                        )
                        val photoStream = ContactsContract.Contacts.openContactPhotoInputStream(
                            holder.itemView.context.contentResolver,
                            photoUri
                        )
                        
                        photoStream?.use {
                            val bitmap = BitmapFactory.decodeStream(it)
                            withContext(Dispatchers.Main) {
                                if (bitmap != null) {
                                    holder.photoImage.setImageBitmap(bitmap)
                                    holder.photoImage.visibility = View.VISIBLE
                                    holder.photoPlaceholder.visibility = View.GONE
                                } else {
                                    holder.photoImage.visibility = View.GONE
                                    holder.photoPlaceholder.visibility = View.VISIBLE
                                }
                            }
                        } ?: run {
                            withContext(Dispatchers.Main) {
                                holder.photoImage.visibility = View.GONE
                                holder.photoPlaceholder.visibility = View.VISIBLE
                            }
                        }
                    } else {
                        withContext(Dispatchers.Main) {
                            holder.photoImage.visibility = View.GONE
                            holder.photoPlaceholder.visibility = View.VISIBLE
                        }
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        holder.photoImage.visibility = View.GONE
                        holder.photoPlaceholder.visibility = View.VISIBLE
                    }
                }
            }
        }

        override fun getItemCount() = contacts.size
    }
}
