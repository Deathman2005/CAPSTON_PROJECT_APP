package com.smsshield.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface DeferredScanDao {

    @Query("SELECT * FROM deferred_scans WHERE expiresAtMs > :nowMs ORDER BY createdAtMs ASC")
    suspend fun getPendingValid(nowMs: Long): List<DeferredScanEntity>

    @Query("SELECT COUNT(*) FROM deferred_scans")
    suspend fun countAll(): Int

    @Query("SELECT * FROM deferred_scans WHERE contentHash = :contentHash LIMIT 1")
    suspend fun findByContentHash(contentHash: String): DeferredScanEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: DeferredScanEntity)

    @Query("DELETE FROM deferred_scans WHERE scanId = :scanId")
    suspend fun deleteById(scanId: String)

    @Query("DELETE FROM deferred_scans WHERE expiresAtMs <= :nowMs")
    suspend fun deleteExpired(nowMs: Long): Int

    @Query("DELETE FROM deferred_scans WHERE scanId IN (SELECT scanId FROM deferred_scans ORDER BY createdAtMs ASC LIMIT :excessCount)")
    suspend fun deleteOldest(excessCount: Int)

    @Query("DELETE FROM deferred_scans")
    suspend fun clearAll()
}
