package com.example.namecardocr

import android.net.Uri
import android.os.Bundle
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity

class ImagePreviewActivity : AppCompatActivity() {

    private lateinit var imagePreview: ImageView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_image_preview)

        imagePreview = findViewById(R.id.imagePreview)

        val imagePath = intent.getStringExtra("image_path")

        if (!imagePath.isNullOrBlank()) {
            imagePreview.setImageURI(Uri.parse(imagePath))
        }

        // 画像タップで閉じます
        imagePreview.setOnClickListener {
            finish()
        }
    }
}