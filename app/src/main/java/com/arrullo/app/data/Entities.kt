package com.arrullo.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Todas las entidades comparten el mismo esquema de sincronización:
 * - [updatedAt]: momento del último cambio (gana el más reciente).
 * - [deleted]: borrado lógico, para que el borrado también llegue al otro teléfono.
 * - [dirty]: cambio local pendiente de subir a la nube.
 */
@Entity(tableName = "babies")
data class BabyEntity(
    @PrimaryKey val id: String,
    val familyId: String,
    val name: String,
    val birthDate: Long,
    val sex: String, // "F" o "M" (para las curvas OMS)
    val colorIndex: Int = 0,
    val updatedAt: Long,
    val deleted: Boolean = false,
    val dirty: Boolean = true,
)

@Entity(tableName = "caregivers")
data class CaregiverEntity(
    @PrimaryKey val id: String,
    val familyId: String,
    val name: String,
    val updatedAt: Long,
    val deleted: Boolean = false,
    val dirty: Boolean = true,
)

@Entity(
    tableName = "events",
    indices = [Index(value = ["babyId", "startAt"]), Index(value = ["dirty"])],
)
data class EventEntity(
    @PrimaryKey val id: String,
    val familyId: String,
    val babyId: String,
    val type: String,
    val startAt: Long,
    val endAt: Long?, // null = cronómetro en curso (solo tipos con cronómetro)
    val data: String, // JSON con los detalles propios de cada tipo
    val note: String = "",
    val createdBy: String = "",
    val updatedAt: Long,
    val deleted: Boolean = false,
    val dirty: Boolean = true,
)

@Entity(tableName = "growth", indices = [Index(value = ["babyId", "date"])])
data class GrowthEntity(
    @PrimaryKey val id: String,
    val familyId: String,
    val babyId: String,
    val date: Long,
    val weightKg: Double?,
    val lengthCm: Double?,
    val headCm: Double?,
    val updatedAt: Long,
    val deleted: Boolean = false,
    val dirty: Boolean = true,
)

@Entity(tableName = "milestones", indices = [Index(value = ["babyId"])])
data class MilestoneEntity(
    @PrimaryKey val id: String, // babyId + "_" + key
    val familyId: String,
    val babyId: String,
    val key: String,
    val achievedAt: Long,
    val note: String = "",
    val updatedAt: Long,
    val deleted: Boolean = false,
    val dirty: Boolean = true,
)
