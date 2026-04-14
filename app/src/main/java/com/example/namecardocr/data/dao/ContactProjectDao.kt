package com.example.namecardocr.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import com.example.namecardocr.data.entity.ContactProjectCrossRef

@Dao
interface ContactProjectDao {

    @Insert
    suspend fun insert(crossRef: ContactProjectCrossRef)

    @Delete
    suspend fun delete(crossRef: ContactProjectCrossRef)

    @Query("SELECT projectId FROM contact_project_cross_ref WHERE contactId = :contactId")
    suspend fun getProjectIdsByContactId(contactId: Int): List<Int>

    @Query("SELECT contactId FROM contact_project_cross_ref WHERE projectId = :projectId")
    suspend fun getContactIdsByProjectId(projectId: Int): List<Int>

    @Query("DELETE FROM contact_project_cross_ref WHERE contactId = :contactId")
    suspend fun deleteAllByContactId(contactId: Int)

    // 指定プロジェクトの紐付けを全部削除します
    @Query("DELETE FROM contact_project_cross_ref WHERE projectId = :projectId")
    suspend fun deleteAllByProjectId(projectId: Int)

    // 全紐付けを取得します（バックアップ用）
    @Query("SELECT * FROM contact_project_cross_ref")
    suspend fun getAll(): List<ContactProjectCrossRef>

    // 全紐付けを一括削除します（バックアップ復元用）
    @Query("DELETE FROM contact_project_cross_ref")
    suspend fun deleteAll()
}