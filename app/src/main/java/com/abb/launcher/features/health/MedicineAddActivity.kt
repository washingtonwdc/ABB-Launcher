package com.abb.launcher.features.health

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.abb.launcher.R
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class MedicineAddActivity : AppCompatActivity() {

    private lateinit var editName: EditText
    private lateinit var editDosage: EditText
    private lateinit var textTime: TextView
    private lateinit var imgPreview: ImageView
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
        if (success) {
            imgPreview.setImageURI(photoUri)
        } else {
            currentPhotoPath = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_medicine_add)

        editName = findViewById(R.id.editName)
        editDosage = findViewById(R.id.editDosage)
        textTime = findViewById(R.id.textSelectedTime)
        imgPreview = findViewById(R.id.imgPreview)
        
        findViewById<Button>(R.id.btnTime).setOnClickListener {
            val calendar = Calendar.getInstance()
            TimePickerDialog(this, { _, hour, minute ->
                selectedHour = hour
                selectedMinute = minute
                textTime.text = getString(R.string.medicine_time_format, hour, minute)
            }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), true).show()
        }

        findViewById<Button>(R.id.btnPhoto).setOnClickListener {
            checkCameraPermission()
        }

        findViewById<Button>(R.id.btnSaveMedicine).setOnClickListener {
            saveMedicine()
        }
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
        } catch (ex: IOException) {
            Toast.makeText(this, getString(R.string.error_create_image_file), Toast.LENGTH_SHORT).show()
            null
        }

        photoFile?.also {
            val photoURI: Uri = FileProvider.getUriForFile(
                this,
                "${applicationContext.packageName}.fileprovider",
                it
            )
            photoUri = photoURI
            takePictureLauncher.launch(photoURI)
        }
    }

    @Throws(IOException::class)
    private fun createImageFile(): File {
        val timeStamp: String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val storageDir: File? = getExternalFilesDir(Environment.DIRECTORY_PICTURES)
        return File.createTempFile(
            "JPEG_${timeStamp}_", /* prefix */
            ".jpg", /* suffix */
            storageDir /* directory */
        ).apply {
            currentPhotoPath = absolutePath
        }
    }

    private fun saveMedicine() {
        val name = editName.text.toString()
        val dosage = editDosage.text.toString()

        if (name.isEmpty() || dosage.isEmpty() || selectedHour == -1) {
            Toast.makeText(this, getString(R.string.error_fill_all_fields), Toast.LENGTH_SHORT).show()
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
        scheduleNotification(medicine)

        Toast.makeText(this, getString(R.string.medicine_saved), Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun scheduleNotification(medicine: Medicine) {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, medicine.timeHour)
            set(Calendar.MINUTE, medicine.timeMinute)
            set(Calendar.SECOND, 0)
        }

        if (target.before(now)) {
            target.add(Calendar.DAY_OF_YEAR, 1)
        }

        val diff = target.timeInMillis - now.timeInMillis

        val data = Data.Builder()
            .putString("MED_NAME", medicine.name)
            .putString("MED_DOSAGE", medicine.dosage)
            .build()

        val request = OneTimeWorkRequestBuilder<MedicineReminderWorker>()
            .setInitialDelay(diff, TimeUnit.MILLISECONDS)
            .setInputData(data)
            .addTag(medicine.id)
            .build()

        WorkManager.getInstance(this).enqueue(request)
    }
}
