package com.retasusan.model

import kotlinx.serialization.Serializable

@Serializable
data class ObjectMeta(
    val key: String,
    val size: Long,
    val contentType: String?,
    val updatedAt: String
)
