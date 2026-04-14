package com.example.namecardocr.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.namecardocr.data.entity.Project

// Project テーブルを操作する窓口です
@Dao
interface ProjectDao {

    // プロジェクトを1件保存して新しいIDを返します
    @Insert
    suspend fun insert(project: Project): Long

    // 全プロジェクトを一括削除します（バックアップ復元用）
    @Query("DELETE FROM projects")
    suspend fun deleteAll()

    // 全プロジェクトを新しい順で取得します
    @Query("SELECT * FROM projects ORDER BY id DESC")
    suspend fun getAllProjects(): List<Project>

    // ID指定で1件取得します
    @Query("SELECT * FROM projects WHERE id = :projectId LIMIT 1")
    suspend fun getProjectById(projectId: Int): Project?

    // プロジェクトを更新します
    @Update
    suspend fun update(project: Project)

    // プロジェクトを削除します
    @Delete
    suspend fun delete(project: Project)
}