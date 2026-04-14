package com.example.namecardocr.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

// contacts テーブルの設計図です
@Entity(tableName = "contacts")
data class Contact(

    // 連絡先IDです。自動で番号が振られます
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    // 名前（漢字）です
    val nameKanji: String,

    // 名前の読みです
    val nameKana: String?,

    // 肩書きです
    val title: String?,

    // 会社名です
    val companyName: String?,

    // 会社URLです
    val companyUrl: String?,

    // 住所です
    val address: String?,

    // メールアドレスです
    val email: String?,

    // 電話番号1です
    val phone1: String?,

    // 電話番号2です
    val phone2: String?,

    // 電話番号3です
    val phone3: String?,

    // 自由メモです
    val memo: String?,

    // 顔写真の保存パスです
    val faceImagePath: String?,

    // 作成日時です
    val createdAt: Long = System.currentTimeMillis(),

    // 更新日時です
    val updatedAt: Long = System.currentTimeMillis()
)