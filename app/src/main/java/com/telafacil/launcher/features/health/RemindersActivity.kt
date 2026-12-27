package com.telafacil.launcher.features.health

import android.app.TimePickerDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.telafacil.launcher.R
import com.telafacil.launcher.utils.CaregiverLockDialog
import com.telafacil.launcher.utils.PillLayoutHelper
import com.telafacil.launcher.utils.SeniorOptionDialog
import com.telafacil.launcher.utils.SeniorPrefs
import com.telafacil.launcher.utils.SeniorThemePalette
import com.telafacil.launcher.utils.SeniorTtsHelper
import com.telafacil.launcher.utils.TouchGuard
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class RemindersActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private sealed class TimelineItem(
        val hour: Int,
        val minute: Int,
        val title: String,
        val subtitle: String,
        val doneToday: Boolean,
        val isMedicine: Boolean
    ) {
        class GeneralReminder(val reminder: Reminder, doneToday: Boolean, subtitle: String) :
            TimelineItem(reminder.timeHour, reminder.timeMinute, reminder.title, subtitle, doneToday, false)

        class MedicineReminder(val medicine: Medicine, doneToday: Boolean) :
            TimelineItem(medicine.timeHour, medicine.timeMinute, medicine.name, medicine.dosage, doneToday, true)
    }

    private lateinit var remindersRoot: LinearLayout
    private lateinit var remindersHeader: LinearLayout
    private lateinit var remindersFooter: LinearLayout
    private lateinit var remindersTitle: TextView
    private lateinit var remindersGreetingCard: MaterialCardView
    private lateinit var remindersGreetingText: TextView
    private lateinit var btnSpeakReminders: AppCompatButton
    private lateinit var backButton: AppCompatButton
    private lateinit var btnAddReminder: AppCompatButton
    private lateinit var btnVoiceReminder: AppCompatButton
    private lateinit var emptyRemindersText: TextView
    private lateinit var recyclerReminders: RecyclerView

    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var isSpeakingSummary = false
    private var timelineItems: List<TimelineItem> = emptyList()

    private val voiceRecognizerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
        if (!spoken.isNullOrEmpty()) {
            val (parsedHour, parsedMin) = parseSpokenTime(spoken)
            openCreateReminderDialog(prefillTitle = spoken, prefillHour = parsedHour, prefillMinute = parsedMin)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_reminders)

        tts = TextToSpeech(this, this)
        remindersRoot = findViewById(R.id.remindersRoot)
        remindersHeader = findViewById(R.id.remindersHeader)
        remindersFooter = findViewById(R.id.remindersFooter)
        remindersTitle = findViewById(R.id.remindersTitle)
        remindersGreetingCard = findViewById(R.id.remindersGreetingCard)
        remindersGreetingText = findViewById(R.id.remindersGreetingText)
        btnSpeakReminders = findViewById(R.id.btnSpeakReminders)
        backButton = findViewById(R.id.backButton)
        btnAddReminder = findViewById(R.id.btnAddReminder)
        btnVoiceReminder = findViewById(R.id.btnVoiceReminder)
        emptyRemindersText = findViewById(R.id.emptyRemindersText)
        recyclerReminders = findViewById(R.id.recyclerReminders)
        recyclerReminders.layoutManager = LinearLayoutManager(this)

        updateGreetingText()

        TouchGuard.attachSafeClick(backButton, this, "rem_back") { finish() }
        TouchGuard.attachSafeClick(btnSpeakReminders, this, "rem_speak") { speakAllReminders() }
        TouchGuard.attachSafeClick(btnAddReminder, this, "rem_add") {
            CaregiverLockDialog.runWithCaregiverGuard(this) {
                openCreateReminderDialog()
            }
        }
        TouchGuard.attachSafeClick(btnVoiceReminder, this, "rem_voice") {
            CaregiverLockDialog.runWithCaregiverGuard(this) {
                launchVoiceInput()
            }
        }

        if (!CaregiverLockDialog.isWithinGracePeriod()) {
            remindersRoot.visibility = View.INVISIBLE
            CaregiverLockDialog.runAlwaysGuarded(
                context = this,
                onDenied = { super.finish() }
            ) {
                remindersRoot.visibility = View.VISIBLE
            }
        }
    }

    override fun finish() {
        if (CaregiverLockDialog.hasConfiguredPin(this)) {
            CaregiverLockDialog.lockNow()
        }
        super.finish()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isTtsReady = SeniorTtsHelper.configureBestPortugueseVoice(this, tts)
        }
    }

    override fun onResume() {
        super.onResume()
        updateGreetingText()
        applyTheme()
        loadReminders()
        com.telafacil.launcher.utils.FontScaleHelper.applyToActivity(this)
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    private fun updateGreetingText() {
        val dateStr = SimpleDateFormat("EEEE, d 'de' MMMM", Locale("pt", "BR"))
            .format(Calendar.getInstance().time)
        remindersGreetingText.text = "Hoje é $dateStr. Aqui estão seus lembretes:"
    }

    private fun speakAllReminders() {
        if (isSpeakingSummary) {
            tts?.stop()
            isSpeakingSummary = false
            btnSpeakReminders.text = "🔊 Ouvir Lembretes em Voz Alta"
            return
        }
        val speech = if (timelineItems.isEmpty()) {
            "Você não tem lembretes cadastrados para hoje."
        } else {
            val pending = timelineItems.filterNot { it.doneToday }
            if (pending.isEmpty()) {
                "Parabéns! Você já concluiu todos os seus lembretes de hoje."
            } else {
                val summary = pending.joinToString(". ") { item ->
                    String.format(Locale.getDefault(), "Às %02d horas e %02d minutos: %s", item.hour, item.minute, item.title)
                }
                "Você tem ${pending.size} lembretes pendentes hoje. $summary"
            }
        }
        isSpeakingSummary = true
        btnSpeakReminders.text = "⏹ Parar Leitura em Voz Alta"
        tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        isSpeakingSummary = false
                        btnSpeakReminders.text = "🔊 Ouvir Lembretes em Voz Alta"
                    }
                }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        isSpeakingSummary = false
                        btnSpeakReminders.text = "🔊 Ouvir Lembretes em Voz Alta"
                    }
                }
            }
        })
        SeniorTtsHelper.speak(this, tts, isTtsReady, speech, "rem_summary")
    }

    private fun launchVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Fale o lembrete e o horário")
        }
        if (intent.resolveActivity(packageManager) != null) {
            voiceRecognizerLauncher.launch(intent)
        } else {
            openCreateReminderDialog()
        }
    }

    private fun parseSpokenTime(text: String): Pair<Int, Int> {
        val match = Regex("""\b([01]?\d|2[0-3])(?:[:h](\d{2}))?\b""").find(text.lowercase(Locale.getDefault()))
        val hour = match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 9
        val min = match?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
        return hour.coerceIn(0, 23) to min.coerceIn(0, 59)
    }

    private fun applyTheme() {
        val palette = SeniorPrefs.getPalette(this)
        SeniorThemePalette.applySystemBars(this, palette)
        remindersRoot.setBackgroundColor(palette.backgroundColor)
        remindersHeader.setBackgroundColor(palette.surfaceColor)
        remindersFooter.setBackgroundColor(palette.surfaceColor)
        remindersTitle.setTextColor(palette.primaryTextColor)
        remindersGreetingCard.setCardBackgroundColor(palette.surfaceColor)
        remindersGreetingCard.strokeColor = palette.borderColor
        remindersGreetingText.setTextColor(palette.primaryTextColor)
        emptyRemindersText.setTextColor(palette.secondaryTextColor)
        SeniorOptionDialog.styleSecondaryButton(backButton, palette)
        SeniorOptionDialog.styleSecondaryButton(btnSpeakReminders, palette)
        SeniorOptionDialog.stylePrimaryButton(btnAddReminder, palette)
        SeniorOptionDialog.styleSecondaryButton(btnVoiceReminder, palette)
    }

    private fun loadReminders() {
        val palette = SeniorPrefs.getPalette(this)
        val todayKey = MedicineScheduleHelper.todayKey(Calendar.getInstance())

        val general = RemindersRepository.getReminders(this).map { r ->
            val freq = getString(if (r.repeatDaily) R.string.reminders_repeat_daily else R.string.reminders_once)
            TimelineItem.GeneralReminder(r, r.lastDoneDate == todayKey, freq)
        }
        val meds = MedicineRepository.getMedicines(this).map { m ->
            TimelineItem.MedicineReminder(m, m.lastTakenDate == todayKey)
        }

        timelineItems = (general + meds).sortedWith(compareBy<TimelineItem> { it.hour }.thenBy { it.minute })

        if (timelineItems.isEmpty()) {
            emptyRemindersText.visibility = View.VISIBLE
            recyclerReminders.visibility = View.GONE
            return
        }

        emptyRemindersText.visibility = View.GONE
        recyclerReminders.visibility = View.VISIBLE
        recyclerReminders.adapter = TimelineAdapter(
            items = timelineItems,
            palette = palette,
            onToggleDone = { item ->
                when (item) {
                    is TimelineItem.GeneralReminder -> {
                        val newDate = if (item.doneToday) null else todayKey
                        RemindersRepository.markDone(this, item.reminder.id, newDate)
                        loadReminders()
                    }
                    is TimelineItem.MedicineReminder -> {
                        val newDate = if (item.doneToday) null else todayKey
                        MedicineRepository.markTakenForDate(this, item.medicine.id, newDate)
                        loadReminders()
                    }
                }
            },
            onDelete = { item ->
                CaregiverLockDialog.runWithCaregiverGuard(this) {
                    when (item) {
                        is TimelineItem.GeneralReminder -> {
                            SeniorOptionDialog.showConfirm(
                                context = this,
                                title = getString(R.string.reminders_delete_title),
                                message = getString(R.string.reminders_delete_confirm, item.title),
                                positiveLabel = getString(R.string.delete_button),
                                negativeLabel = getString(R.string.sos_cancel),
                                isDestructive = true,
                                onPositive = {
                                    ReminderScheduler.cancel(this, item.reminder.id)
                                    RemindersRepository.deleteReminder(this, item.reminder.id)
                                    Toast.makeText(this, getString(R.string.reminders_deleted), Toast.LENGTH_SHORT).show()
                                    loadReminders()
                                }
                            )
                        }
                        is TimelineItem.MedicineReminder -> {
                            SeniorOptionDialog.showConfirm(
                                context = this,
                                title = getString(R.string.medicine_delete_title),
                                message = getString(R.string.medicine_delete_confirm, item.title),
                                positiveLabel = getString(R.string.delete_button),
                                negativeLabel = getString(R.string.sos_cancel),
                                isDestructive = true,
                                onPositive = {
                                    MedicineScheduler.cancel(this, item.medicine.id)
                                    MedicineRepository.deleteMedicine(this, item.medicine.id)
                                    Toast.makeText(this, getString(R.string.medicine_deleted), Toast.LENGTH_SHORT).show()
                                    loadReminders()
                                }
                            )
                        }
                    }
                }
            }
        )
    }

    private fun openCreateReminderDialog(
        prefillTitle: String = "",
        prefillHour: Int = 9,
        prefillMinute: Int = 0
    ) {
        val palette = SeniorPrefs.getPalette(this)
        val density = resources.displayMetrics.density
        val dp10 = (10 * density).toInt()

        var chosenHour = prefillHour
        var chosenMinute = prefillMinute
        var repeatDaily = true

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val titleInput = EditText(this).apply {
            hint = getString(R.string.reminders_title_hint)
            if (prefillTitle.isNotBlank()) {
                setText(prefillTitle)
                setSelection(prefillTitle.length)
            }
            SeniorOptionDialog.styleEditText(this, palette)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp10 }
        }
        container.addView(titleInput)

        val quickRow1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            PillLayoutHelper.configurePillRow(this)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (8 * density).toInt() }
        }
        listOf(
            getString(R.string.reminders_quick_water),
            getString(R.string.reminders_quick_doctor)
        ).forEachIndexed { idx, label ->
            val pill = PillLayoutHelper.createStandardPillButton(
                context = this,
                label = label,
                backgroundColor = palette.surfaceColor,
                textColor = palette.primaryTextColor,
                heightDp = 52,
                textSp = 14f,
                maxLines = 2,
                paddingHorizontalDp = 8,
                marginEndDp = 0,
                weight = 1f
            ).apply {
                SeniorOptionDialog.styleSecondaryButton(this, palette)
                (layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                    if (idx > 0) lp.marginStart = (6 * density).toInt()
                    layoutParams = lp
                }
                setOnClickListener {
                    titleInput.setText(label)
                    titleInput.setSelection(label.length)
                }
            }
            quickRow1.addView(pill)
        }
        container.addView(quickRow1)

        val quickRow2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            PillLayoutHelper.configurePillRow(this)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp10 }
        }
        listOf(
            getString(R.string.reminders_quick_walk),
            getString(R.string.reminders_quick_bill)
        ).forEachIndexed { idx, label ->
            val pill = PillLayoutHelper.createStandardPillButton(
                context = this,
                label = label,
                backgroundColor = palette.surfaceColor,
                textColor = palette.primaryTextColor,
                heightDp = 52,
                textSp = 14f,
                maxLines = 2,
                paddingHorizontalDp = 8,
                marginEndDp = 0,
                weight = 1f
            ).apply {
                SeniorOptionDialog.styleSecondaryButton(this, palette)
                (layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                    if (idx > 0) lp.marginStart = (6 * density).toInt()
                    layoutParams = lp
                }
                setOnClickListener {
                    titleInput.setText(label)
                    titleInput.setSelection(label.length)
                }
            }
            quickRow2.addView(pill)
        }
        container.addView(quickRow2)

        val controlsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            PillLayoutHelper.configurePillRow(this)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val timeBtn = PillLayoutHelper.createStandardPillButton(
            context = this,
            label = String.format(Locale.getDefault(), "%02d:%02d", chosenHour, chosenMinute),
            backgroundColor = palette.surfaceColor,
            textColor = palette.primaryTextColor,
            heightDp = 56,
            textSp = 18f,
            maxLines = 1,
            paddingHorizontalDp = 10,
            marginEndDp = 0,
            weight = 1f
        ).apply {
            SeniorOptionDialog.styleSecondaryButton(this, palette)
        }

        val repeatBtn = PillLayoutHelper.createStandardPillButton(
            context = this,
            label = getString(R.string.reminders_repeat_daily),
            backgroundColor = palette.accentButtonBg,
            textColor = palette.accentButtonText,
            heightDp = 56,
            textSp = 16f,
            maxLines = 1,
            paddingHorizontalDp = 10,
            marginEndDp = 0,
            weight = 1f
        ).apply {
            SeniorOptionDialog.stylePrimaryButton(this, palette)
            (layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                lp.marginStart = (8 * density).toInt()
                layoutParams = lp
            }
        }

        timeBtn.setOnClickListener {
            TimePickerDialog(this, { _, h, m ->
                chosenHour = h
                chosenMinute = m
                timeBtn.text = String.format(Locale.getDefault(), "%02d:%02d", h, m)
            }, chosenHour, chosenMinute, true).show()
        }

        repeatBtn.setOnClickListener {
            repeatDaily = !repeatDaily
            repeatBtn.text = getString(
                if (repeatDaily) R.string.reminders_repeat_daily else R.string.reminders_once
            )
            if (repeatDaily) {
                SeniorOptionDialog.stylePrimaryButton(repeatBtn, palette)
            } else {
                SeniorOptionDialog.styleSecondaryButton(repeatBtn, palette)
            }
        }

        controlsRow.addView(timeBtn)
        controlsRow.addView(repeatBtn)
        container.addView(controlsRow)

        lateinit var dialog: androidx.appcompat.app.AlertDialog
        dialog = SeniorOptionDialog.showCustom(
            context = this,
            title = getString(R.string.reminders_add_title),
            contentView = container,
            actions = listOf(
                SeniorOptionDialog.ActionButton(
                    label = getString(R.string.reminders_save_button),
                    isPrimary = true,
                    dismissOnClick = false
                ) {
                    val title = titleInput.text.toString().trim()
                    if (title.isEmpty()) {
                        Toast.makeText(this, getString(R.string.reminders_fill_title), Toast.LENGTH_SHORT).show()
                        return@ActionButton
                    }
                    val reminder = Reminder(
                        title = title,
                        timeHour = chosenHour,
                        timeMinute = chosenMinute,
                        repeatDaily = repeatDaily
                    )
                    RemindersRepository.saveReminder(this, reminder)
                    ReminderScheduler.schedule(this, reminder)
                    Toast.makeText(this, getString(R.string.reminders_saved), Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                    loadReminders()
                },
                SeniorOptionDialog.ActionButton(
                    label = getString(R.string.sos_cancel)
                )
            )
        )
    }

    private class TimelineAdapter(
        private val items: List<TimelineItem>,
        private val palette: SeniorThemePalette,
        private val onToggleDone: (TimelineItem) -> Unit,
        private val onDelete: (TimelineItem) -> Unit
    ) : RecyclerView.Adapter<TimelineAdapter.VH>() {

        class VH(view: View) : RecyclerView.ViewHolder(view) {
            val periodHeader: TextView = view.findViewById(R.id.reminderPeriodHeader)
            val card: MaterialCardView = view.findViewById(R.id.reminderItemCard)
            val icon: ImageView = view.findViewById(R.id.reminderIcon)
            val title: TextView = view.findViewById(R.id.reminderTitleText)
            val subtitle: TextView = view.findViewById(R.id.reminderTimeText)
            val deleteBtn: ImageButton = view.findViewById(R.id.btnDeleteReminder)
            val doneBtn: AppCompatButton = view.findViewById(R.id.btnReminderDone)
            val alarmBadge: TextView = view.findViewById(R.id.reminderAlarmBadge)
        }

        private fun periodLabel(hour: Int): String = when {
            hour < 12 -> "🌅 MANHÃ"
            hour < 18 -> "☀️ TARDE"
            else -> "🌙 NOITE"
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_reminder, parent, false)
            return VH(v)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            val ctx = holder.itemView.context

            val currentPeriod = periodLabel(item.hour)
            val prevPeriod = items.getOrNull(position - 1)?.let { periodLabel(it.hour) }
            if (currentPeriod != prevPeriod) {
                holder.periodHeader.visibility = View.VISIBLE
                holder.periodHeader.text = currentPeriod
                holder.periodHeader.setTextColor(palette.secondaryTextColor)
            } else {
                holder.periodHeader.visibility = View.GONE
            }

            val now = Calendar.getInstance()
            val nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
            val itemMinutes = item.hour * 60 + item.minute
            val isEnabled = when (item) {
                is TimelineItem.GeneralReminder -> item.reminder.enabled
                is TimelineItem.MedicineReminder -> item.medicine.enabled
            }
            val isAlarmDue = isEnabled && !item.doneToday && nowMinutes >= itemMinutes

            holder.card.setCardBackgroundColor(palette.surfaceColor)
            holder.card.strokeColor = if (isAlarmDue) palette.accentButtonBg else palette.borderColor

            val photoPath = (item as? TimelineItem.MedicineReminder)?.medicine?.photoPath
            if (!photoPath.isNullOrBlank()) {
                holder.icon.imageTintList = null
                com.bumptech.glide.Glide.with(ctx).load(photoPath).centerCrop().into(holder.icon)
            } else {
                holder.icon.setImageResource(if (item.isMedicine) R.drawable.ic_pill else R.drawable.ic_notifications)
                holder.icon.imageTintList = ColorStateList.valueOf(palette.accentButtonBg)
            }

            holder.title.text = String.format(Locale.getDefault(), "%02d:%02d — %s", item.hour, item.minute, item.title)
            holder.title.setTextColor(palette.primaryTextColor)
            holder.subtitle.text = item.subtitle
            holder.subtitle.setTextColor(palette.secondaryTextColor)

            holder.alarmBadge.text = when {
                item.doneToday || !isEnabled -> ""
                isAlarmDue -> "🔔 Alarme Tocando"
                else -> String.format(Locale.getDefault(), "🔔 Toca às %02d:%02d", item.hour, item.minute)
            }
            holder.alarmBadge.visibility = if (item.doneToday || !isEnabled) View.GONE else View.VISIBLE
            holder.alarmBadge.setTextColor(if (isAlarmDue) palette.accentButtonBg else palette.secondaryTextColor)

            holder.doneBtn.text = when {
                item.isMedicine && item.doneToday -> "✓ Já Tomou"
                item.doneToday -> "✓ Concluído"
                item.isMedicine && isAlarmDue -> "CONFIRMAR QUE JÁ TOMOU"
                else -> "✓ Concluir"
            }
            if (item.doneToday) {
                SeniorOptionDialog.styleSecondaryButton(holder.doneBtn, palette)
            } else {
                SeniorOptionDialog.stylePrimaryButton(holder.doneBtn, palette)
            }

            TouchGuard.attachSafeClick(holder.doneBtn, ctx, "rem_done_$position") { onToggleDone(item) }
            TouchGuard.attachSafeClick(holder.deleteBtn, ctx, "rem_del_$position") { onDelete(item) }
        }
    }
}
