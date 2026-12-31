package com.example.data.room

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_readings")
data class DailyReading(
    @PrimaryKey val date: String,
    val title: String,
    val lectionary: String,
    val contentJson: String,
    val isFavorite: Boolean = false,
    val parseVersion: Int = 0,
    val optionId: String = "",
    val optionsJson: String = ""
)
