package com.example.namecardocr.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

// 名刺画像テーブルです
// 1連絡先につき1レコードを想定し、表と裏のURI文字列を持ちます
@Entity(tableName = "business_card_images")
data class BusinessCardImage(

    // レコードIDです
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    // 紐付く連絡先IDです
    val contactId: Int,

    // 名刺表画像のURI文字列です
    val frontImagePath: String?,

    // 名刺裏画像のURI文字列です
    val backImagePath: String?,

    // 将来OCR用に使う生テキストです
    val ocrRawText: String? = null,

    // 作成日時です
    val createdAt: Long = System.currentTimeMillis(),

    // 更新日時です
    val updatedAt: Long = System.currentTimeMillis()
)