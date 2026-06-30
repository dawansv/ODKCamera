package com.dawans.odkcamera

import android.Manifest
import android.content.ContentValues
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import android.util.Log.d
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import com.dawans.odkcamera.databinding.ActivityPhotoBinding
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import com.dawans.odkcamera.utils.*
class PhotoActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPhotoBinding
    private var imageCapture: ImageCapture? = null
    private lateinit var cameraExecutor: ExecutorService
    private var lastFileName: String? = null
    private var lastImageUri: Uri? = null
    private var camera: Camera? = null
    private var projectName: String? = null
    private var formId: String? = null
    private var uuid: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityPhotoBinding.inflate(layoutInflater)
        setContentView(binding.root)

        projectName = intent.getStringExtra(getString(R.string.ds_projectName)) ?: "NoProjectName"
        formId = intent.getStringExtra(getString(R.string.ds_formId)) ?: "NoFormId"
        uuid = intent.getStringExtra(getString(R.string.ds_uuid)) ?: "NoUuid"

        cameraExecutor = Executors.newSingleThreadExecutor()

        if (hasPermission()) {
            startCamera()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }

        binding.btnCapture.setOnClickListener {
            takePhoto()
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({

            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder()
                .build()
                .also {
                    it.surfaceProvider = binding.previewView.surfaceProvider
                }

            imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            try {
                cameraProvider.unbindAll()
                camera =cameraProvider.bindToLifecycle(
                    this,
                    cameraSelector,
                    preview,
                    imageCapture
                )
                setupCameraControls()
            } catch (e: Exception) {
                Log.e("CameraActivity", "Camera binding failed", e)
            }

        }, ContextCompat.getMainExecutor(this))
    }

    private fun setupCameraControls() {
        // --- 1. PINCH TO ZOOM SETUP ---
        val scaleListener = object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val zoomState = camera?.cameraInfo?.zoomState?.value ?: return false
                val currentZoomRatio = zoomState.zoomRatio
                val scaleFactor = detector.scaleFactor
                val newZoomRatio = currentZoomRatio * scaleFactor
                val clampedRatio = newZoomRatio.coerceIn(zoomState.minZoomRatio, zoomState.maxZoomRatio)
                camera?.cameraControl?.setZoomRatio(clampedRatio)
                return true
            }
        }
        val scaleGestureDetector = ScaleGestureDetector(this, scaleListener)

        // --- 2. TAP TO FOCUS SETUP ---
        val tapListener = object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                // Get coordinates of the tap event
                val factory = binding.previewView.meteringPointFactory
                val point = factory.createPoint(e.x, e.y)

                // Build the focus and metering action
                val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                    // Optional: Auto-cancel focus after 3 seconds and return to continuous auto-focus
                    .setAutoCancelDuration(3, java.util.concurrent.TimeUnit.SECONDS)
                    .build()

                // Execute the focus trigger
                camera?.cameraControl?.startFocusAndMetering(action)
                return true
            }
        }
        val tapGestureDetector = GestureDetector(this, tapListener)

        // --- 3. COMBINE BOTH DETECTORS ---
        binding.previewView.setOnTouchListener { view, event ->
            // Pass events to both detectors
            scaleGestureDetector.onTouchEvent(event)
           tapGestureDetector.onTouchEvent(event)

            // Handle accessibility click requirement
            if (event.action == MotionEvent.ACTION_DOWN) {
                view.performClick()
            }

            // Return true
            true
        }
    }

    private fun takePhoto() {

        val imageCapture = imageCapture ?: return

        val fileName = generateFileName()
        lastFileName = fileName

        val savePath = StringUtils.createPath(getString(R.string.ds_saveRootPath), projectName, formId, uuid)

        val contentValues = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, savePath)
            }
        }

        d("PhotoActivity", "savePath is $savePath")

        val outputOptions = ImageCapture.OutputFileOptions.Builder(
            contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            contentValues
        ).build()

        imageCapture.takePicture(
            outputOptions,
            cameraExecutor,
            object : ImageCapture.OnImageSavedCallback {

                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    val uri = output.savedUri
                    lastImageUri = uri
                    returnResult()
                }

                override fun onError(exception: ImageCaptureException) {
                    Log.e("CameraActivity", "Capture failed", exception)
                    setResult(RESULT_CANCELED)
                    finish()
                }
            }
        )
    }

    private fun returnResult() {
        val intent = Intent().apply {
            clipData = ClipData.newRawUri(null, lastImageUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            putExtra("value", lastFileName ?: "")
            putExtra("filename", lastFileName ?: "")
            putExtra("fileuri",  lastImageUri.toString())
        }
        setResult(RESULT_OK, intent)
        finish()
    }

    private fun generateFileName(): String {
        val time = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis())
        return "IMG_$time.jpg"
    }

    private fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) {
                startCamera()
            } else {
                setResult(RESULT_CANCELED)
                finish()
            }
        }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }

}