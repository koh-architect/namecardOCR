package com.example.namecardocr

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import androidx.viewpager2.widget.ViewPager2
import com.example.namecardocr.data.db.AppDatabase
import com.example.namecardocr.data.entity.BusinessCardImage
import com.example.namecardocr.data.entity.Contact
import com.example.namecardocr.data.entity.ContactProjectCrossRef
import com.example.namecardocr.data.entity.Project
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import kotlinx.coroutines.launch
import java.io.File

class ContactDetailActivity : AppCompatActivity() {

    // データベース本体です
    private lateinit var db: AppDatabase

    // 顔写真UIです
    private lateinit var imageFace: ImageView
    private lateinit var buttonSelectFace: Button

    // 基本情報入力欄です
    private lateinit var editNameKanji: EditText
    private lateinit var editNameKana: EditText
    private lateinit var editTitle: EditText
    private lateinit var editCompany: EditText
    private lateinit var editCompanyUrl: EditText
    private lateinit var editEmail: EditText
    private lateinit var editPhone1: EditText
    private lateinit var editPhone2: EditText
    private lateinit var editPhone3: EditText
    private lateinit var editAddress: EditText
    private lateinit var editMemo: EditText

    // 基本情報系ボタンです
    private lateinit var buttonSaveBasicInfo: Button
    private lateinit var buttonOpenCompanyUrl: Button

    // OCR UIです
    private lateinit var buttonRunOcr: Button
    private lateinit var textOcrResult: TextView

    // プロジェクト紐付けUIです
    private lateinit var layoutProjectCheckboxes: LinearLayout
    private lateinit var buttonSaveProjects: Button

    // 名刺画像UIです
    private lateinit var viewPagerBusinessCards: ViewPager2
    private lateinit var textCurrentCardSide: TextView
    private lateinit var buttonCardCamera: Button
    private lateinit var buttonCardLibrary: Button
    private lateinit var buttonCardDelete: Button

    // ViewPager2用アダプタです
    private lateinit var businessCardPagerAdapter: BusinessCardPagerAdapter

    // 現在開いている連絡先IDです
    private var contactId: Int = -1

    // 現在の連絡先データです
    private var currentContact: Contact? = null

    // 現在の名刺画像レコードです
    private var currentBusinessCardImage: BusinessCardImage? = null

    // 全プロジェクト一覧です
    private var allProjects: List<Project> = emptyList()

    // 動的に生成したチェックボックス一覧です
    private val projectCheckBoxes = mutableListOf<CheckBox>()

    // 今操作している名刺面です
    // 0 = 表、1 = 裏
    private var pendingCardSideIndex: Int = 0

    // カメラ保存先URIです
    private var pendingCameraImageUri: Uri? = null

