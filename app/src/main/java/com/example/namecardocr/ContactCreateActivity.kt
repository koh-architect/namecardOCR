package com.example.namecardocr

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import androidx.viewpager2.widget.ViewPager2
import com.example.namecardocr.data.db.AppDatabase
import com.example.namecardocr.data.entity.BusinessCardImage
import com.example.namecardocr.data.entity.Contact
import kotlinx.coroutines.launch
import java.io.File

class ContactCreateActivity : AppCompatActivity() {

    private lateinit var db: AppDatabase

    private lateinit var imageFace: ImageView
    private lateinit var buttonSelectFace: Button

    private lateinit var editNameKanji: EditText
    private lateinit var editTitle: EditText
    private lateinit var editCompany: EditText
    private lateinit var editEmail: EditText
    private lateinit var editPhone1: EditText
    private lateinit var editPhone2: EditText
    private lateinit var editPhone3: EditText
    private lateinit var editAddress: EditText
    private lateinit var editMemo: EditText

    private lateinit var editCompanyUrl: EditText
    private lateinit var buttonSaveContact: Button

    // 名刺UI
    private lateinit var viewPagerBusinessCards: ViewPager2
    private lateinit var textCurrentCardSide: TextView
    private lateinit var buttonCardCamera: Button
    private lateinit var buttonCardLibrary: Button
    private lateinit var buttonCardDelete: Button

    private lateinit var adapter: BusinessCardPagerAdapter

    private var selectedFaceImagePath: String? = null

    private var frontImagePath: String? = null
    private var backImagePath: String? = null

    private var pendingSideIndex = 0
    private var pendingCameraUri: Uri? = null

    private val correctionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != RESULT_OK) return@registerForActivityResult
            val correctedPath = result.data
                ?.getStringExtra(ImageCorrectionActivity.EXTRA_CORRECTED_URI)
                ?: return@registerForActivityResult
            saveCardImage(correctedPath)
        }

    private val openDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri == null) return@registerForActivityResult

            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )

            openImageCorrection(uri)
        }

    private val takePictureLauncher =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
            if (!success) return@registerForActivityResult
            val uri = pendingCameraUri ?: return@registerForActivityResult
            openImageCorrection(uri)
        }

    private val openFaceLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@registerForActivityResult
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            selectedFaceImagePath = uri.toString()
            imageFace.setImageURI(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_contact_create)

        db = AppDatabase.getDatabase(this)

        // findViewById
        imageFace = findViewById(R.id.imageFace)
        buttonSelectFace = findViewById(R.id.buttonSelectFace)
        editCompanyUrl = findViewById(R.id.editCompanyUrl)
        editNameKanji = findViewById(R.id.editNameKanji)
        editTitle = findViewById(R.id.editTitle)
        editCompany = findViewById(R.id.editCompany)
        editEmail = findViewById(R.id.editEmail)
        editPhone1 = findViewById(R.id.editPhone1)
        editPhone2 = findViewById(R.id.editPhone2)
        editPhone3 = findViewById(R.id.editPhone3)
        editAddress = findViewById(R.id.editAddress)
        editMemo = findViewById(R.id.editMemo)

        buttonSaveContact = findViewById(R.id.buttonSaveContact)

        viewPagerBusinessCards = findViewById(R.id.viewPagerBusinessCards)
        textCurrentCardSide = findViewById(R.id.textCurrentCardSide)
        buttonCardCamera = findViewById(R.id.buttonCardCamera)
        buttonCardLibrary = findViewById(R.id.buttonCardLibrary)
        buttonCardDelete = findViewById(R.id.buttonCardDelete)

        adapter = BusinessCardPagerAdapter(
            mutableListOf(null, null)
        ) { _, path ->
            if (!path.isNullOrBlank()) {
                val intent = Intent(this, ImagePreviewActivity::class.java)
                intent.putExtra("image_path", path)
                startActivity(intent)
            }
        }

        viewPagerBusinessCards.adapter = adapter

        viewPagerBusinessCards.registerOnPageChangeCallback(object :
            ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                textCurrentCardSide.text = if (position == 0) "表" else "裏"
            }
        })

        buttonSelectFace.setOnClickListener {
            openFaceLauncher.launch(arrayOf("image/*"))
        }

        buttonCardLibrary.setOnClickListener {
            pendingSideIndex = viewPagerBusinessCards.currentItem
            openDocumentLauncher.launch(arrayOf("image/*"))
        }

        buttonCardCamera.setOnClickListener {
            pendingSideIndex = viewPagerBusinessCards.currentItem
            launchCamera()
        }

        buttonCardDelete.setOnClickListener {
            if (viewPagerBusinessCards.currentItem == 0) {
                frontImagePath = null
                adapter.updateImage(0, null)
            } else {
                backImagePath = null
                adapter.updateImage(1, null)
            }
        }

        buttonSaveContact.setOnClickListener {
            saveContact()
        }
    }

    private fun saveCardImage(path: String) {
        if (pendingSideIndex == 0) {
            frontImagePath = path
        } else {
            backImagePath = path
        }
        adapter.updateImage(pendingSideIndex, path)
    }

    private fun openImageCorrection(uri: Uri) {
        val intent = ImageCorrectionActivity.createIntent(this, uri.toString())
        correctionLauncher.launch(intent)
    }

    private fun launchCamera() {
        val dir = File(getExternalFilesDir("Pictures"), "cards")
        if (!dir.exists()) dir.mkdirs()

        val file = File(dir, "tmp_${System.currentTimeMillis()}.jpg")

        val uri = FileProvider.getUriForFile(
            this,
            "com.example.namecardocr.fileprovider",
            file
        )

        pendingCameraUri = uri
        takePictureLauncher.launch(uri)
    }

    private fun blankToNull(text: String): String? {
        val t = text.trim()
        return if (t.isBlank()) null else t
    }

    private fun saveContact() {
        lifecycleScope.launch {
            val name = editNameKanji.text.toString().trim()
            if (name.isBlank()) return@launch

            val contact = Contact(
                nameKanji = name,
                nameKana = null,
                title = blankToNull(editTitle.text.toString()),
                companyName = blankToNull(editCompany.text.toString()),
                address = blankToNull(editAddress.text.toString()),
                companyUrl = blankToNull(editCompanyUrl.text.toString()),
                email = blankToNull(editEmail.text.toString()),
                phone1 = blankToNull(editPhone1.text.toString()),
                phone2 = blankToNull(editPhone2.text.toString()),
                phone3 = blankToNull(editPhone3.text.toString()),
                memo = blankToNull(editMemo.text.toString()),
                faceImagePath = selectedFaceImagePath)


            val newId = db.contactDao().insert(contact).toInt()

            if (frontImagePath != null || backImagePath != null) {
                val card = BusinessCardImage(
                    contactId = newId,
                    frontImagePath = frontImagePath,
                    backImagePath = backImagePath
                )
                db.businessCardImageDao().insert(card)
            }

            runOnUiThread {
                Toast.makeText(this@ContactCreateActivity, "保存しました", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }
}
