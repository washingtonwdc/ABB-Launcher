package com.telafacil.launcher.features.health

import android.Manifest
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.bumptech.glide.Glide
import com.google.android.material.card.MaterialCardView
import com.telafacil.launcher.R
import com.telafacil.launcher.utils.SeniorOptionDialog
import com.telafacil.launcher.utils.SeniorPrefs
import com.telafacil.launcher.utils.SeniorThemePalette
import com.telafacil.launcher.utils.TouchGuard
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MedicineAddActivity : AppCompatActivity() {

    companion object {
        private const val STATE_PHOTO_PATH = "state_photo_path"
        private const val STATE_PHOTO_URI = "state_photo_uri"
        private const val STATE_HOUR = "state_hour"
        private const val STATE_MINUTE = "state_minute"
        private const val STATE_REMINDER_ENABLED = "state_reminder_enabled"
    }

    private lateinit var editName: EditText
    private lateinit var editDosage: EditText
    private lateinit var textTime: TextView
    private lateinit var imgPreview: ImageView
    private lateinit var photoPlaceholderBox: LinearLayout
    private lateinit var backButton: AppCompatButton
    private lateinit var btnPhoto: AppCompatButton
    private lateinit var btnTime: AppCompatButton
    private lateinit var pillEveryDay: AppCompatButton
    private lateinit var pillDailyReminder: AppCompatButton
    private lateinit var btnSaveMedicine: AppCompatButton
    private lateinit var dosagePills: List<AppCompatButton>

    private var selectedHour = 8
    private var selectedMinute = 0
    private var dailyReminderEnabled = true
    private var currentPhotoPath: String? = null
    private var photoUri: Uri? = null

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            dispatchTakePictureIntent()
        } else {
            Toast.makeText(this, getString(R.string.permission_camera_required), Toast.LENGTH_SHORT).show()
        }
    }

    private val takePictureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        if (success && currentPhotoPath != null) {
            photoPlaceholderBox.visibility = View.GONE
            Glide.with(this).load(currentPhotoPath).centerCrop().into(imgPreview)
        } else {
            currentPhotoPath?.let { path ->
                try {
                    File(path).takeIf { it.exists() }?.delete()
                } catch (_: Exception) {}
            }
            currentPhotoPath = null
            photoUri = null
            photoPlaceholderBox.visibility = View.VISIBLE
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_medicine_add)

        editName = findViewById(R.id.editName)
        editDosage = findViewById(R.id.editDosage)
        textTime = findViewById(R.id.textSelectedTime)
        imgPreview = findViewById(R.id.imgPreview)
        photoPlaceholderBox = findViewById(R.id.photoPlaceholderBox)
        backButton = findViewById(R.id.backButton)
        btnPhoto = findViewById(R.id.btnPhoto)
        btnTime = findViewById(R.id.btnTime)
        pillEveryDay = findViewById(R.id.pillEveryDay)
        pillDailyReminder = findViewById(R.id.pillDailyReminder)
        btnSaveMedicine = findViewById(R.id.btnSaveMedicine)

        dosagePills = listOf(
            findViewById(R.id.btnDosage1Comp),
            findViewById(R.id.btnDosage2Comp),
            findViewById(R.id.btnDosage5ml),
            findViewById(R.id.btnDosage10Gotas)
        )

        if (savedInstanceState != null) {
            currentPhotoPath = savedInstanceState.getString(STATE_PHOTO_PATH)
            photoUri = savedInstanceState.getString(STATE_PHOTO_URI)?.let { Uri.parse(it) }
            selectedHour = savedInstanceState.getInt(STATE_HOUR, 8)
            selectedMinute = savedInstanceState.getInt(STATE_MINUTE, 0)
            dailyReminderEnabled = savedInstanceState.getBoolean(STATE_REMINDER_ENABLED, true)
            currentPhotoPath?.let {
                photoPlaceholderBox.visibility = View.GONE
                Glide.with(this).load(it).centerCrop().into(imgPreview)
            }
        }
        updateTimeDisplay()
        updateReminderToggleUi()

        TouchGuard.attachSafeClick(backButton, this, "med_add_back") { finish() }

        dosagePills.forEachIndexed { idx, pill ->
            TouchGuard.attachSafeClick(pill, this, "med_dosage_$idx") {
                val chosen = pill.text.toString()
                editDosage.setText(chosen)
                editDosage.setSelection(chosen.length)
            }
        }

        val openTimePicker = {
            TimePickerDialog(this, { _, hour, minute ->
                selectedHour = hour
                selectedMinute = minute
                updateTimeDisplay()
            }, selectedHour, selectedMinute, true).show()
        }
        TouchGuard.attachSafeClick(btnTime, this, "med_add_time") { openTimePicker() }
        TouchGuard.attachSafeClick(textTime, this, "med_add_time_box") { openTimePicker() }

        TouchGuard.attachSafeClick(pillDailyReminder, this, "med_toggle_reminder") {
            dailyReminderEnabled = !dailyReminderEnabled
            updateReminderToggleUi()
        }

        TouchGuard.attachSafeClick(btnPhoto, this, "med_add_photo") { checkCameraPermission() }
        TouchGuard.attachSafeClick(btnSaveMedicine, this, "med_add_save") { saveMedicine() }
    }

    override fun onResume() {
        super.onResume()
        applyTheme()
        com.telafacil.launcher.utils.FontScaleHelper.applyToActivity(this)
    }

    private fun updateTimeDisplay() {
        textTime.text = String.format(Locale.getDefault(), "%02d:%02d", selectedHour, selectedMinute)
    }

    private fun updateReminderToggleUi() {
        val palette = SeniorPrefs.getPalette(this)
        pillDailyReminder.text = getString(
            if (dailyReminderEnabled) R.string.medicine_daily_reminder_on
            else R.string.medicine_daily_reminder_off
        )
        if (dailyReminderEnabled) {
            SeniorOptionDialog.stylePrimaryButton(pillDailyReminder, palette)
        } else {
            SeniorOptionDialog.styleSecondaryButton(pillDailyReminder, palette)
        }
    }

    private fun applyTheme() {
        val palette = SeniorPrefs.getPalette(this)
        SeniorThemePalette.applySystemBars(this, palette)
        findViewById<View>(R.id.medicineAddRoot).setBackgroundColor(palette.backgroundColor)
        findViewById<TextView>(R.id.medicineAddTitle).setTextColor(palette.primaryTextColor)
        findViewById<ImageView>(R.id.medicineHeaderIcon).imageTintList = ColorStateList.valueOf(palette.accentButtonBg)
        findViewById<TextView>(R.id.labelMedicineName).setTextColor(palette.primaryTextColor)
        findViewById<TextView>(R.id.labelMedicineDosage).setTextColor(palette.primaryTextColor)
        findViewById<TextView>(R.id.labelMedicinePhoto).setTextColor(palette.primaryTextColor)
        findViewById<TextView>(R.id.photoCaption).setTextColor(palette.secondaryTextColor)
        findViewById<TextView>(R.id.photoPlaceholderText).setTextColor(palette.secondaryTextColor)
        findViewById<ImageView>(R.id.photoPlaceholderIcon).imageTintList = ColorStateList.valueOf(palette.secondaryTextColor)
        findViewById<TextView>(R.id.scheduleCardTitle).setTextColor(palette.primaryTextColor)
        findViewById<ImageView>(R.id.scheduleHeaderIcon).imageTintList = ColorStateList.valueOf(palette.accentButtonBg)
        findViewById<TextView>(R.id.labelTimePrefix).setTextColor(palette.primaryTextColor)

        findViewById<MaterialCardView>(R.id.medicinePhotoCard).apply {
            setCardBackgroundColor(palette.surfaceColor)
            strokeColor = palette.borderColor
        }
        findViewById<MaterialCardView>(R.id.photoPreviewFrame).apply {
            setCardBackgroundColor(palette.backgroundColor)
            strokeColor = palette.borderColor
        }
        findViewById<MaterialCardView>(R.id.medicineScheduleCard).apply {
            setCardBackgroundColor(palette.surfaceColor)
            strokeColor = palette.borderColor
        }

        textTime.backgroundTintList = ColorStateList.valueOf(palette.backgroundColor)
        textTime.setTextColor(palette.primaryTextColor)

        SeniorOptionDialog.styleEditText(editName, palette)
        editName.compoundDrawableTintList = ColorStateList.valueOf(palette.accentButtonBg)
        SeniorOptionDialog.styleEditText(editDosage, palette)
        SeniorOptionDialog.styleSecondaryButton(backButton, palette)
        dosagePills.forEach { SeniorOptionDialog.styleSecondaryButton(it, palette) }
        SeniorOptionDialog.stylePrimaryButton(btnPhoto, palette)
        btnPhoto.compoundDrawableTintList = ColorStateList.valueOf(palette.accentButtonText)
        SeniorOptionDialog.styleSecondaryButton(btnTime, palette)
        SeniorOptionDialog.styleSecondaryButton(pillEveryDay, palette)
        updateReminderToggleUi()
        SeniorOptionDialog.stylePrimaryButton(btnSaveMedicine, palette)
        imgPreview.setBackgroundColor(palette.backgroundColor)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_PHOTO_PATH, currentPhotoPath)
        outState.putString(STATE_PHOTO_URI, photoUri?.toString())
        outState.putInt(STATE_HOUR, selectedHour)
        outState.putInt(STATE_MINUTE, selectedMinute)
        outState.putBoolean(STATE_REMINDER_ENABLED, dailyReminderEnabled)
    }

    private fun checkCameraPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            dispatchTakePictureIntent()
        } else {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun dispatchTakePictureIntent() {
        val photoFile: File? = try {
            createImageFile()
        } catch (_: IOException) {
            Toast.makeText(this, getString(R.string.error_create_image), Toast.LENGTH_SHORT).show()
            null
        }

        photoFile?.also {
            val uri: Uri = FileProvider.getUriForFile(
                this,
                "${applicationContext.packageName}.fileprovider",
                it
            )
            photoUri = uri
            takePictureLauncher.launch(uri)
        }
    }

    @Throws(IOException::class)
    private fun createImageFile(): File {
        val timeStamp: String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val storageDir: File = getExternalFilesDir(Environment.DIRECTORY_PICTURES)
            ?: throw IOException("Diretório de imagens indisponível")
        return File.createTempFile("JPEG_${timeStamp}_", ".jpg", storageDir).apply {
            currentPhotoPath = absolutePath
        }
    }

    private fun saveMedicine() {
        val name = editName.text.toString().trim()
        val dosage = editDosage.text.toString().trim()

        if (name.isEmpty() || dosage.isEmpty()) {
            Toast.makeText(this, getString(R.string.medicine_fill_all_fields), Toast.LENGTH_SHORT).show()
            return
        }

        val medicine = Medicine(
            name = name,
            dosage = dosage,
            timeHour = selectedHour,
            timeMinute = selectedMinute,
            enabled = dailyReminderEnabled,
            photoPath = currentPhotoPath
        )

        MedicineRepository.saveMedicine(this, medicine)
        if (dailyReminderEnabled) {
            MedicineScheduler.scheduleDaily(this, medicine)
            Toast.makeText(this, getString(R.string.medicine_saved), Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, getString(R.string.medicine_saved_no_alarm), Toast.LENGTH_SHORT).show()
        }
        finish()
    }
}
