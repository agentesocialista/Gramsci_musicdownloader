package com.gramsci.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String = "",
    val duration: Long = 0,
    val trackNumber: Int = 0,
    val contentUri: String = "",
    val coverPath: String? = null,
    val dateAdded: Long = System.currentTimeMillis(),
    val playCount: Int = 0,
    val favorite: Boolean = false,
)
