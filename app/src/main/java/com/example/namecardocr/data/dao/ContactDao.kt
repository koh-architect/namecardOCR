package com.example.namecardocr.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.namecardocr.data.entity.Contact

@Dao
interface ContactDao {

    @Insert
    suspend fun insert(contact: Contact): Long

    @Query("SELECT * FROM contacts ORDER BY id DESC")
    suspend fun getAllContacts(): List<Contact>

    @Query("SELECT * FROM contacts WHERE id = :contactId LIMIT 1")
    suspend fun getContactById(contactId: Int): Contact?

    @Query("SELECT * FROM contacts WHERE id IN (:contactIds) ORDER BY id DESC")
    suspend fun getContactsByIds(contactIds: List<Int>): List<Contact>

    @Update
    suspend fun update(contact: Contact)

    @Delete
    suspend fun delete(contact: Contact)

    // 全連絡先を一括削除します（バックアップ復元用）
    @Query("DELETE FROM contacts")
    suspend fun deleteAll()
}