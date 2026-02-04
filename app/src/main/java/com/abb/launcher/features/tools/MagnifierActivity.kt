package com.abb.launcher.features.tools

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.ImageButton
import android.widget.SeekBar
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.abb.launcher.R
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MagnifierActivity : AppCompatActivity() {

    private lateinit var viewFinder: PreviewView
    private lateinit var zoomSeekBar: SeekBar
    private lateinit var flashlightButton: AppCompatButton
    private lateinit var backButton: ImageButton

    private var cameraExecutor: ExecutorService? = null
    private var camera: Camera? = null
    private var isFlashlightOn = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_magnifier)

        viewFinder = findViewById(R.id.viewFinder)
        zoomSeekBar = findViewById(R.id.zoomSeekBar)
        flashlightButton = findViewById(R.id.flashlightButton)
        backButton = findViewById(R.id.backButton)

        cameraExecutor = Executors.newSingleThreadExecutor()

        backButton.setOnClickListener { finish() }

        if (allPermissionsGranted()) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(
                this, REQUIRED_PERMISSIONS, REQUEST_CODE_PERMISSIONS
            )
        }

        flashlightButton.setOnClickListener {
            toggleFlashlight()
        }
    }

    private fun toggleFlashlight() {
        camera?.let { cam ->
            if (cam.cameraInfo.hasFlashUnit()) {
                isFlashlightOn = !isFlashlightOn
                cam.cameraControl.enableTorch(isFlashlightOn)
                updateFlashlightButton()
            }
        }
    }

    private fun updateFlashlightButton() {
        flashlightButton.text = if (isFlashlightOn) {
            getString(R.string.magnifier_flashlight_on)
        } else {
            getString(R.string.magnifier_flashlight_off)
        }
        flashlightButton.backgroundTintList = ContextCompat.getColorStateList(
            this,
            if (isFlashlightOn) android.R.color.holo_green_dark else android.R.color.holo_orange_dark
        )
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            val cameraProvider: ProcessCameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder()
                .build()
                .also {
                    it.setSurfaceProvider(viewFinder.surfaceProvider)
                }

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            try {
                cameraProvider.unbindAll()
                camera = cameraProvider.bindToLifecycle(
                    this, cameraSelector, preview
                )

                setupZoom()

            } catch (exc: Exception) {
                Toast.makeText(this, getString(R.string.error_start_camera), Toast.LENGTH_SHORT).show()
            }

        }, ContextCompat.getMainExecutor(this))
    }

    private fun setupZoom() {
        camera?.let { cam ->
            val zoomState = cam.cameraInfo.zoomState
            zoomState.observe(this) { _ ->
                // Opcional: atualizar UI se zoom mudar externamente
            }

            zoomSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val linearZoom = progress / 100f
                        cam.cameraControl.setLinearZoom(linearZoom)
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
    }

    private fun allPermissionsGranted() = REQUIRED_PERMISSIONS.all {
        ContextCompat.checkSelfPermission(baseContext, it) == PackageManager.PERMISSION_GRANTED
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CODE_PERMISSIONS) {
            if (allPermissionsGranted()) {
                startCamera()
            } else {
                Toast.makeText(this, getString(R.string.permission_camera_required), Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor?.shutdown()
    }

    companion object {
        private const val REQUEST_CODE_PERMISSIONS = 10
        private val REQUIRED_PERMISSIONS = arrayOf(Manifest.permission.CAMERA)
    }
}
