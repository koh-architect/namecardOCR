package com.example.namecardocr

import com.example.namecardocr.data.entity.Contact

// 一覧表示専用のデータです
// Contact本体に加えて、所属プロジェクト名の一覧を持たせます
data class ContactListItem(

    // 連絡先本体です
    val contact: Contact,

    // 所属プロジェクト名一覧です
    val projectNames: List<String>
)