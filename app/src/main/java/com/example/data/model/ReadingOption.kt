package com.example.data.model

import com.squareup.moshi.JsonClass

/**
 * One celebration/Mass offered for a single date. USCCB shows e.g. four options on
 * Christmas: "Misa vespertina de la vigilia", "Misa de medianoche", "Misa de la aurora"
 * and "Misa del día" (links like 122526-Vigil.cfm, -Night, -Dawn, -Day).
 */
@JsonClass(generateAdapter = true)
data class ReadingOption(
    val id: String,
    val label: String,
    val url: String
)

/** Everything known after scraping one date: the readings plus the available options. */
data class ReadingBundle(
    val title: String,
    val lectionary: String,
    val sections: List<ReadingSection>,
    val options: List<ReadingOption> = emptyList(),
    val selectedOptionId: String? = null
)
