package com.example.namecardocr.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

// projects テーブルの設計図です
@Entity(tableName = "projects")
data class Project(

    // プロジェクトIDです。自動で番号が振られます
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    // プロジェクト名です
    val projectName: String,

    // プロジェクト住所です
    val address: String?,

    // 詳細メモです
    val note: String?,

    // 作成日時です
    val createdAt: Long = System.currentTimeMillis(),

    // 更新日時です
    val updatedAt: Long = System.currentTimeMillis()
)