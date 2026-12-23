package com.abb.launcher.features.tools

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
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

class MagnifierActivity : AppCompatActivity() {

    private lateinit var viewFinder: PreviewView
    private lateinit var zoomSeekBar: SeekBar
    private lateinit var flashlightButton: AppCompatButton
    private lateinit var backButton: ImageButton

    private var camera: Camera? = null
    private var isFlashlightOn = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_magnifier)

        viewFinder = findViewById(R.id.viewFinder)
        zoomSeekBar = findViewById(R.id.zoomSeekBar)
        flashlightButton = findViewById(R.id.flashlightButton)
        backButton = findViewById(R.id.backButton)

        backButton.setOnClickListener { finish() }

        if (allPermissionsGranted()) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(
                this,
                REQUIRED_PERMISSIONS,
                REQUEST_CODE_PERMISSIONS
            )
        }

        flashlightButton.setOnClickListener {
            toggleFlashlight()
        }
        updateFlashlightButton()
    }

    private fun toggleFlashlight() {
        val cam = camera ?: return
        if (cam.cameraInfo.hasFlashUnit()) {
            isFlashlightOn = !isFlashlightOn
            cam.cameraControl.enableTorch(isFlashlightOn)
            updateFlashlightButton()
        } else {
            Toast.makeText(this, getString(R.string.error_flashlight), Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateFlashlightButton() {
        flashlightButton.text = getString(
            if (isFlashlightOn) R.string.magnifier_torch_on else R.string.magnifier_torch_off
        )
        flashlightButton.backgroundTintList = ContextCompat.getColorStateList(
            this,
            if (isFlashlightOn) R.color.success_green_dark else R.color.orange_600
        )
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            try {
                val cameraProvider: ProcessCameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(viewFinder.surfaceProvider)
                }

                val selector = if (cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                    CameraSelector.DEFAULT_BACK_CAMERA
                } else {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                }

                cameraProvider.unbindAll()
                camera = cameraProvider.bindToLifecycle(this, selector, preview)

                val hasFlash = camera?.cameraInfo?.hasFlashUnit() == true
                flashlightButton.isEnabled = hasFlash
                flashlightButton.alpha = if (hasFlash) 1.0f else 0.5f

                setupZoom()
            } catch (_: Exception) {
                Toast.makeText(this, getString(R.string.error_camera_start), Toast.LENGTH_SHORT).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun setupZoom() {
        camera?.let { cam ->
            zoomSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        cam.cameraControl.setLinearZoom(progress / 100f)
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
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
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

    companion object {
        private const val REQUEST_CODE_PERMISSIONS = 10
        private val REQUIRED_PERMISSIONS = arrayOf(Manifest.permission.CAMERA)
    }
}