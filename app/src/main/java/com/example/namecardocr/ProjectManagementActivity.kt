package com.example.namecardocr

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.namecardocr.data.db.AppDatabase
import com.example.namecardocr.data.entity.Project
import kotlinx.coroutines.launch

class ProjectManagementActivity : AppCompatActivity() {

    private lateinit var db: AppDatabase
    private lateinit var backupManager: BackupManager

    private lateinit var layoutFormHeader: LinearLayout
    private lateinit var layoutFormContent: LinearLayout
    private lateinit var textFormChevron: TextView
    private lateinit var editProjectName: EditText
    private lateinit var editProjectAddress: EditText
    private lateinit var editProjectNote: EditText
    private lateinit var buttonSaveProject: Button
    private lateinit var recyclerViewProjects: RecyclerView
    private lateinit var adapter: ProjectAdapter

    // 今編集中の Project。nullなら新規作成モードです
    private var editingProject: Project? = null

    // フォームの展開状態
    private var isFormExpanded = false

    // インポート用ファイルピッカー（ZIP）
    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            confirmImport(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_project_management)

        db = AppDatabase.getDatabase(this)
        backupManager = BackupManager(this, db)

        layoutFormHeader  = findViewById(R.id.layoutFormHeader)
        layoutFormContent = findViewById(R.id.layoutFormContent)
        textFormChevron   = findViewById(R.id.textFormChevron)
        editProjectName   = findViewById(R.id.editProjectName)
        editProjectAddress = findViewById(R.id.editProjectAddress)
        editProjectNote   = findViewById(R.id.editProjectNote)
        buttonSaveProject = findViewById(R.id.buttonSaveProject)
        recyclerViewProjects = findViewById(R.id.recyclerViewProjects)

        layoutFormHeader.setOnClickListener { toggleForm() }

        adapter = ProjectAdapter(
            projects = emptyList(),
            onEditClick = { project ->
                startEditProject(project)
            },
            onDeleteClick = { project ->
                confirmDeleteProjectStep1(project)
            }
        )

        recyclerViewProjects.layoutManager = LinearLayoutManager(this)
        recyclerViewProjects.adapter = adapter

        loadProjects()

        buttonSaveProject.setOnClickListener {
            saveOrUpdateProject()
        }

        // バックアップのエクスポートボタン
        findViewById<Button>(R.id.buttonExportBackup).setOnClickListener {
            exportBackup()
        }

