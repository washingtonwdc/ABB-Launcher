package com.telafacil.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Telephony
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.telafacil.launcher.utils.HardwareUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SmsActivity : AppCompatActivity() {

    companion object {
        private const val REQUEST_READ_SMS = 200
        private const val MAX_CONVERSATIONS = 20
    }

    private lateinit var recyclerView: RecyclerView
    private lateinit var newMessageButton: AppCompatButton
    private lateinit var headerTime: TextView
    private lateinit var textBatteryLevel: TextView
    private lateinit var emptyMessagesText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sms)

        initViews()
        setupNavigation()
        updateBatteryLevel()
        updateClock()
        checkPermissions()
    }

    override fun onResume() {
        super.onResume()
        updateBatteryLevel()
        updateClock()
    }

    private fun initViews() {
        recyclerView = findViewById(R.id.messagesRecyclerView)
        newMessageButton = findViewById(R.id.newMessageButton)
        headerTime = findViewById(R.id.headerTime)
        textBatteryLevel = findViewById(R.id.textBatteryLevel)
        emptyMessagesText = findViewById(R.id.emptyMessagesText)

        recyclerView.layoutManager = LinearLayoutManager(this)

        com.telafacil.launcher.utils.TouchGuard.attachSafeClick(
            findViewById(R.id.backButton),
            this,
            "sms_back"
        ) { finish() }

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
            recyclerView.smoothScrollToPosition(0)
        }

        findViewById<View>(R.id.navButtonSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    private fun updateBatteryLevel() {
        val pct = HardwareUtils.readBatteryPercentage(this)
        textBatteryLevel.text = pct?.let { "$it%" } ?: "--%"
    }

    private fun updateClock() {
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        headerTime.text = timeFormat.format(Date())
    }

    private fun checkPermissions() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.READ_SMS),
                REQUEST_READ_SMS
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
        if (requestCode == REQUEST_READ_SMS && grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            loadConversations()
        } else {
            showEmptyState(getString(R.string.permission_sms_read))
            Toast.makeText(this, getString(R.string.permission_sms_read), Toast.LENGTH_LONG).show()
        }
    }

    private fun loadConversations() {
        lifecycleScope.launch(Dispatchers.IO) {
            val conversationsMap = linkedMapOf<Long, Conversation>()
            val hasContactsPermission = ContextCompat.checkSelfPermission(
                this@SmsActivity,
                Manifest.permission.READ_CONTACTS
            ) == PackageManager.PERMISSION_GRANTED
            val contactNameCache = mutableMapOf<String, String?>()

            try {
                // Query Telephony.Sms.CONTENT_URI directly (standard across all Android versions, no LIMIT in sortOrder)
                val projection = arrayOf(
                    Telephony.Sms.THREAD_ID,
                    Telephony.Sms.ADDRESS,
                    Telephony.Sms.BODY,
                    Telephony.Sms.DATE,
                    Telephony.Sms.READ
                )

                contentResolver.query(
                    Telephony.Sms.CONTENT_URI,
                    projection,
                    null,
                    null,
                    "${Telephony.Sms.DATE} DESC"
                )?.use { cursor ->
                    val threadIdIdx = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
                    val addressIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                    val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
                    val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
                    val readIdx = cursor.getColumnIndex(Telephony.Sms.READ)

                    while (cursor.moveToNext() && conversationsMap.size < MAX_CONVERSATIONS) {
                        val threadId = if (threadIdIdx != -1) cursor.getLong(threadIdIdx) else continue
                        if (conversationsMap.containsKey(threadId)) continue

                        val phoneNumber = if (addressIdx != -1) cursor.getString(addressIdx).orEmpty() else ""
                        val body = if (bodyIdx != -1) cursor.getString(bodyIdx).orEmpty() else ""
                        val date = if (dateIdx != -1) cursor.getLong(dateIdx) else 0L
                        val isUnread = readIdx != -1 && cursor.getInt(readIdx) == 0

                        val contactName = if (hasContactsPermission && phoneNumber.isNotBlank()) {
                            contactNameCache.getOrPut(phoneNumber) {
                                getContactNameFromPhone(phoneNumber)
                            }
                        } else {
                            null
                        }

                        conversationsMap[threadId] = Conversation(
                            threadId = threadId,
                            contactName = contactName ?: phoneNumber.ifBlank { getString(R.string.unknown_contact) },
                            phoneNumber = phoneNumber,
                            lastMessage = body,
                            unreadCount = if (isUnread) 1 else 0,
                            date = date
                        )
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            val resultList = conversationsMap.values.toList()
            withContext(Dispatchers.Main) {
                if (resultList.isEmpty()) {
                    showEmptyState(getString(R.string.sms_empty_state))
                } else {
                    emptyMessagesText.visibility = View.GONE
                    recyclerView.visibility = View.VISIBLE
                    recyclerView.adapter = MessagesAdapter(resultList) { conversation ->
                        openConversation(conversation)
                    }
                }
            }
        }
    }

    private fun showEmptyState(message: String) {
        emptyMessagesText.text = message
        emptyMessagesText.visibility = View.VISIBLE
        recyclerView.visibility = View.GONE
    }

    private fun getContactNameFromPhone(phoneNumber: String): String? {
        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phoneNumber)
            )
            contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun openConversation(conversation: Conversation) {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(conversation.phoneNumber)}"))
        try {
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.error_open_sms), Toast.LENGTH_SHORT).show()
        }
    }

    private fun openNewMessage() {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))
        try {
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.error_open_sms), Toast.LENGTH_SHORT).show()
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
        private val items: List<Conversation>,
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
            val conversation = items[position]

            holder.contactName.text = conversation.contactName.uppercase(Locale.getDefault())
            holder.lastMessage.text = conversation.lastMessage

            val bgColors = listOf(
                R.color.blue_100, R.color.pink_100, R.color.green_100, R.color.orange_100
            )
            val iconColors = listOf(
                R.color.primary_blue_dark, R.color.pink_600, R.color.success_green_dark, R.color.orange_600
            )
            val colorIndex = (conversation.contactName.hashCode() and 0x7fffffff) % bgColors.size

            // Tint background instead of overwriting the circular drawable
            holder.avatarContainer.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(holder.itemView.context, bgColors[colorIndex])
            )
            holder.avatarIcon.setColorFilter(
                ContextCompat.getColor(holder.itemView.context, iconColors[colorIndex])
            )

            holder.unreadIndicator.visibility = if (conversation.unreadCount > 0) View.VISIBLE else View.GONE
            holder.itemView.setOnClickListener { onClick(conversation) }
        }

        override fun getItemCount() = items.size
    }
}
