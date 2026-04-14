package com.example.namecardocr

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.namecardocr.data.db.AppDatabase
import com.example.namecardocr.data.entity.BusinessCardImage
import com.example.namecardocr.data.entity.Contact
import com.example.namecardocr.data.entity.ContactProjectCrossRef
import com.example.namecardocr.data.entity.Project
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

// バックアップのエクスポート・インポートを担当するクラスです
// バージョン2からは画像ファイルもZIPに同梱します
class BackupManager(
    private val context: Context,
    private val db: AppDatabase
) {

    // ====================================================================
    // エクスポート
    // ====================================================================

    // 全データ（DB + 画像ファイル）をZIPにまとめてFileProvider URIを返します
    suspend fun exportToZip(): Uri {
        // --- 1. 全テーブルからデータを読み込みます ---
        val contacts   = db.contactDao().getAllContacts()
        val projects   = db.projectDao().getAllProjects()
        val crossRefs  = db.contactProjectDao().getAll()
        val cardImages = db.businessCardImageDao().getAll()

        // --- 2. 画像エントリ名を決めてJSONを組み立てます ---
        // 画像パスは content:// URI 文字列として保存されているため
        // ContentResolver 経由で読み込みます
        val faceEntryMap  = mutableMapOf<Int, String>() // contactId       -> zip entry
        val frontEntryMap = mutableMapOf<Int, String>() // businessCardImage.id -> zip entry
        val backEntryMap  = mutableMapOf<Int, String>() // businessCardImage.id -> zip entry

        contacts.forEach { c ->
            if (!c.faceImagePath.isNullOrBlank())
                faceEntryMap[c.id] = "images/contact_${c.id}_face.jpg"
        }
        cardImages.forEach { img ->
            if (!img.frontImagePath.isNullOrBlank())
                frontEntryMap[img.id] = "images/card_${img.id}_front.jpg"
            if (!img.backImagePath.isNullOrBlank())
                backEntryMap[img.id]  = "images/card_${img.id}_back.jpg"
        }

        val root = JSONObject().apply {
            put("version", BACKUP_VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("contacts",           contacts.toJsonArray(faceEntryMap))
            put("projects",           projects.toJsonArray())
            put("contactProjectRefs", crossRefs.toJsonArray())
            put("businessCardImages", cardImages.toJsonArray(frontEntryMap, backEntryMap))
        }

        // --- 3. ZIPファイルを作成します ---
        val dir = File(context.getExternalFilesDir(null), "backups").also { it.mkdirs() }
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val zipFile = File(dir, "namecard_backup_$timestamp.zip")

        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            // backup.json を書き込みます
            zos.putNextEntry(ZipEntry("backup.json"))
            zos.write(root.toString(2).toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            // 顔写真を書き込みます（content:// URI経由）
            contacts.forEach { c ->
                val entry = faceEntryMap[c.id] ?: return@forEach
                writeUriToZip(zos, entry, c.faceImagePath!!)
            }

            // 名刺画像（表・裏）を書き込みます（content:// URI経由）
            cardImages.forEach { img ->
                frontEntryMap[img.id]?.let { entry -> writeUriToZip(zos, entry, img.frontImagePath!!) }
                backEntryMap[img.id]?.let  { entry -> writeUriToZip(zos, entry, img.backImagePath!!)  }
            }
        }

        // --- 4. FileProvider経由でURIを返します ---
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            zipFile
        )
    }

    // ====================================================================
    // インポート
    // ====================================================================

    // ZIPを読み込んでDBと画像ファイルを復元します
    // 戻り値: 復元された contact数, project数 の Pair
    suspend fun importFromZip(uri: Uri): Pair<Int, Int> {
        // --- 1. ZIPを展開して一時ディレクトリに保存します ---
        val tmpDir = File(context.cacheDir, "backup_import_tmp").also {
            it.deleteRecursively()
            it.mkdirs()
        }

        context.contentResolver.openInputStream(uri)?.use { inputStream ->
            ZipInputStream(inputStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val outFile = File(tmpDir, entry.name)
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        zis.copyTo(fos)
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } ?: throw IllegalStateException("ファイルを読み込めませんでした")

        // --- 2. backup.json を解析します ---
        val jsonFile = File(tmpDir, "backup.json")
        if (!jsonFile.exists()) throw IllegalStateException("バックアップファイルが壊れています (backup.json が見つかりません)")

        val root    = JSONObject(jsonFile.readText())
        val version = root.optInt("version", 1)
        if (version > BACKUP_VERSION) {
            throw IllegalStateException("このバックアップは新しいバージョンのアプリで作成されています")
        }

        // 画像の書き出し先（アプリの外部Picturesディレクトリ）
        val picturesDir = context.getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES)!!
            .also { it.mkdirs() }

        // --- 3. 既存データを全削除します ---
        db.contactProjectDao().deleteAll()
        db.businessCardImageDao().deleteAll()
        db.contactDao().deleteAll()
        db.projectDao().deleteAll()

        // --- 4. プロジェクトを復元します ---
        val projectIdMap = mutableMapOf<Int, Int>()
        val projectsJson = root.optJSONArray("projects") ?: JSONArray()
        for (i in 0 until projectsJson.length()) {
            val obj = projectsJson.getJSONObject(i)
            val oldId = obj.getInt("id")
            val project = Project(
                id          = 0,
                projectName = obj.getString("projectName"),
                address     = obj.optStringOrNull("address"),
                note        = obj.optStringOrNull("note"),
                createdAt   = obj.optLong("createdAt", System.currentTimeMillis()),
                updatedAt   = obj.optLong("updatedAt", System.currentTimeMillis())
            )
            projectIdMap[oldId] = db.projectDao().insert(project).toInt()
        }

        // --- 5. 連絡先を復元します（顔写真パスを新パスにリマップ）---
        val contactIdMap = mutableMapOf<Int, Int>()
        val contactsJson = root.optJSONArray("contacts") ?: JSONArray()
        for (i in 0 until contactsJson.length()) {
            val obj   = contactsJson.getJSONObject(i)
            val oldId = obj.getInt("id")

            // 顔写真を復元します
            val newFacePath = restoreImage(
                zipEntry  = obj.optStringOrNull("faceImageZipEntry"),
                tmpDir    = tmpDir,
                destDir   = picturesDir,
                filename  = "face_${System.currentTimeMillis()}_$i.jpg"
            )

            val contact = Contact(
                id          = 0,
                nameKanji   = obj.getString("nameKanji"),
                nameKana    = obj.optStringOrNull("nameKana"),
                title       = obj.optStringOrNull("title"),
                companyName = obj.optStringOrNull("companyName"),
                companyUrl  = obj.optStringOrNull("companyUrl"),
                address     = obj.optStringOrNull("address"),
                email       = obj.optStringOrNull("email"),
                phone1      = obj.optStringOrNull("phone1"),
                phone2      = obj.optStringOrNull("phone2"),
                phone3      = obj.optStringOrNull("phone3"),
                memo        = obj.optStringOrNull("memo"),
                faceImagePath = newFacePath,
                createdAt   = obj.optLong("createdAt", System.currentTimeMillis()),
                updatedAt   = obj.optLong("updatedAt", System.currentTimeMillis())
            )
            contactIdMap[oldId] = db.contactDao().insert(contact).toInt()
        }

        // --- 6. 名刺画像を復元します（contactId・画像パスを新パスにリマップ）---
        val imagesJson = root.optJSONArray("businessCardImages") ?: JSONArray()
        for (i in 0 until imagesJson.length()) {
            val obj          = imagesJson.getJSONObject(i)
            val oldContactId = obj.getInt("contactId")
            val newContactId = contactIdMap[oldContactId] ?: continue

            val newFrontPath = restoreImage(
                zipEntry = obj.optStringOrNull("frontImageZipEntry"),
                tmpDir   = tmpDir,
                destDir  = picturesDir,
                filename = "card_front_${System.currentTimeMillis()}_$i.jpg"
            )
            val newBackPath = restoreImage(
                zipEntry = obj.optStringOrNull("backImageZipEntry"),
                tmpDir   = tmpDir,
                destDir  = picturesDir,
                filename = "card_back_${System.currentTimeMillis()}_$i.jpg"
            )

            val image = BusinessCardImage(
                id             = 0,
                contactId      = newContactId,
                frontImagePath = newFrontPath,
                backImagePath  = newBackPath,
                ocrRawText     = obj.optStringOrNull("ocrRawText"),
                createdAt      = obj.optLong("createdAt", System.currentTimeMillis()),
                updatedAt      = obj.optLong("updatedAt", System.currentTimeMillis())
            )
            db.businessCardImageDao().insert(image)
        }

        // --- 7. 連絡先-プロジェクト紐付けを復元します ---
        val refsJson = root.optJSONArray("contactProjectRefs") ?: JSONArray()
        for (i in 0 until refsJson.length()) {
            val obj          = refsJson.getJSONObject(i)
            val newContactId = contactIdMap[obj.getInt("contactId")] ?: continue
            val newProjectId = projectIdMap[obj.getInt("projectId")] ?: continue
            db.contactProjectDao().insert(ContactProjectCrossRef(newContactId, newProjectId))
        }

        // --- 8. 一時ディレクトリを掃除します ---
        tmpDir.deleteRecursively()

        return Pair(contactsJson.length(), projectsJson.length())
    }

    // content:// URI の内容を ZipOutputStream の1エントリとして書き込みます
    // 読み取れない場合は黙ってスキップします
    private fun writeUriToZip(zos: ZipOutputStream, entryName: String, uriString: String) {
        try {
            val uri = Uri.parse(uriString)
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                zos.putNextEntry(ZipEntry(entryName))
                inputStream.copyTo(zos)
                zos.closeEntry()
            }
        } catch (_: Exception) {
            // 読み取れないURIはスキップ（パーミッション切れなど）
        }
    }

    // ZIP内のエントリを destDir にコピーして FileProvider content:// URI文字列を返します
    // エントリがnullまたファイルが存在しない場合はnullを返します
    private fun restoreImage(
        zipEntry: String?,
        tmpDir: File,
        destDir: File,
        filename: String
    ): String? {
        zipEntry ?: return null
        val src = File(tmpDir, zipEntry)
        if (!src.exists()) return null
        val dest = File(destDir, filename)
        src.copyTo(dest, overwrite = true)
        // content:// URI として保存することで setImageURI() で表示できます
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            dest
        ).toString()
    }

    // ====================================================================
    // シリアライズ ヘルパー
    // ====================================================================

    @JvmName("contactsToJsonArray")
    private fun List<Contact>.toJsonArray(faceEntryMap: Map<Int, String>): JSONArray {
        val arr = JSONArray()
        forEach { c ->
            arr.put(JSONObject().apply {
                put("id", c.id)
                put("nameKanji", c.nameKanji)
                putOrNull("nameKana", c.nameKana)
                putOrNull("title", c.title)
                putOrNull("companyName", c.companyName)
                putOrNull("companyUrl", c.companyUrl)
                putOrNull("address", c.address)
                putOrNull("email", c.email)
                putOrNull("phone1", c.phone1)
                putOrNull("phone2", c.phone2)
                putOrNull("phone3", c.phone3)
                putOrNull("memo", c.memo)
                // 顔写真はZIPエントリ名を保存します（絶対パスは保存不要）
                putOrNull("faceImageZipEntry", faceEntryMap[c.id])
                put("createdAt", c.createdAt)
                put("updatedAt", c.updatedAt)
            })
        }
        return arr
    }

    @JvmName("projectsToJsonArray")
    private fun List<Project>.toJsonArray(): JSONArray {
        val arr = JSONArray()
        forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("projectName", p.projectName)
                putOrNull("address", p.address)
                putOrNull("note", p.note)
                put("createdAt", p.createdAt)
                put("updatedAt", p.updatedAt)
            })
        }
        return arr
    }

    @JvmName("crossRefsToJsonArray")
    private fun List<ContactProjectCrossRef>.toJsonArray(): JSONArray {
        val arr = JSONArray()
        forEach { r ->
            arr.put(JSONObject().apply {
                put("contactId", r.contactId)
                put("projectId", r.projectId)
            })
        }
        return arr
    }

    @JvmName("businessCardImagesToJsonArray")
    private fun List<BusinessCardImage>.toJsonArray(
        frontEntryMap: Map<Int, String>,
        backEntryMap:  Map<Int, String>
    ): JSONArray {
        val arr = JSONArray()
        forEach { img ->
            arr.put(JSONObject().apply {
                put("id", img.id)
                put("contactId", img.contactId)
                // 名刺画像もZIPエントリ名を保存します
                putOrNull("frontImageZipEntry", frontEntryMap[img.id])
                putOrNull("backImageZipEntry",  backEntryMap[img.id])
                putOrNull("ocrRawText", img.ocrRawText)
                put("createdAt", img.createdAt)
                put("updatedAt", img.updatedAt)
            })
        }
        return arr
    }

    // null値をJSONNullとして書くヘルパーです
    private fun JSONObject.putOrNull(key: String, value: String?) {
        if (value != null) put(key, value) else put(key, JSONObject.NULL)
    }

    // null/JSONNull をKotlin nullとして返すヘルパーです
    private fun JSONObject.optStringOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key, "").ifEmpty { null }
    }

    companion object {
        private const val BACKUP_VERSION = 2
    }
}
