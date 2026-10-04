package com.example.data.model

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class ReadingSection(
    val type: String,
    val address: String = "",
    val content: String
)
