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
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.bumptech.glide.Glide
import com.telafacil.launcher.R
import com.telafacil.launcher.utils.SeniorOptionDialog
import com.telafacil.launcher.utils.SeniorPrefs
import com.telafacil.launcher.utils.SeniorThemePalette
import com.telafacil.launcher.utils.TouchGuard
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MedicineAddActivity : AppCompatActivity() {

    companion object {
        private const val STATE_PHOTO_PATH = "state_photo_path"
        private const val STATE_PHOTO_URI = "state_photo_uri"
        private const val STATE_HOUR = "state_hour"
        private const val STATE_MINUTE = "state_minute"
    }

    private lateinit var editName: EditText
    private lateinit var editDosage: EditText
    private lateinit var textTime: TextView
    private lateinit var imgPreview: ImageView
    private lateinit var backButton: AppCompatButton
    private lateinit var btnPhoto: AppCompatButton
    private lateinit var btnTime: AppCompatButton
    private lateinit var btnSaveMedicine: AppCompatButton

    private var selectedHour = -1
    private var selectedMinute = -1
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
            Glide.with(this).load(currentPhotoPath).centerCrop().into(imgPreview)
        } else {
            currentPhotoPath?.let { path ->
                try {
                    File(path).takeIf { it.exists() }?.delete()
                } catch (_: Exception) {}
            }
            currentPhotoPath = null
            photoUri = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_medicine_add)

        editName = findViewById(R.id.editName)
        editDosage = findViewById(R.id.editDosage)
        textTime = findViewById(R.id.textSelectedTime)
        imgPreview = findViewById(R.id.imgPreview)
        backButton = findViewById(R.id.backButton)
        btnPhoto = findViewById(R.id.btnPhoto)
        btnTime = findViewById(R.id.btnTime)
        btnSaveMedicine = findViewById(R.id.btnSaveMedicine)

        if (savedInstanceState != null) {
            currentPhotoPath = savedInstanceState.getString(STATE_PHOTO_PATH)
            photoUri = savedInstanceState.getString(STATE_PHOTO_URI)?.let { Uri.parse(it) }
            selectedHour = savedInstanceState.getInt(STATE_HOUR, -1)
            selectedMinute = savedInstanceState.getInt(STATE_MINUTE, -1)
            if (selectedHour != -1 && selectedMinute != -1) {
                textTime.text = getString(R.string.medicine_time_value, selectedHour, selectedMinute)
            }
            currentPhotoPath?.let {
                Glide.with(this).load(it).centerCrop().into(imgPreview)
            }
        }

        TouchGuard.attachSafeClick(backButton, this, "med_add_back") { finish() }

        TouchGuard.attachSafeClick(btnTime, this, "med_add_time") {
            val calendar = Calendar.getInstance()
            val initialHour = if (selectedHour >= 0) selectedHour else calendar.get(Calendar.HOUR_OF_DAY)
            val initialMinute = if (selectedMinute >= 0) selectedMinute else calendar.get(Calendar.MINUTE)
            TimePickerDialog(this, { _, hour, minute ->
                selectedHour = hour
                selectedMinute = minute
                textTime.text = getString(R.string.medicine_time_value, hour, minute)
            }, initialHour, initialMinute, true).show()
        }

        TouchGuard.attachSafeClick(btnPhoto, this, "med_add_photo") { checkCameraPermission() }
        TouchGuard.attachSafeClick(btnSaveMedicine, this, "med_add_save") { saveMedicine() }
    }

    override fun onResume() {
        super.onResume()
        applyTheme()
    }

    private fun applyTheme() {
        val palette = SeniorPrefs.getPalette(this)
        SeniorThemePalette.applySystemBars(this, palette)
        findViewById<View>(R.id.medicineAddRoot).setBackgroundColor(palette.backgroundColor)
        findViewById<TextView>(R.id.medicineAddTitle).setTextColor(palette.primaryTextColor)
        textTime.setTextColor(palette.primaryTextColor)
        SeniorOptionDialog.styleEditText(editName, palette)
        SeniorOptionDialog.styleEditText(editDosage, palette)
        SeniorOptionDialog.styleSecondaryButton(backButton, palette)
        SeniorOptionDialog.stylePrimaryButton(btnPhoto, palette)
        btnPhoto.compoundDrawableTintList = ColorStateList.valueOf(palette.accentButtonText)
        SeniorOptionDialog.styleSecondaryButton(btnTime, palette)
        SeniorOptionDialog.stylePrimaryButton(btnSaveMedicine, palette)
        imgPreview.setBackgroundColor(palette.surfaceColor)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_PHOTO_PATH, currentPhotoPath)
        outState.putString(STATE_PHOTO_URI, photoUri?.toString())
        outState.putInt(STATE_HOUR, selectedHour)
        outState.putInt(STATE_MINUTE, selectedMinute)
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

        if (name.isEmpty() || dosage.isEmpty() || selectedHour == -1) {
            Toast.makeText(this, getString(R.string.medicine_fill_all_fields), Toast.LENGTH_SHORT).show()
            return
        }

        val medicine = Medicine(
            name = name,
            dosage = dosage,
            timeHour = selectedHour,
            timeMinute = selectedMinute,
            photoPath = currentPhotoPath
        )

        MedicineRepository.saveMedicine(this, medicine)
        MedicineScheduler.scheduleDaily(this, medicine)

        Toast.makeText(this, getString(R.string.medicine_saved), Toast.LENGTH_SHORT).show()
        finish()
    }
}
