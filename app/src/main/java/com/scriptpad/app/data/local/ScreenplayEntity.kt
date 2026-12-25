package com.scriptpad.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "screenplays")
data class ScreenplayEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val credit: String = "Written by",
    val author: String = "",
    val draftDate: String = "",
    val contactInfo: String = "",
    val synopsis: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
