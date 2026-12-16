package com.abb.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Telephony
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

class SmsActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var newMessageButton: androidx.appcompat.widget.AppCompatButton
    private lateinit var headerTime: TextView
    private lateinit var textBatteryLevel: TextView
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var conversations: List<Conversation> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sms)

        initViews()
        setupNavigation()
        updateBatteryLevel()
        updateClock()
        checkPermissions()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    private fun initViews() {
        recyclerView = findViewById(R.id.messagesRecyclerView)
        newMessageButton = findViewById(R.id.newMessageButton)
        headerTime = findViewById(R.id.headerTime)
        textBatteryLevel = findViewById(R.id.textBatteryLevel)

        recyclerView.layoutManager = LinearLayoutManager(this)

        newMessageButton.setOnClickListener {
            openNewMessage()
        }
    }

    private fun setupNavigation() {
        findViewById<View>(R.id.navButtonHome).setOnClickListener {
            finish()
        }

        findViewById<View>(R.id.navButtonPhone).setOnClickListener {
            startActivity(Intent(this, DialerActivity::class.java))
            finish()
        }

        findViewById<View>(R.id.navButtonMessages).setOnClickListener {
            // Já estamos aqui
        }

        findViewById<View>(R.id.navButtonSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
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

    private fun updateClock() {
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        headerTime.text = timeFormat.format(Date())
    }

    private fun checkPermissions() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) 
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.READ_SMS),
                200
            )
        } else {
            loadConversations()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 200 && grantResults.isNotEmpty() 
            && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            loadConversations()
        } else {
            Toast.makeText(this, "Permissão necessária para ver mensagens", Toast.LENGTH_LONG).show()
        }
    }

    private fun loadConversations() {
        scope.launch(Dispatchers.IO) {
            val conversationsList = mutableListOf<Conversation>()

            try {
                val uri = Telephony.Sms.Conversations.CONTENT_URI
                val projection = arrayOf(
                    Telephony.Sms.Conversations.THREAD_ID,
                    Telephony.Sms.Conversations.SNIPPET,
                    Telephony.Sms.Conversations.MESSAGE_COUNT,
                    Telephony.Sms.Conversations.DATE
                )

                val cursor: Cursor? = contentResolver.query(
                    uri,
                    projection,
                    null,
                    null,
                    "${Telephony.Sms.Conversations.DATE} DESC LIMIT 20"
                )

                cursor?.use {
                    val threadIdIndex = it.getColumnIndex(Telephony.Sms.Conversations.THREAD_ID)
                    val snippetIndex = it.getColumnIndex(Telephony.Sms.Conversations.SNIPPET)
                    val dateIndex = it.getColumnIndex(Telephony.Sms.Conversations.DATE)

                    while (it.moveToNext()) {
                        val threadId = it.getLong(threadIdIndex)
                        val snippet = it.getString(snippetIndex) ?: ""
                        val date = it.getLong(dateIndex)

                        // Buscar nome do contato pelo thread_id
                        val contactName = getContactNameFromThread(threadId)
                        val phoneNumber = getPhoneNumberFromThread(threadId)

                        conversationsList.add(
                            Conversation(
                                threadId = threadId,
                                contactName = contactName ?: phoneNumber ?: "Desconhecido",
                                phoneNumber = phoneNumber ?: "",
                                lastMessage = snippet,
                                unreadCount = 0, // Simplificado - não verifica não lidas
                                date = date
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            withContext(Dispatchers.Main) {
                conversations = conversationsList
                recyclerView.adapter = MessagesAdapter(conversations) { conversation ->
                    openConversation(conversation)
                }
            }
        }
    }

    private fun getContactNameFromThread(threadId: Long): String? {
        return try {
            val uri = Telephony.Sms.Conversations.CONTENT_URI
            val cursor = contentResolver.query(
                uri,
                arrayOf("recipient_ids"),
                "${Telephony.Sms.Conversations.THREAD_ID} = ?",
                arrayOf(threadId.toString()),
                null
            )

            cursor?.use {
                if (it.moveToFirst()) {
                    val recipientIds = it.getString(0)
                    if (recipientIds != null) {
                        val phoneNumber = getPhoneNumberFromThread(threadId)
                        if (phoneNumber != null) {
                            getContactNameFromPhone(phoneNumber)
                        } else null
                    } else null
                } else null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun getPhoneNumberFromThread(threadId: Long): String? {
        return try {
            val uri = Telephony.Sms.CONTENT_URI
            val cursor = contentResolver.query(
                uri,
                arrayOf(Telephony.Sms.ADDRESS),
                "${Telephony.Sms.THREAD_ID} = ?",
                arrayOf(threadId.toString()),
                "${Telephony.Sms.DATE} DESC LIMIT 1"
            )

            cursor?.use {
                if (it.moveToFirst()) {
                    it.getString(0)
                } else null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun getContactNameFromPhone(phoneNumber: String): String? {
        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phoneNumber)
            )
            val cursor = contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )

            cursor?.use {
                if (it.moveToFirst()) {
                    it.getString(0)
                } else null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun openConversation(conversation: Conversation) {
        val intent = Intent(Intent.ACTION_VIEW)
        intent.data = Uri.parse("sms:${conversation.phoneNumber}")
        intent.putExtra("address", conversation.phoneNumber)
        intent.putExtra("sms_body", "")
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Não foi possível abrir a conversa", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openNewMessage() {
        val intent = Intent(Intent.ACTION_SENDTO)
        intent.data = Uri.parse("sms:")
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Não foi possível abrir nova mensagem", Toast.LENGTH_SHORT).show()
        }
    }

    data class Conversation(
        val threadId: Long,
        val contactName: String,
        val phoneNumber: String,
        val lastMessage: String,
        val unreadCount: Int,
        val date: Long
    )

    inner class MessagesAdapter(
        private val conversations: List<Conversation>,
        private val onClick: (Conversation) -> Unit
    ) : RecyclerView.Adapter<MessagesAdapter.ViewHolder>() {

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val avatarContainer: View = view.findViewById(R.id.avatarContainer)
            val avatarIcon: ImageView = view.findViewById(R.id.avatarIcon)
            val contactName: TextView = view.findViewById(R.id.contactName)
            val lastMessage: TextView = view.findViewById(R.id.lastMessage)
            val unreadIndicator: View = view.findViewById(R.id.unreadIndicator)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_message, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val conversation = conversations[position]

            holder.contactName.text = conversation.contactName.uppercase()
            holder.lastMessage.text = conversation.lastMessage

            // Cores de avatar baseadas no nome
            val colors = listOf(
                R.color.blue_100, R.color.pink_100, R.color.green_100, R.color.orange_100
            )
            val colorIndex = (conversation.contactName.hashCode() and 0x7fffffff) % colors.size
            holder.avatarContainer.setBackgroundColor(
                ContextCompat.getColor(holder.itemView.context, colors[colorIndex])
            )

            val iconColors = listOf(
                R.color.primary_blue, R.color.pink_600, R.color.success_green, R.color.orange_500
            )
            holder.avatarIcon.setColorFilter(
                ContextCompat.getColor(holder.itemView.context, iconColors[colorIndex])
            )

            holder.unreadIndicator.visibility = if (conversation.unreadCount > 0) View.VISIBLE else View.GONE

            holder.itemView.setOnClickListener { onClick(conversation) }
        }

        override fun getItemCount() = conversations.size
    }
}
