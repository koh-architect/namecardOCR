package com.example.namecardocr.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.namecardocr.data.entity.BusinessCardImage

@Dao
interface BusinessCardImageDao {

    @Insert
    suspend fun insert(item: BusinessCardImage)

    @Update
    suspend fun update(item: BusinessCardImage)

    @Query("SELECT * FROM business_card_images WHERE contactId = :contactId LIMIT 1")
    suspend fun getByContactId(contactId: Int): BusinessCardImage?

    @Query("DELETE FROM business_card_images WHERE contactId = :contactId")
    suspend fun deleteByContactId(contactId: Int)

    // 全名刺画像レコードを取得します（バックアップ用）
    @Query("SELECT * FROM business_card_images")
    suspend fun getAll(): List<BusinessCardImage>

    // 全名刺画像レコードを一括削除します（バックアップ復元用）
    @Query("DELETE FROM business_card_images")
    suspend fun deleteAll()
}