    private val correctionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != RESULT_OK) return@registerForActivityResult
            val correctedPath = result.data
                ?.getStringExtra(ImageCorrectionActivity.EXTRA_CORRECTED_URI)
                ?: return@registerForActivityResult
            saveBusinessCardImageForCurrentSide(correctedPath)
        }

    // 名刺画像をライブラリから選ぶランチャーです
    private val openDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri == null) return@registerForActivityResult

            // URIの読み取り権限を保持します
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )

            openImageCorrection(uri)
        }

    // カメラ撮影ランチャーです
    private val takePictureLauncher =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { success: Boolean ->
            if (!success) return@registerForActivityResult

            val uri = pendingCameraImageUri ?: return@registerForActivityResult

            openImageCorrection(uri)
        }

    // 顔写真をライブラリから選ぶランチャーです
    private val openFaceDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri == null) return@registerForActivityResult

            // URIの読み取り権限を保持します
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )

            // 顔写真を保存します
            saveFaceImage(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_contact_detail)

        // DB初期化です
        db = AppDatabase.getDatabase(this)

        // -----------------------------
        // まず findViewById を全部行います
        // -----------------------------

        imageFace = findViewById(R.id.imageFace)
        buttonSelectFace = findViewById(R.id.buttonSelectFace)

        editNameKanji = findViewById(R.id.editNameKanji)
        editNameKana = findViewById(R.id.editNameKana)
        editTitle = findViewById(R.id.editTitle)
        editCompany = findViewById(R.id.editCompany)
        editCompanyUrl = findViewById(R.id.editCompanyUrl)
        editEmail = findViewById(R.id.editEmail)
        editPhone1 = findViewById(R.id.editPhone1)
        editPhone2 = findViewById(R.id.editPhone2)
        editPhone3 = findViewById(R.id.editPhone3)
        editAddress = findViewById(R.id.editAddress)
        editMemo = findViewById(R.id.editMemo)

        buttonSaveBasicInfo = findViewById(R.id.buttonSaveBasicInfo)
        buttonOpenCompanyUrl = findViewById(R.id.buttonOpenCompanyUrl)

        buttonRunOcr = findViewById(R.id.buttonRunOcr)
        textOcrResult = findViewById(R.id.textOcrResult)

        layoutProjectCheckboxes = findViewById(R.id.layoutProjectCheckboxes)
        buttonSaveProjects = findViewById(R.id.buttonSaveProjects)

        viewPagerBusinessCards = findViewById(R.id.viewPagerBusinessCards)
        textCurrentCardSide = findViewById(R.id.textCurrentCardSide)
        buttonCardCamera = findViewById(R.id.buttonCardCamera)
        buttonCardLibrary = findViewById(R.id.buttonCardLibrary)
        buttonCardDelete = findViewById(R.id.buttonCardDelete)

        // 連絡先IDを受け取ります
        contactId = intent.getIntExtra("contact_id", -1)

        if (contactId == -1) {
            Toast.makeText(this, "連絡先IDが不正です", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        // -----------------------------
        // ViewPager2初期化
        // -----------------------------

        businessCardPagerAdapter = BusinessCardPagerAdapter(
            imagePaths = mutableListOf(null, null),
            onImageClick = { _, imagePath ->
                if (!imagePath.isNullOrBlank()) {
                    openImagePreview(imagePath)
                }
            }
        )

        viewPagerBusinessCards.adapter = businessCardPagerAdapter

        viewPagerBusinessCards.registerOnPageChangeCallback(
            object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    textCurrentCardSide.text = if (position == 0) "表" else "裏"
                }
            }
        )

        // -----------------------------
        // データ読み込み
        // -----------------------------

        loadContact()
        loadProjectsForContact()

        // ViewPager2描画後に読み込むと安定します
        viewPagerBusinessCards.post {
            loadBusinessCardImages()
        }

        // -----------------------------
        // ボタン処理
        // -----------------------------

        buttonSelectFace.setOnClickListener {
            openFaceDocumentLauncher.launch(arrayOf("image/*"))
        }

        buttonSaveBasicInfo.setOnClickListener {
            saveBasicInfo()
        }

        buttonOpenCompanyUrl.setOnClickListener {
            openCompanyUrl()
        }

        buttonRunOcr.setOnClickListener {
            runOcrForCurrentSide()
        }

        buttonSaveProjects.setOnClickListener {
            saveProjectLinks()
        }

        buttonCardLibrary.setOnClickListener {
            pendingCardSideIndex = viewPagerBusinessCards.currentItem
            openDocumentLauncher.launch(arrayOf("image/*"))
        }

        buttonCardCamera.setOnClickListener {
            pendingCardSideIndex = viewPagerBusinessCards.currentItem
            launchCameraForCurrentSide()
        }

        buttonCardDelete.setOnClickListener {
            deleteBusinessCardImageForCurrentSide()
        }
    }

    private fun openImageCorrection(uri: Uri) {
        val intent = ImageCorrectionActivity.createIntent(this, uri.toString())
        correctionLauncher.launch(intent)
    }

    // Contact を読み込んで画面に反映する関数です
    private fun loadContact() {
        lifecycleScope.launch {
            val contact = db.contactDao().getContactById(contactId)

            if (contact == null) {
                runOnUiThread {
                    Toast.makeText(this@ContactDetailActivity, "連絡先が見つかりません", Toast.LENGTH_SHORT).show()
                    finish()
                }
                return@launch
            }

            currentContact = contact

            runOnUiThread {
                bindContact(contact)
            }
        }
    }

    // Contact の内容をUIへ流し込む関数です
    private fun bindContact(contact: Contact) {
        if (!contact.faceImagePath.isNullOrBlank()) {
            imageFace.setImageURI(Uri.parse(contact.faceImagePath))
        } else {
            imageFace.setImageResource(android.R.drawable.ic_menu_camera)
        }

        editNameKanji.setText(contact.nameKanji)
        editNameKana.setText(contact.nameKana ?: "")
        editTitle.setText(contact.title ?: "")
        editCompany.setText(contact.companyName ?: "")
        editCompanyUrl.setText(contact.companyUrl ?: "")
        editEmail.setText(contact.email ?: "")
        editPhone1.setText(contact.phone1 ?: "")
        editPhone2.setText(contact.phone2 ?: "")
        editPhone3.setText(contact.phone3 ?: "")
        editAddress.setText(contact.address ?: "")
        editMemo.setText(contact.memo ?: "")
    }

    // 空文字なら null を返す関数です
    private fun blankToNull(text: String): String? {
        val trimmed = text.trim()
        return if (trimmed.isBlank()) null else trimmed
    }

    // 基本情報を保存する関数です
    private fun saveBasicInfo() {
        lifecycleScope.launch {
            val contact = currentContact ?: return@launch
            val nameKanji = editNameKanji.text.toString().trim()

            if (nameKanji.isBlank()) {
                runOnUiThread {
                    Toast.makeText(this@ContactDetailActivity, "名前（漢字）を入力してください", Toast.LENGTH_SHORT).show()
                }
                return@launch
            }

            val updatedContact = contact.copy(
                nameKanji = nameKanji,
                nameKana = blankToNull(editNameKana.text.toString()),
                title = blankToNull(editTitle.text.toString()),
                companyName = blankToNull(editCompany.text.toString()),
                companyUrl = blankToNull(editCompanyUrl.text.toString()),
                email = blankToNull(editEmail.text.toString()),
                phone1 = blankToNull(editPhone1.text.toString()),
                phone2 = blankToNull(editPhone2.text.toString()),
                phone3 = blankToNull(editPhone3.text.toString()),
                address = blankToNull(editAddress.text.toString()),
                memo = blankToNull(editMemo.text.toString()),
                updatedAt = System.currentTimeMillis()
            )

            db.contactDao().update(updatedContact)
            currentContact = updatedContact

            runOnUiThread {
                Toast.makeText(this@ContactDetailActivity, "基本情報を保存しました", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // 顔写真を保存する関数です
    private fun saveFaceImage(uri: Uri) {
        lifecycleScope.launch {
            val contact = currentContact ?: return@launch

            val updatedContact = contact.copy(
                faceImagePath = uri.toString(),
                updatedAt = System.currentTimeMillis()
            )

            db.contactDao().update(updatedContact)
            currentContact = updatedContact

            runOnUiThread {
                bindContact(updatedContact)
                Toast.makeText(this@ContactDetailActivity, "顔写真を保存しました", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // 全プロジェクト一覧と現在の連絡先に紐付くプロジェクトIDを読み込む関数です
    private fun loadProjectsForContact() {
        lifecycleScope.launch {
            val projects = db.projectDao().getAllProjects()
            val linkedProjectIds = db.contactProjectDao().getProjectIdsByContactId(contactId)

            allProjects = projects

            runOnUiThread {
                showProjectCheckboxes(projects, linkedProjectIds)
            }
        }
    }

    // プロジェクト一覧をチェックボックスとして画面に並べる関数です
    private fun showProjectCheckboxes(projects: List<Project>, linkedProjectIds: List<Int>) {
        layoutProjectCheckboxes.removeAllViews()
        projectCheckBoxes.clear()

        if (projects.isEmpty()) {
            val textView = TextView(this)
            textView.text = "まだプロジェクトが登録されていません"
            layoutProjectCheckboxes.addView(textView)
            return
        }

        for (project in projects) {
            val checkBox = CheckBox(this)

            val addressText = if (project.address.isNullOrBlank()) {
                ""
            } else {
                " / ${project.address}"
            }

            checkBox.text = project.projectName + addressText
            checkBox.tag = project.id
            checkBox.isChecked = linkedProjectIds.contains(project.id)
            checkBox.setPadding(0, 8, 0, 8)

            layoutProjectCheckboxes.addView(checkBox)
            projectCheckBoxes.add(checkBox)
        }
    }

    // チェック状態をDBへ保存する関数です
    private fun saveProjectLinks() {
        lifecycleScope.launch {
            db.contactProjectDao().deleteAllByContactId(contactId)

            for (checkBox in projectCheckBoxes) {
                if (!checkBox.isChecked) continue

                val projectId = checkBox.tag as Int

                val crossRef = ContactProjectCrossRef(
                    contactId = contactId,
                    projectId = projectId
                )

                db.contactProjectDao().insert(crossRef)
            }

            runOnUiThread {
                Toast.makeText(this@ContactDetailActivity, "プロジェクト紐付けを保存しました", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // 名刺画像レコードを読み込む関数です
    private fun loadBusinessCardImages() {
        lifecycleScope.launch {
            val item = db.businessCardImageDao().getByContactId(contactId)
            currentBusinessCardImage = item

            val front = item?.frontImagePath
            val back = item?.backImagePath

            runOnUiThread {
                if (::businessCardPagerAdapter.isInitialized) {
                    businessCardPagerAdapter.updateImage(0, front)
                    businessCardPagerAdapter.updateImage(1, back)
                }
            }
        }
    }

    // 現在の面に画像を保存する関数です
    private fun saveBusinessCardImageForCurrentSide(imagePath: String) {
        lifecycleScope.launch {
            val current = currentBusinessCardImage

            if (current == null) {
                val newItem = if (pendingCardSideIndex == 0) {
                    BusinessCardImage(
                        contactId = contactId,
                        frontImagePath = imagePath,
                        backImagePath = null
                    )
                } else {
                    BusinessCardImage(
                        contactId = contactId,
                        frontImagePath = null,
                        backImagePath = imagePath
                    )
                }

                db.businessCardImageDao().insert(newItem)
            } else {
                val updated = if (pendingCardSideIndex == 0) {
                    current.copy(
                        frontImagePath = imagePath,
                        updatedAt = System.currentTimeMillis()
                    )
                } else {
                    current.copy(
                        backImagePath = imagePath,
                        updatedAt = System.currentTimeMillis()
                    )
                }

                db.businessCardImageDao().update(updated)
            }

            loadBusinessCardImages()

            runOnUiThread {
                Toast.makeText(this@ContactDetailActivity, "名刺画像を保存しました", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // 現在の面の画像を削除する関数です
    private fun deleteBusinessCardImageForCurrentSide() {
        lifecycleScope.launch {
            val current = currentBusinessCardImage ?: return@launch

            val updated = if (viewPagerBusinessCards.currentItem == 0) {
                current.copy(
                    frontImagePath = null,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                current.copy(
                    backImagePath = null,
                    updatedAt = System.currentTimeMillis()
                )
            }

            db.businessCardImageDao().update(updated)
            currentBusinessCardImage = updated

            runOnUiThread {
                businessCardPagerAdapter.updateImage(viewPagerBusinessCards.currentItem, null)
                Toast.makeText(this@ContactDetailActivity, "名刺画像を削除しました", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // 画像を全画面プレビューする関数です
    private fun openImagePreview(imagePath: String) {
        val intent = Intent(this, ImagePreviewActivity::class.java)
        intent.putExtra("image_path", imagePath)
        startActivity(intent)
    }

    // 現在の面のためにカメラを起動する関数です
    private fun launchCameraForCurrentSide() {
        val picturesDir = File(getExternalFilesDir("Pictures"), "business_cards")
        if (!picturesDir.exists()) {
            picturesDir.mkdirs()
        }

        val fileName = if (pendingCardSideIndex == 0) {
            "contact_${contactId}_front_${System.currentTimeMillis()}.jpg"
        } else {
            "contact_${contactId}_back_${System.currentTimeMillis()}.jpg"
        }

        val imageFile = File(picturesDir, fileName)

        val uri = FileProvider.getUriForFile(
            this,
            "com.example.namecardocr.fileprovider",
            imageFile
        )

        pendingCameraImageUri = uri
        takePictureLauncher.launch(uri)
    }

    // 会社URLをブラウザで開く関数です
    private fun openCompanyUrl() {
        val rawUrl = editCompanyUrl.text.toString().trim()

        if (rawUrl.isBlank()) {
            Toast.makeText(this, "会社URLが未入力です", Toast.LENGTH_SHORT).show()
            return
        }

        val normalizedUrl = if (
            rawUrl.startsWith("http://") || rawUrl.startsWith("https://")
        ) {
            rawUrl
        } else {
            "https://$rawUrl"
        }

        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalizedUrl))
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "URLを開けませんでした", Toast.LENGTH_SHORT).show()
        }
    }

    // 現在表示中の面に対して OCR を実行する関数です
    private fun runOcrForCurrentSide() {
        val currentSide = viewPagerBusinessCards.currentItem

        val imagePath = if (currentSide == 0) {
            currentBusinessCardImage?.frontImagePath
        } else {
            currentBusinessCardImage?.backImagePath
        }

        if (imagePath.isNullOrBlank()) {
            Toast.makeText(this, "この面には画像がありません", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val uri = Uri.parse(imagePath)
            val inputImage = InputImage.fromFilePath(this, uri)

            val recognizer = TextRecognition.getClient(
                JapaneseTextRecognizerOptions.Builder().build()
            )

            recognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    // OCR結果をルールベース補正つきで解析します
                    val parsed = OcrParser.parseVisionText(visionText)

                    // 見やすい要約を表示します
                    textOcrResult.text = buildOcrSummaryText(parsed)

                    // 候補を入力欄へ反映します
                    applyOcrCandidates(parsed)

                    // OCR全文を保存します
                    saveOcrRawText(parsed.rawText)

                    Toast.makeText(this, "OCRを実行しました", Toast.LENGTH_SHORT).show()
                }
                .addOnFailureListener {
                    Toast.makeText(this, "OCRに失敗しました", Toast.LENGTH_SHORT).show()
                }

        } catch (e: Exception) {
            Toast.makeText(this, "OCR画像の読み込みに失敗しました", Toast.LENGTH_SHORT).show()
        }
    }

    // OCR結果を見やすい文章にまとめる関数です
    private fun buildOcrSummaryText(parsed: OcrParseResult): String {
        val lines = mutableListOf<String>()

        lines.add("検出候補")
        lines.add("名前: ${parsed.nameCandidate ?: "未検出"}")
        lines.add("会社: ${parsed.companyCandidate ?: "未検出"}")
        lines.add("役職: ${parsed.titleCandidate ?: "未検出"}")
        lines.add("メール: ${parsed.emailCandidate ?: "未検出"}")
        lines.add(
            if (parsed.phoneCandidates.isEmpty()) "電話: 未検出"
            else "電話: ${parsed.phoneCandidates.joinToString(" / ")}"
        )
        lines.add("FAX: ${parsed.faxCandidate ?: "未検出"}")
        lines.add("URL: ${parsed.urlCandidate ?: "未検出"}")
        lines.add("住所: ${parsed.addressCandidate ?: "未検出"}")
        lines.add("")
        lines.add("OCR全文")
        lines.add(parsed.rawText.ifBlank { "文字を認識できませんでした" })

        return lines.joinToString("\n")
    }

    // OCR候補を入力欄へ反映する関数です
    private fun applyOcrCandidates(parsed: OcrParseResult) {
        if (editNameKanji.text.toString().trim().isBlank() && parsed.nameCandidate != null) {
            editNameKanji.setText(parsed.nameCandidate)
        }

        if (editCompany.text.toString().trim().isBlank() && parsed.companyCandidate != null) {
            editCompany.setText(parsed.companyCandidate)
        }

        if (editTitle.text.toString().trim().isBlank() && parsed.titleCandidate != null) {
            editTitle.setText(parsed.titleCandidate)
        }

        if (editEmail.text.toString().trim().isBlank() && parsed.emailCandidate != null) {
            editEmail.setText(parsed.emailCandidate)
        }

        if (editPhone1.text.toString().trim().isBlank() && parsed.phoneCandidates.isNotEmpty()) {
            editPhone1.setText(parsed.phoneCandidates[0])
        }

        if (editPhone2.text.toString().trim().isBlank() && parsed.phoneCandidates.size >= 2) {
            editPhone2.setText(parsed.phoneCandidates[1])
        }

        // phone3 は FAX番号を優先し、なければ電話番号3件目を使います
        if (editPhone3.text.toString().trim().isBlank()) {
            val phone3Value = parsed.faxCandidate ?: parsed.phoneCandidates.getOrNull(2)
            if (phone3Value != null) editPhone3.setText(phone3Value)
        }

        if (editCompanyUrl.text.toString().trim().isBlank() && parsed.urlCandidate != null) {
            editCompanyUrl.setText(parsed.urlCandidate)
        }
        if (editAddress.text.toString().trim().isBlank() && parsed.addressCandidate != null) {
            editAddress.setText(parsed.addressCandidate)
        }
    }

    // OCR全文をDBへ保存する関数です
    private fun saveOcrRawText(fullText: String) {
        lifecycleScope.launch {
            val current = currentBusinessCardImage ?: return@launch

            val updated = current.copy(
                ocrRawText = fullText,
                updatedAt = System.currentTimeMillis()
            )

            db.businessCardImageDao().update(updated)
            currentBusinessCardImage = updated
        }
    }
}
