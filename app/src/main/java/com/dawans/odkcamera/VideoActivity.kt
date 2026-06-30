package com.dawans.odkcamera

import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.dawans.odkcamera.databinding.ActivityVideoBinding
import java.text.SimpleDateFormat
import java.util.Locale

class VideoActivity : AppCompatActivity() {

    private lateinit var binding: ActivityVideoBinding
    private lateinit var videoView: VideoView
    private lateinit var layoutControls: LinearLayout
    private lateinit var btnPlay: Button
    private lateinit var btnReplace: Button
    private lateinit var btnDone: Button

    private var videoUri: Uri? = null

    // Handles the camera app result
    private val captureVideoLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            // Video captured successfully: show controls and ready playback
            layoutControls.visibility = View.VISIBLE
            videoUri?.let { prepareVideo(it) }
        } else {
            // If there's no video yet, exit since the user canceled the immediate launch
            if (videoUri == null) {
                Toast.makeText(this, "Capture canceled", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityVideoBinding.inflate(layoutInflater)
        setContentView(binding.root)

        videoView = binding.videoView
        layoutControls = binding.layoutControls
        btnPlay = binding.btnPlay
        btnReplace = binding.btnReplace
        btnDone = binding.btnDone

        setupClickListeners()

        // Open the camera immediately on app launch
        launchCameraSystem()
    }

    private fun setupClickListeners() {
        btnPlay.setOnClickListener {
            if (!videoView.isPlaying) {
                videoView.start()
            }
        }

        btnReplace.setOnClickListener {
            // Delete the abandoned video entry if necessary, then retake
            videoUri?.let { contentResolver.delete(it, null, null) }
            videoUri = null
            launchCameraSystem()
        }

        btnDone.setOnClickListener {
            // Return the Uri to the calling activity and close
            val resultIntent = Intent().apply {
                data = videoUri
            }
            setResult(RESULT_OK, resultIntent)
            finish()
        }
    }

    private fun launchCameraSystem() {
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(System.currentTimeMillis())
        val videoFileName = "VIDEO_$timeStamp.mp4"

        val contentValues = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, videoFileName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/YourCustomFolder")
            }
        }

        videoUri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, contentValues)

        if (videoUri != null) {
            val intent = Intent(MediaStore.ACTION_VIDEO_CAPTURE).apply {
                putExtra(MediaStore.EXTRA_OUTPUT, videoUri)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            captureVideoLauncher.launch(intent)
        } else {
            Toast.makeText(this, "Failed to initialize storage", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun prepareVideo(uri: Uri) {
        videoView.setVideoURI(uri)
        videoView.requestFocus()
        // Automatically plays the preview once it loads
        videoView.setOnPreparedListener {
            videoView.start()
        }
    }
}