        // バックアップのインポートボタン
        findViewById<Button>(R.id.buttonImportBackup).setOnClickListener {
            importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
        }
    }

    // ====================================================================
    // フォーム折りたたみ
    // ====================================================================

    private fun toggleForm() {
        isFormExpanded = !isFormExpanded
        layoutFormContent.visibility = if (isFormExpanded) View.VISIBLE else View.GONE
        // chevron をアニメーションで回転します（展開: 180°、折りたたみ: 0°）
        textFormChevron.animate()
            .rotation(if (isFormExpanded) 180f else 0f)
            .setDuration(200)
            .start()
    }

    private fun expandForm() {
        if (!isFormExpanded) toggleForm()
    }

    // ====================================================================
    // バックアップ
    // ====================================================================

    private fun exportBackup() {
        lifecycleScope.launch {
            try {
                val uri = backupManager.exportToZip()

                // OSネイティブの共有シートを起動します
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/zip"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "名刺帳バックアップ")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                runOnUiThread {
                    startActivity(Intent.createChooser(shareIntent, "バックアップを共有"))
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(
                        this@ProjectManagementActivity,
                        "エクスポートに失敗しました: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    // インポート前の確認ダイアログ（既存データが全て消えるため）
    private fun confirmImport(uri: Uri) {
        AlertDialog.Builder(this)
            .setTitle("バックアップから復元")
            .setMessage("現在のデータは全て削除されてバックアップデータに置き換えられます。\n\nよろしいですか？")
            .setNegativeButton("キャンセル", null)
            .setPositiveButton("復元する") { _, _ ->
                doImport(uri)
            }
            .show()
    }

    private fun doImport(uri: Uri) {
        lifecycleScope.launch {
            try {
                val (contactCount, projectCount) = backupManager.importFromZip(uri)

                runOnUiThread {
                    Toast.makeText(
                        this@ProjectManagementActivity,
                        "復元完了: 連絡先 $contactCount 件、プロジェクト $projectCount 件",
                        Toast.LENGTH_LONG
                    ).show()
                    clearForm()
                    loadProjects()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(
                        this@ProjectManagementActivity,
                        "インポートに失敗しました: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    // ====================================================================
    // プロジェクト CRUD
    // ====================================================================

    private fun loadProjects() {
        lifecycleScope.launch {
            val list = db.projectDao().getAllProjects()

            runOnUiThread {
                adapter.updateData(list)
            }
        }
    }

    private fun startEditProject(project: Project) {
        editingProject = project

        editProjectName.setText(project.projectName)
        editProjectAddress.setText(project.address ?: "")
        editProjectNote.setText(project.note ?: "")

        // 編集開始時はフォームを自動展開します
        expandForm()
        Toast.makeText(this, "編集モードです", Toast.LENGTH_SHORT).show()
    }

    private fun clearForm() {
        editingProject = null
        editProjectName.setText("")
        editProjectAddress.setText("")
        editProjectNote.setText("")
    }

    private fun saveOrUpdateProject() {
        val projectName = editProjectName.text.toString().trim()
        val address = editProjectAddress.text.toString().trim()
        val note = editProjectNote.text.toString().trim()

        if (projectName.isBlank()) {
            Toast.makeText(this, "プロジェクト名を入力してください", Toast.LENGTH_SHORT).show()
            return
        }

        lifecycleScope.launch {
            val current = editingProject

            if (current == null) {
                val project = Project(
                    projectName = projectName,
                    address = if (address.isBlank()) null else address,
                    note = if (note.isBlank()) null else note
                )
                db.projectDao().insert(project)

                runOnUiThread {
                    Toast.makeText(this@ProjectManagementActivity, "プロジェクトを保存しました", Toast.LENGTH_SHORT).show()
                    clearForm()
                    loadProjects()
                }
            } else {
                val updated = current.copy(
                    projectName = projectName,
                    address = if (address.isBlank()) null else address,
                    note = if (note.isBlank()) null else note,
                    updatedAt = System.currentTimeMillis()
                )

                db.projectDao().update(updated)

                runOnUiThread {
                    Toast.makeText(this@ProjectManagementActivity, "プロジェクトを更新しました", Toast.LENGTH_SHORT).show()
                    clearForm()
                    loadProjects()
                }
            }
        }
    }

    // 1回目の確認です
    private fun confirmDeleteProjectStep1(project: Project) {
        AlertDialog.Builder(this)
            .setTitle("削除確認 1/3")
            .setMessage("本当に「${project.projectName}」を削除しますか？")
            .setNegativeButton("キャンセル", null)
            .setPositiveButton("はい") { _, _ ->
                confirmDeleteProjectStep2(project)
            }
            .show()
    }

    // 2回目の確認です
    private fun confirmDeleteProjectStep2(project: Project) {
        AlertDialog.Builder(this)
            .setTitle("削除確認 2/3")
            .setMessage("このプロジェクトを削除すると、関連する紐付けも解除されます。本当に続けますか？")
            .setNegativeButton("キャンセル", null)
            .setPositiveButton("続ける") { _, _ ->
                confirmDeleteProjectStep3(project)
            }
            .show()
    }

    // 3回目の確認です
    private fun confirmDeleteProjectStep3(project: Project) {
        AlertDialog.Builder(this)
            .setTitle("削除確認 3/3")
            .setMessage("最終確認です。「${project.projectName}」を削除してよいですか？")
            .setNegativeButton("キャンセル", null)
            .setPositiveButton("削除する") { _, _ ->
                deleteProject(project)
            }
            .show()
    }

    private fun deleteProject(project: Project) {
        lifecycleScope.launch {
            // 先に紐付けを消します
            db.contactProjectDao().deleteAllByProjectId(project.id)

            // そのあとプロジェクト本体を削除します
            db.projectDao().delete(project)

            runOnUiThread {
                if (editingProject?.id == project.id) {
                    clearForm()
                }

                Toast.makeText(this@ProjectManagementActivity, "プロジェクトを削除しました", Toast.LENGTH_SHORT).show()
                loadProjects()
            }
        }
    }
}
