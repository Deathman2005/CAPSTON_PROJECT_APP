package com.smsshield.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Bounded, short-lived, encrypted deferred analysis queue entry.
 * Only populated if the user explicitly opts in to deferred cloud verification.
 */
@Entity(tableName = "deferred_scans")
data class DeferredScanEntity(
    @PrimaryKey
    val scanId: String,
    val contentHash: String,
    val encryptedRedactedPayload: String,
    val sourceType: String,
    val sourcePackage: String?,
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val retryCount: Int = 0
)
