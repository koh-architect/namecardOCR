package com.example.namecardocr.data.entity

import androidx.room.Entity

// 人とプロジェクトの対応関係だけを持つ中間テーブルです
@Entity(
    tableName = "contact_project_cross_ref",
    primaryKeys = ["contactId", "projectId"]
)
data class ContactProjectCrossRef(

    // 連絡先IDです
    val contactId: Int,

    // プロジェクトIDです
    val projectId: Int
)