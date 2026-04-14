package com.example.namecardocr

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.textfield.TextInputEditText
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.example.namecardocr.data.db.AppDatabase
import com.example.namecardocr.data.entity.BusinessCardImage
import com.example.namecardocr.data.entity.Contact
import com.example.namecardocr.data.entity.Project
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var db: AppDatabase
    private lateinit var spinnerProjects: Spinner
    private lateinit var editSearch: TextInputEditText
    private lateinit var buttonOpenOcr: Button
    private lateinit var buttonOpenCreate: Button
    private lateinit var buttonOpenProjects: Button
    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: ContactAdapter

    private val projectDisplayNames = mutableListOf<String>()
    private val projectList = mutableListOf<Project>()
    private var selectedProjectId: Int? = null

    // DB から読み込んだ全アイテム（プロジェクトフィルター適用済み）
    private var allLoadedItems: List<ContactListItem> = emptyList()

    // 現在の検索クエリ
    private var searchQuery: String = ""

    // OCR用カメラ撮影の一時URI
    private var pendingOcrCameraUri: Uri? = null

    private val correctionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != RESULT_OK) return@registerForActivityResult
            val correctedUri = result.data
                ?.getStringExtra(ImageCorrectionActivity.EXTRA_CORRECTED_URI)
                ?.let(Uri::parse)
                ?: return@registerForActivityResult
            runOcrAndCreateContact(correctedUri)
        }

    // OCR追加: カメラで名刺を撮影するランチャー
    private val ocrCameraLauncher =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
            if (!success) return@registerForActivityResult
            val uri = pendingOcrCameraUri ?: return@registerForActivityResult
            openImageCorrection(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        db = AppDatabase.getDatabase(this)

        spinnerProjects    = findViewById(R.id.spinnerProjects)
        editSearch         = findViewById(R.id.editSearch)
        buttonOpenOcr      = findViewById(R.id.buttonOpenOcr)
        buttonOpenCreate   = findViewById(R.id.buttonOpenCreate)
        buttonOpenProjects = findViewById(R.id.buttonOpenProjects)
        recyclerView       = findViewById(R.id.recyclerView)

        adapter = ContactAdapter(
            items = emptyList(),
            onItemClick = { item -> openDetail(item.contact.id) },
            onDeleteClick = { item -> confirmDeleteContact(item) }
        )

        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter

        buttonOpenOcr.setOnClickListener {
            launchOcrCamera()
        }
        buttonOpenCreate.setOnClickListener {
            startActivity(Intent(this, ContactCreateActivity::class.java))
        }
        buttonOpenProjects.setOnClickListener {
            startActivity(Intent(this, ProjectManagementActivity::class.java))
        }

        // 検索フィールドのリアルタイムフィルタリング
        editSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                searchQuery = s?.toString()?.trim() ?: ""
                applyFilter()
            }
        })

        setupProjectSpinner()
    }

    override fun onResume() {
        super.onResume()
        setupProjectSpinner()
        loadContacts()
    }

    // ====================================================================
    // OCR追加
    // ====================================================================

    private fun launchOcrCamera() {
        val dir = File(getExternalFilesDir("Pictures"), "cards").also { it.mkdirs() }
        val file = File(dir, "ocr_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            this,
            "${packageName}.fileprovider",
            file
        )
        pendingOcrCameraUri = uri
        ocrCameraLauncher.launch(uri)
    }

    private fun openImageCorrection(uri: Uri) {
        val intent = ImageCorrectionActivity.createIntent(this, uri.toString())
        correctionLauncher.launch(intent)
    }

    private fun runOcrAndCreateContact(imageUri: Uri) {
        Toast.makeText(this, "OCR解析中...", Toast.LENGTH_SHORT).show()

        try {
            val inputImage = InputImage.fromFilePath(this, imageUri)
            val recognizer = TextRecognition.getClient(
                JapaneseTextRecognizerOptions.Builder().build()
            )

            recognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    val parsed = OcrParser.parseVisionText(visionText)

                    lifecycleScope.launch {
                        // OCR結果から連絡先を新規作成します
                        val contact = Contact(
                            nameKanji   = parsed.nameCandidate ?: "（名前未検出）",
                            nameKana    = null,
                            title       = parsed.titleCandidate,
                            companyName = parsed.companyCandidate,
                            companyUrl  = parsed.urlCandidate,
                            address     = parsed.addressCandidate,
                            email       = parsed.emailCandidate,
                            phone1      = parsed.phoneCandidates.getOrNull(0),
                            phone2      = parsed.phoneCandidates.getOrNull(1),
                            // phone3 は FAX番号を優先し、なければ電話番号3件目を使います
                            phone3      = parsed.faxCandidate ?: parsed.phoneCandidates.getOrNull(2),
                            memo        = null,
                            faceImagePath = null
                        )
                        val newId = db.contactDao().insert(contact).toInt()

                        // 名刺画像（表）として保存します
                        val card = BusinessCardImage(
                            contactId      = newId,
                            frontImagePath = imageUri.toString(),
                            backImagePath  = null,
                            ocrRawText     = parsed.rawText
                        )
                        db.businessCardImageDao().insert(card)

                        runOnUiThread {
                            Toast.makeText(
                                this@MainActivity,
                                "OCR完了。内容を確認してください",
                                Toast.LENGTH_SHORT
                            ).show()
                            // 詳細画面を開いて確認・修正できるようにします
                            openDetail(newId)
                        }
                    }
                }
                .addOnFailureListener {
                    Toast.makeText(this, "OCR解析に失敗しました", Toast.LENGTH_SHORT).show()
                }

        } catch (e: Exception) {
            Toast.makeText(this, "画像の読み込みに失敗しました", Toast.LENGTH_SHORT).show()
        }
    }

    // ====================================================================
    // プロジェクトスピナー
    // ====================================================================

    private fun setupProjectSpinner() {
        lifecycleScope.launch {
            val projects = db.projectDao().getAllProjects()

            runOnUiThread {
                projectList.clear()
                projectDisplayNames.clear()

                projectDisplayNames.add("すべて")
                projectList.addAll(projects)
                for (project in projects) {
                    projectDisplayNames.add(project.projectName)
                }

                val spinnerAdapter = ArrayAdapter(
                    this@MainActivity,
                    R.layout.spinner_selected_item,
                    projectDisplayNames
                )
                spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                spinnerProjects.adapter = spinnerAdapter

                spinnerProjects.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                        selectedProjectId = if (position == 0) null else projectList[position - 1].id
                        loadContacts()
                    }
                    override fun onNothingSelected(parent: AdapterView<*>?) {
                        selectedProjectId = null
                        loadContacts()
                    }
                }
            }
        }
    }

    // ====================================================================
    // 連絡先読み込み・フィルタリング
    // ====================================================================

    private fun loadContacts() {
        lifecycleScope.launch {
            val contacts: List<Contact> = if (selectedProjectId == null) {
                db.contactDao().getAllContacts()
            } else {
                val contactIds = db.contactProjectDao().getContactIdsByProjectId(selectedProjectId!!)
                if (contactIds.isEmpty()) emptyList()
                else db.contactDao().getContactsByIds(contactIds)
            }

            val allProjects = db.projectDao().getAllProjects()
            val items = mutableListOf<ContactListItem>()

            for (contact in contacts) {
                val projectIds = db.contactProjectDao().getProjectIdsByContactId(contact.id)
                val projectNames = allProjects
                    .filter { it.id in projectIds }
                    .map { it.projectName }
                items.add(ContactListItem(contact = contact, projectNames = projectNames))
            }

            runOnUiThread {
                allLoadedItems = items
                applyFilter()
            }
        }
    }

    // 現在の searchQuery で allLoadedItems をフィルタリングして adapter に渡します
    private fun applyFilter() {
        val filtered = if (searchQuery.isBlank()) {
            allLoadedItems
        } else {
            val q = searchQuery.lowercase()
            allLoadedItems.filter { item ->
                val c = item.contact
                listOfNotNull(
                    c.nameKanji,
                    c.nameKana,
                    c.companyName,
                    c.title,
                    c.email,
                    c.phone1,
                    c.phone2,
                    c.phone3,
                    c.address,
                    c.memo,
                    c.companyUrl
                ).any { it.lowercase().contains(q) }
            }
        }
        adapter.updateData(filtered)
    }

    // ====================================================================
    // 連絡先操作
    // ====================================================================

    private fun openDetail(contactId: Int) {
        val intent = Intent(this, ContactDetailActivity::class.java)
        intent.putExtra("contact_id", contactId)
        startActivity(intent)
    }

    private fun confirmDeleteContact(item: ContactListItem) {
        AlertDialog.Builder(this)
            .setTitle("連絡先を削除")
            .setMessage("${item.contact.nameKanji} を削除しますか？")
            .setNegativeButton("キャンセル", null)
            .setPositiveButton("削除") { _, _ -> deleteContact(item.contact) }
            .show()
    }

    private fun deleteContact(contact: Contact) {
        lifecycleScope.launch {
            db.contactProjectDao().deleteAllByContactId(contact.id)
            db.businessCardImageDao().deleteByContactId(contact.id)
            db.contactDao().delete(contact)

            runOnUiThread {
                Toast.makeText(this@MainActivity, "連絡先を削除しました", Toast.LENGTH_SHORT).show()
                loadContacts()
            }
        }
    }
}
