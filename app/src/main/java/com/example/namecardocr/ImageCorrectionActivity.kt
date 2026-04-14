package com.example.namecardocr

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class ImageCorrectionActivity : AppCompatActivity() {

    private lateinit var perspectiveCropView: PerspectiveCropView
    private var sourceUri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_image_correction)

        perspectiveCropView = findViewById(R.id.perspectiveCropView)
        val buttonCancel: Button = findViewById(R.id.buttonCancelCorrection)
        val buttonReset: Button = findViewById(R.id.buttonResetCorrection)
        val buttonApply: Button = findViewById(R.id.buttonApplyCorrection)

        sourceUri = intent.getStringExtra(EXTRA_SOURCE_URI)?.let(Uri::parse)
        val imageUri = sourceUri
        if (imageUri == null) {
            Toast.makeText(this, "画像を読み込めませんでした", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val bitmap = ImageCorrectionUtils.decodeBitmap(this, imageUri)
        if (bitmap == null) {
            Toast.makeText(this, "画像の読み込みに失敗しました", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        perspectiveCropView.setBitmap(bitmap)

        buttonCancel.setOnClickListener {
            setResult(Activity.RESULT_CANCELED)
            finish()
        }
        buttonReset.setOnClickListener {
            perspectiveCropView.resetCorners()
        }
        buttonApply.setOnClickListener {
            applyCorrection(bitmap)
        }
    }

    private fun applyCorrection(bitmap: android.graphics.Bitmap) {
        val cropPoints = perspectiveCropView.getCropPointsOnBitmap()
        if (cropPoints == null) {
            Toast.makeText(this, "補正範囲を取得できませんでした", Toast.LENGTH_SHORT).show()
            return
        }

        runCatching {
            val correctedBitmap = ImageCorrectionUtils.applyPerspectiveCrop(bitmap, cropPoints)
            val correctedUri = ImageCorrectionUtils.saveCorrectedBitmap(this, correctedBitmap)
            val resultIntent = Intent().putExtra(EXTRA_CORRECTED_URI, correctedUri.toString())
            setResult(Activity.RESULT_OK, resultIntent)
            finish()
        }.onFailure {
            Toast.makeText(this, "画像補正に失敗しました", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        const val EXTRA_SOURCE_URI = "source_uri"
        const val EXTRA_CORRECTED_URI = "corrected_uri"

        fun createIntent(context: android.content.Context, sourceUri: String): Intent {
            return Intent(context, ImageCorrectionActivity::class.java)
                .putExtra(EXTRA_SOURCE_URI, sourceUri)
        }
    }
}
