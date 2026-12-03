package com.simplelists.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "list_types",
    indices = [Index(value = ["name"], unique = true)]
)
data class ListTypeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
    val searchUrl: String
)
