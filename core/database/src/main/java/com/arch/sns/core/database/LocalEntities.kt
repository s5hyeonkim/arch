package com.arch.sns.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "drafts")
data class DraftEntity(
    @PrimaryKey val id: Int = 0,
    val body: String,
    val tags: String,
    val updatedAtEpochMilli: Long,
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val searchedAtEpochMilli: Long,
)
