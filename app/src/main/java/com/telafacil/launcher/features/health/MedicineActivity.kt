package com.telafacil.launcher.features.health

import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.telafacil.launcher.R
import com.telafacil.launcher.utils.CaregiverLockDialog
import com.telafacil.launcher.utils.SeniorPrefs
import com.telafacil.launcher.utils.SeniorThemePalette
import com.telafacil.launcher.utils.TouchGuard
import com.bumptech.glide.Glide
import com.google.android.material.card.MaterialCardView
import java.util.Calendar
import java.util.Locale

class MedicineActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var medicineRoot: LinearLayout
    private lateinit var medicineHeader: LinearLayout
    private lateinit var medicineFooter: LinearLayout
    private lateinit var titleMedicines: TextView
    private lateinit var recyclerView: RecyclerView
    private lateinit var btnAddMedicine: AppCompatButton
    private lateinit var backButton: AppCompatButton
    private lateinit var emptyView: TextView

    // Next-Dose highlight views
    private lateinit var nextDoseHighlightCard: MaterialCardView
    private lateinit var nextDoseBadge: TextView
    private lateinit var nextDoseDetailsRow: LinearLayout
    private lateinit var nextDosePhoto: ImageView
    private lateinit var nextDoseName: TextView
    private lateinit var nextDoseInfo: TextView
    private lateinit var btnNextDoseTaken: AppCompatButton

    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_medicine)

        tts = TextToSpeech(this, this)

        medicineRoot = findViewById(R.id.medicineRoot)
        medicineHeader = findViewById(R.id.medicineHeader)
        medicineFooter = findViewById(R.id.medicineFooter)
        titleMedicines = findViewById(R.id.titleMedicines)
        recyclerView = findViewById(R.id.recyclerMedicines)
        btnAddMedicine = findViewById(R.id.btnAddMedicine)
        backButton = findViewById(R.id.backButton)
        emptyView = findViewById(R.id.emptyMedicinesText)

        nextDoseHighlightCard = findViewById(R.id.nextDoseHighlightCard)
        nextDoseBadge = findViewById(R.id.nextDoseBadge)
        nextDoseDetailsRow = findViewById(R.id.nextDoseDetailsRow)
        nextDosePhoto = findViewById(R.id.nextDosePhoto)
        nextDoseName = findViewById(R.id.nextDoseName)
        nextDoseInfo = findViewById(R.id.nextDoseInfo)
        btnNextDoseTaken = findViewById(R.id.btnNextDoseTaken)

        recyclerView.layoutManager = LinearLayoutManager(this)

        TouchGuard.attachSafeClick(btnAddMedicine, this, "med_add_btn") {
            CaregiverLockDialog.runWithCaregiverGuard(this) {
                startActivity(Intent(this, MedicineAddActivity::class.java))
            }
        }

        TouchGuard.attachSafeClick(backButton, this, "med_back") {
            finish()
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
        loadMedicines()
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    private fun speakIfEnabled(text: String) {
        if (isTtsReady && SeniorPrefs.isTtsFeedbackEnabled(this)) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "med_${System.currentTimeMillis()}")
        }
    }

    private fun applyTheme() {
        val palette = SeniorPrefs.getPalette(this)
        SeniorThemePalette.applySystemBars(this, palette)
        medicineRoot.setBackgroundColor(palette.backgroundColor)
        medicineHeader.setBackgroundColor(palette.surfaceColor)
        medicineFooter.setBackgroundColor(palette.surfaceColor)
        titleMedicines.setTextColor(palette.primaryTextColor)
        emptyView.setTextColor(palette.primaryTextColor)
        nextDoseHighlightCard.setCardBackgroundColor(palette.surfaceColor)
        nextDoseName.setTextColor(palette.primaryTextColor)
        nextDoseInfo.setTextColor(palette.secondaryTextColor)
        backButton.backgroundTintList = android.content.res.ColorStateList.valueOf(palette.borderColor)
        backButton.setTextColor(palette.primaryTextColor)
        btnAddMedicine.backgroundTintList = android.content.res.ColorStateList.valueOf(palette.accentButtonBg)
        btnAddMedicine.setTextColor(palette.accentButtonText)
    }

    private fun loadMedicines() {
        val list = MedicineRepository.getMedicines(this)
        val now = Calendar.getInstance()
        val todayKey = MedicineScheduleHelper.todayKey(now)

        if (list.isEmpty()) {
            nextDoseHighlightCard.visibility = View.GONE
            emptyView.visibility = View.VISIBLE
            recyclerView.visibility = View.GONE
            return
        }

        emptyView.visibility = View.GONE
        recyclerView.visibility = View.VISIBLE

        renderNextDoseCard(list, todayKey, now)

        recyclerView.adapter = MedicineAdapter(
            medicines = list,
            todayDateKey = todayKey,
            onToggleTakenClick = { medicine, alreadyTaken ->
                handleToggleTaken(medicine, alreadyTaken, todayKey)
            },
            onDeleteClick = { medicine ->
                CaregiverLockDialog.runWithCaregiverGuard(this) {
                    confirmDeleteMedicine(medicine)
                }
            }
        )
    }

    private fun renderNextDoseCard(list: List<Medicine>, todayKey: String, now: Calendar) {
        val palette = SeniorPrefs.getPalette(this)
        val nextMed = MedicineScheduleHelper.findNextPendingMedicine(
            medicines = list,
            todayDateKey = todayKey,
            currentHour = now.get(Calendar.HOUR_OF_DAY),
            currentMinute = now.get(Calendar.MINUTE)
        )

        nextDoseHighlightCard.visibility = View.VISIBLE

        if (nextMed == null) {
            nextDoseHighlightCard.strokeColor = palette.accentButtonBg
            nextDoseBadge.text = getString(R.string.medicine_all_taken_today)
            nextDoseBadge.setTextColor(palette.primaryTextColor)
            nextDoseDetailsRow.visibility = View.GONE

            val takenToday = list.lastOrNull { it.lastTakenDate == todayKey }
            if (takenToday != null) {
                btnNextDoseTaken.visibility = View.VISIBLE
                btnNextDoseTaken.text = getString(R.string.home_medicine_undo)
                btnNextDoseTaken.backgroundTintList = android.content.res.ColorStateList.valueOf(palette.borderColor)
                btnNextDoseTaken.setTextColor(palette.primaryTextColor)
                TouchGuard.attachSafeClick(btnNextDoseTaken, this, "med_undo_all_${takenToday.id}") {
                    MedicineRepository.markTakenForDate(this, takenToday.id, null)
                    loadMedicines()
                }
            } else {
                btnNextDoseTaken.visibility = View.GONE
            }
            return
        }

        val overdue = MedicineScheduleHelper.isOverdue(
            nextMed,
            now.get(Calendar.HOUR_OF_DAY),
            now.get(Calendar.MINUTE)
        )
        val highlightColor = if (overdue) {
            ContextCompat.getColor(this, R.color.abb_sos)
        } else {
            palette.accentButtonBg
        }
        nextDoseHighlightCard.strokeColor = highlightColor
        nextDoseBadge.text = getString(
            if (overdue) R.string.medicine_overdue_dose_title else R.string.medicine_next_dose_title
        )
        nextDoseBadge.setTextColor(highlightColor)

        nextDoseDetailsRow.visibility = View.VISIBLE
        btnNextDoseTaken.visibility = View.VISIBLE
        btnNextDoseTaken.text = getString(R.string.medicine_mark_taken_short)
        btnNextDoseTaken.backgroundTintList = android.content.res.ColorStateList.valueOf(palette.accentButtonBg)
        btnNextDoseTaken.setTextColor(palette.accentButtonText)
        nextDoseName.text = nextMed.name
        val timeFormatted = String.format(Locale.getDefault(), "%02d:%02d", nextMed.timeHour, nextMed.timeMinute)
        nextDoseInfo.text = "${nextMed.dosage} • $timeFormatted"

        if (!nextMed.photoPath.isNullOrEmpty()) {
            Glide.with(this)
                .load(nextMed.photoPath)
                .placeholder(R.drawable.ic_pill)
                .error(R.drawable.ic_pill)
                .centerCrop()
                .into(nextDosePhoto)
        } else {
            Glide.with(this).clear(nextDosePhoto)
            nextDosePhoto.setImageResource(R.drawable.ic_pill)
        }

        TouchGuard.attachSafeClick(btnNextDoseTaken, this, "med_next_taken_${nextMed.id}") {
            handleToggleTaken(nextMed, alreadyTaken = false, todayKey = todayKey)
        }
    }

    private fun handleToggleTaken(medicine: Medicine, alreadyTaken: Boolean, todayKey: String) {
        if (!alreadyTaken) {
            AlertDialog.Builder(this)
                .setTitle(R.string.medicine_confirm_taken_title)
                .setMessage(getString(R.string.medicine_confirm_taken_message, medicine.name, medicine.dosage))
                .setPositiveButton(R.string.medicine_confirm_yes) { _, _ ->
                    MedicineRepository.markTakenForDate(this, medicine.id, todayKey)
                    speakIfEnabled(getString(R.string.medicine_marked_taken_speech, medicine.name))
                    Toast.makeText(this, getString(R.string.medicine_marked_taken), Toast.LENGTH_SHORT).show()
                    loadMedicines()
                }
                .setNegativeButton(R.string.sos_cancel, null)
                .show()
        } else {
            AlertDialog.Builder(this)
                .setTitle(R.string.medicine_undo_taken_title)
                .setMessage(getString(R.string.medicine_undo_taken_message, medicine.name))
                .setPositiveButton(R.string.medicine_undo_yes) { _, _ ->
                    MedicineRepository.markTakenForDate(this, medicine.id, null)
                    loadMedicines()
                }
                .setNegativeButton(R.string.sos_cancel, null)
                .show()
        }
    }

    private fun confirmDeleteMedicine(medicine: Medicine) {
        AlertDialog.Builder(this)
            .setTitle(R.string.medicine_delete_title)
            .setMessage(getString(R.string.medicine_delete_confirm, medicine.name))
            .setPositiveButton(R.string.delete_button) { _, _ ->
                MedicineScheduler.cancel(this, medicine.id)
                MedicineRepository.deleteMedicine(this, medicine.id)
                Toast.makeText(this, getString(R.string.medicine_deleted), Toast.LENGTH_SHORT).show()
                loadMedicines()
            }
            .setNegativeButton(R.string.sos_cancel, null)
            .show()
    }
}
