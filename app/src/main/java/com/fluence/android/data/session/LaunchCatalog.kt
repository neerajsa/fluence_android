package com.fluence.android.data.session

import kotlinx.serialization.Serializable

@Serializable
data class Scenario(
    val slug: String,
    val title: String,
    val description: String,
    val partnerRole: String,
    val openingGuidance: String,
    val tags: List<String>,
    val recommendedDifficulty: List<Int>,
)

@Serializable
data class LaunchCatalog(
    val webRevision: String,
    val scenarios: List<Scenario>,
    val textModels: List<String>,
    val speechModels: List<String>,
    val voiceModels: List<String>,
)
