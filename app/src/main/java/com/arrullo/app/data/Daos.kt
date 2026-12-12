package com.arrullo.app.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface BabyDao {
    @Query("SELECT * FROM babies WHERE familyId = :familyId AND deleted = 0 ORDER BY birthDate")
    fun observe(familyId: String): Flow<List<BabyEntity>>

    @Query("SELECT * FROM babies WHERE familyId = :familyId AND deleted = 0 ORDER BY birthDate")
    suspend fun list(familyId: String): List<BabyEntity>

    @Query("SELECT * FROM babies WHERE id = :id")
    suspend fun get(id: String): BabyEntity?

    @Query("SELECT * FROM babies WHERE dirty = 1")
    suspend fun dirty(): List<BabyEntity>

    @Query("UPDATE babies SET dirty = 0 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markClean(id: String, updatedAt: Long)

    @Query("SELECT * FROM babies WHERE familyId = :familyId")
    suspend fun all(familyId: String): List<BabyEntity>

    /** Para la sincronización Wi-Fi/internet: todo lo cambiado después de [since]. */
    @Query("SELECT * FROM babies WHERE familyId = :familyId AND updatedAt > :since ORDER BY updatedAt")
    suspend fun since(familyId: String, since: Long): List<BabyEntity>

    @Upsert
    suspend fun upsert(item: BabyEntity)
}

@Dao
interface CaregiverDao {
    @Query("SELECT * FROM caregivers WHERE familyId = :familyId AND deleted = 0 ORDER BY name")
    fun observe(familyId: String): Flow<List<CaregiverEntity>>

    @Query("SELECT * FROM caregivers WHERE id = :id")
    suspend fun get(id: String): CaregiverEntity?

    @Query("SELECT * FROM caregivers WHERE dirty = 1")
    suspend fun dirty(): List<CaregiverEntity>

    @Query("UPDATE caregivers SET dirty = 0 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markClean(id: String, updatedAt: Long)

    @Query("SELECT * FROM caregivers WHERE familyId = :familyId")
    suspend fun all(familyId: String): List<CaregiverEntity>

    /** Para la sincronización Wi-Fi/internet: todo lo cambiado después de [since]. */
    @Query("SELECT * FROM caregivers WHERE familyId = :familyId AND updatedAt > :since ORDER BY updatedAt")
    suspend fun since(familyId: String, since: Long): List<CaregiverEntity>

    @Upsert
    suspend fun upsert(item: CaregiverEntity)
}

@Dao
interface EventDao {
    @Query(
        """SELECT * FROM events WHERE babyId = :babyId AND deleted = 0
           AND startAt >= :from AND startAt < :to ORDER BY startAt DESC"""
    )
    fun observeRange(babyId: String, from: Long, to: Long): Flow<List<EventEntity>>

    @Query(
        """SELECT * FROM events WHERE babyId = :babyId AND deleted = 0
           AND startAt >= :from AND startAt < :to ORDER BY startAt ASC"""
    )
    suspend fun listRange(babyId: String, from: Long, to: Long): List<EventEntity>

    @Query("SELECT * FROM events WHERE babyId = :babyId AND deleted = 0 AND endAt IS NULL ORDER BY startAt")
    fun observeActive(babyId: String): Flow<List<EventEntity>>

    @Query("SELECT * FROM events WHERE babyId = :babyId AND deleted = 0 AND endAt IS NULL ORDER BY startAt")
    suspend fun active(babyId: String): List<EventEntity>

    @Query("SELECT * FROM events WHERE familyId = :familyId AND deleted = 0 AND endAt IS NULL ORDER BY startAt")
    suspend fun activeInFamily(familyId: String): List<EventEntity>

    @Query(
        """SELECT * FROM events WHERE babyId = :babyId AND deleted = 0 AND type IN (:types)
           ORDER BY startAt DESC LIMIT 1"""
    )
    fun observeLatest(babyId: String, types: List<String>): Flow<EventEntity?>

    @Query(
        """SELECT * FROM events WHERE babyId = :babyId AND deleted = 0 AND type IN (:types)
           ORDER BY startAt DESC LIMIT 1"""
    )
    suspend fun latest(babyId: String, types: List<String>): EventEntity?

    @Query("SELECT * FROM events WHERE id = :id")
    suspend fun get(id: String): EventEntity?

    @Query("SELECT * FROM events WHERE dirty = 1")
    suspend fun dirty(): List<EventEntity>

    @Query("UPDATE events SET dirty = 0 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markClean(id: String, updatedAt: Long)

    @Query("SELECT * FROM events WHERE familyId = :familyId")
    suspend fun all(familyId: String): List<EventEntity>

    /** Para la sincronización Wi-Fi/internet: todo lo cambiado después de [since]. */
    @Query("SELECT * FROM events WHERE familyId = :familyId AND updatedAt > :since ORDER BY updatedAt")
    suspend fun since(familyId: String, since: Long): List<EventEntity>

    @Upsert
    suspend fun upsert(item: EventEntity)
}

@Dao
interface GrowthDao {
    @Query("SELECT * FROM growth WHERE babyId = :babyId AND deleted = 0 ORDER BY date")
    fun observe(babyId: String): Flow<List<GrowthEntity>>

    @Query("SELECT * FROM growth WHERE babyId = :babyId AND deleted = 0 ORDER BY date")
    suspend fun list(babyId: String): List<GrowthEntity>

    @Query("SELECT * FROM growth WHERE id = :id")
    suspend fun get(id: String): GrowthEntity?

    @Query("SELECT * FROM growth WHERE dirty = 1")
    suspend fun dirty(): List<GrowthEntity>

    @Query("UPDATE growth SET dirty = 0 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markClean(id: String, updatedAt: Long)

    @Query("SELECT * FROM growth WHERE familyId = :familyId")
    suspend fun all(familyId: String): List<GrowthEntity>

    /** Para la sincronización Wi-Fi/internet: todo lo cambiado después de [since]. */
    @Query("SELECT * FROM growth WHERE familyId = :familyId AND updatedAt > :since ORDER BY updatedAt")
    suspend fun since(familyId: String, since: Long): List<GrowthEntity>

    @Upsert
    suspend fun upsert(item: GrowthEntity)
}

@Dao
interface MilestoneDao {
    @Query("SELECT * FROM milestones WHERE babyId = :babyId AND deleted = 0")
    fun observe(babyId: String): Flow<List<MilestoneEntity>>

    @Query("SELECT * FROM milestones WHERE id = :id")
    suspend fun get(id: String): MilestoneEntity?

    @Query("SELECT * FROM milestones WHERE dirty = 1")
    suspend fun dirty(): List<MilestoneEntity>

    @Query("UPDATE milestones SET dirty = 0 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markClean(id: String, updatedAt: Long)

    @Query("SELECT * FROM milestones WHERE familyId = :familyId")
    suspend fun all(familyId: String): List<MilestoneEntity>

    /** Para la sincronización Wi-Fi/internet: todo lo cambiado después de [since]. */
    @Query("SELECT * FROM milestones WHERE familyId = :familyId AND updatedAt > :since ORDER BY updatedAt")
    suspend fun since(familyId: String, since: Long): List<MilestoneEntity>

    @Upsert
    suspend fun upsert(item: MilestoneEntity)
}
