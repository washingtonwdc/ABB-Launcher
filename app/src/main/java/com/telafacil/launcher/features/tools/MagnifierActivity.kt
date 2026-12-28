package com.telafacil.launcher.features.tools

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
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
import com.telafacil.launcher.R
import com.telafacil.launcher.utils.TouchGuard
import java.util.Locale

class MagnifierActivity : AppCompatActivity() {

    private lateinit var viewFinder: PreviewView
    private lateinit var frozenPreview: ImageView
    private lateinit var zoomSeekBar: SeekBar
    private lateinit var zoomLevelText: TextView
    private lateinit var btnZoomOut: AppCompatButton
    private lateinit var btnZoomIn: AppCompatButton
    private lateinit var freezeButton: AppCompatButton
    private lateinit var flashlightButton: AppCompatButton
    private lateinit var backButton: AppCompatButton

    private var camera: Camera? = null
    private var isFlashlightOn = false
    private var isFrozen = false
    private var currentZoomProgress = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_magnifier)

        viewFinder = findViewById(R.id.viewFinder)
        frozenPreview = findViewById(R.id.frozenPreview)
        zoomSeekBar = findViewById(R.id.zoomSeekBar)
        zoomLevelText = findViewById(R.id.zoomLevelText)
        btnZoomOut = findViewById(R.id.btnZoomOut)
        btnZoomIn = findViewById(R.id.btnZoomIn)
        freezeButton = findViewById(R.id.freezeButton)
        flashlightButton = findViewById(R.id.flashlightButton)
        backButton = findViewById(R.id.backButton)

        TouchGuard.attachSafeClick(backButton, this, "mag_back") { finish() }
        TouchGuard.attachSafeClick(flashlightButton, this, "mag_torch") { toggleFlashlight() }
        TouchGuard.attachSafeClick(freezeButton, this, "mag_freeze") { toggleFreezeFrame() }
        TouchGuard.attachSafeClick(btnZoomOut, this, "mag_zoom_out", isDialpad = true) { stepZoom(-15) }
        TouchGuard.attachSafeClick(btnZoomIn, this, "mag_zoom_in", isDialpad = true) { stepZoom(15) }

        if (allPermissionsGranted()) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(
                this,
                REQUIRED_PERMISSIONS,
                REQUEST_CODE_PERMISSIONS
            )
        }

        updateFlashlightButton()
        updateFreezeButton()
    }

    private fun stepZoom(delta: Int) {
        if (isFrozen) {
            Toast.makeText(this, getString(R.string.magnifier_unfreeze_to_zoom), Toast.LENGTH_SHORT).show()
            return
        }
        val next = (currentZoomProgress + delta).coerceIn(0, 100)
        currentZoomProgress = next
        zoomSeekBar.progress = next
        camera?.cameraControl?.setLinearZoom(next / 100f)
    }

    private fun toggleFreezeFrame() {
        if (!isFrozen) {
            val snapshot = viewFinder.bitmap
            if (snapshot == null) {
                Toast.makeText(this, getString(R.string.error_camera_start), Toast.LENGTH_SHORT).show()
                return
            }
            frozenPreview.setImageBitmap(snapshot)
            frozenPreview.visibility = View.VISIBLE
            isFrozen = true
        } else {
            frozenPreview.setImageDrawable(null)
            frozenPreview.visibility = View.GONE
            isFrozen = false
        }
        updateFreezeButton()
    }

    private fun updateFreezeButton() {
        val palette = com.telafacil.launcher.utils.SeniorPrefs.getPalette(this)
        freezeButton.text = getString(
            if (isFrozen) R.string.magnifier_resume else R.string.magnifier_freeze
        )
        freezeButton.backgroundTintList = android.content.res.ColorStateList.valueOf(
            if (isFrozen) palette.borderColor else palette.accentButtonBg
        )
        freezeButton.setTextColor(
            if (isFrozen) palette.primaryTextColor else palette.accentButtonText
        )
    }

    private fun toggleFlashlight() {
        val nextState = !isFlashlightOn
        val cam = camera
        if (cam != null && cam.cameraInfo.hasFlashUnit()) {
            val future = cam.cameraControl.enableTorch(nextState)
            future.addListener({
                if (isFinishing || isDestroyed) return@addListener
                try {
                    future.get()
                    isFlashlightOn = nextState
                    updateFlashlightButton()
                } catch (_: Exception) {
                    if (!isFinishing && !isDestroyed && !tryFallbackTorch(nextState)) {
                        Toast.makeText(this, getString(R.string.error_flashlight), Toast.LENGTH_SHORT).show()
                    }
                }
            }, ContextCompat.getMainExecutor(this))
        } else if (!tryFallbackTorch(nextState)) {
            Toast.makeText(this, getString(R.string.error_flashlight), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroy() {
        if (isFlashlightOn) {
            try {
                camera?.cameraControl?.enableTorch(false)
            } catch (_: Exception) {}
            tryFallbackTorch(false)
        }
        super.onDestroy()
    }

    private fun tryFallbackTorch(enable: Boolean): Boolean {
        return try {
            val cm = getSystemService(android.content.Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
            val torchCameraId = findFlashCameraId(cm) ?: return false
            cm.setTorchMode(torchCameraId, enable)
            isFlashlightOn = enable
            updateFlashlightButton()
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun findFlashCameraId(cm: android.hardware.camera2.CameraManager): String? {
        return try {
            cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(android.hardware.camera2.CameraCharacteristics.LENS_FACING)
                hasFlash && facing == android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id)
                    .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun hasAnyFlashHardware(): Boolean {
        if (camera?.cameraInfo?.hasFlashUnit() == true) return true
        val cm = getSystemService(android.content.Context.CAMERA_SERVICE) as? android.hardware.camera2.CameraManager
            ?: return false
        return findFlashCameraId(cm) != null
    }

    private fun updateFlashlightButton() {
        val palette = com.telafacil.launcher.utils.SeniorPrefs.getPalette(this)
        flashlightButton.text = getString(
            if (isFlashlightOn) R.string.magnifier_torch_on else R.string.magnifier_torch_off
        )
        flashlightButton.backgroundTintList = android.content.res.ColorStateList.valueOf(
            if (isFlashlightOn) palette.accentButtonBg else palette.borderColor
        )
        flashlightButton.setTextColor(
            if (isFlashlightOn) palette.accentButtonText else palette.primaryTextColor
        )
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            if (isFinishing || isDestroyed) return@addListener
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

                val hasFlash = hasAnyFlashHardware()
                flashlightButton.isEnabled = hasFlash
                flashlightButton.alpha = if (hasFlash) 1.0f else 0.5f

                camera?.cameraInfo?.torchState?.observe(this) { torchState ->
                    val active = torchState == androidx.camera.core.TorchState.ON
                    if (isFlashlightOn != active) {
                        isFlashlightOn = active
                        updateFlashlightButton()
                    }
                }
                if (isFlashlightOn && camera?.cameraInfo?.hasFlashUnit() == true) {
                    camera?.cameraControl?.enableTorch(true)
                }

                setupZoom()
            } catch (_: Exception) {
                Toast.makeText(this, getString(R.string.error_camera_start), Toast.LENGTH_SHORT).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun setupZoom() {
        camera?.let { cam ->
            cam.cameraInfo.zoomState.observe(this) { state ->
                val ratio = state?.zoomRatio ?: 1.0f
                zoomLevelText.text = String.format(Locale("pt", "BR"), "Zoom: %.1fx", ratio)
            }

            zoomSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser && !isFrozen) {
                        currentZoomProgress = progress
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