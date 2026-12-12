package com.arrullo.app.data

/** Conversión entidad ⇄ mapa (para Firestore y para la copia de seguridad en archivo). */
object Mappers {

    private fun Map<String, Any?>.str(k: String) = this[k]?.toString() ?: ""
    private fun Map<String, Any?>.long(k: String) = (this[k] as? Number)?.toLong() ?: 0L
    private fun Map<String, Any?>.longOrNull(k: String) = (this[k] as? Number)?.toLong()
    private fun Map<String, Any?>.dbl(k: String) = (this[k] as? Number)?.toDouble()
    private fun Map<String, Any?>.bool(k: String) = this[k] as? Boolean ?: false
    private fun Map<String, Any?>.int(k: String) = (this[k] as? Number)?.toInt() ?: 0

    fun toMap(e: BabyEntity): Map<String, Any?> = mapOf(
        "id" to e.id, "familyId" to e.familyId, "name" to e.name, "birthDate" to e.birthDate,
        "sex" to e.sex, "colorIndex" to e.colorIndex, "updatedAt" to e.updatedAt, "deleted" to e.deleted,
    )

    fun baby(m: Map<String, Any?>) = BabyEntity(
        id = m.str("id"), familyId = m.str("familyId"), name = m.str("name"), birthDate = m.long("birthDate"),
        sex = m.str("sex"), colorIndex = m.int("colorIndex"), updatedAt = m.long("updatedAt"),
        deleted = m.bool("deleted"), dirty = false,
    )

    fun toMap(e: CaregiverEntity): Map<String, Any?> = mapOf(
        "id" to e.id, "familyId" to e.familyId, "name" to e.name, "updatedAt" to e.updatedAt, "deleted" to e.deleted,
    )

    fun caregiver(m: Map<String, Any?>) = CaregiverEntity(
        id = m.str("id"), familyId = m.str("familyId"), name = m.str("name"),
        updatedAt = m.long("updatedAt"), deleted = m.bool("deleted"), dirty = false,
    )

    fun toMap(e: EventEntity): Map<String, Any?> = mapOf(
        "id" to e.id, "familyId" to e.familyId, "babyId" to e.babyId, "type" to e.type,
        "startAt" to e.startAt, "endAt" to e.endAt, "data" to e.data, "note" to e.note,
        "createdBy" to e.createdBy, "updatedAt" to e.updatedAt, "deleted" to e.deleted,
    )

    fun event(m: Map<String, Any?>) = EventEntity(
        id = m.str("id"), familyId = m.str("familyId"), babyId = m.str("babyId"), type = m.str("type"),
        startAt = m.long("startAt"), endAt = m.longOrNull("endAt"), data = m.str("data").ifBlank { "{}" },
        note = m.str("note"), createdBy = m.str("createdBy"), updatedAt = m.long("updatedAt"),
        deleted = m.bool("deleted"), dirty = false,
    )

    fun toMap(e: GrowthEntity): Map<String, Any?> = mapOf(
        "id" to e.id, "familyId" to e.familyId, "babyId" to e.babyId, "date" to e.date,
        "weightKg" to e.weightKg, "lengthCm" to e.lengthCm, "headCm" to e.headCm,
        "updatedAt" to e.updatedAt, "deleted" to e.deleted,
    )

    fun growth(m: Map<String, Any?>) = GrowthEntity(
        id = m.str("id"), familyId = m.str("familyId"), babyId = m.str("babyId"), date = m.long("date"),
        weightKg = m.dbl("weightKg"), lengthCm = m.dbl("lengthCm"), headCm = m.dbl("headCm"),
        updatedAt = m.long("updatedAt"), deleted = m.bool("deleted"), dirty = false,
    )

    fun toMap(e: MilestoneEntity): Map<String, Any?> = mapOf(
        "id" to e.id, "familyId" to e.familyId, "babyId" to e.babyId, "key" to e.key,
        "achievedAt" to e.achievedAt, "note" to e.note, "updatedAt" to e.updatedAt, "deleted" to e.deleted,
    )

    fun milestone(m: Map<String, Any?>) = MilestoneEntity(
        id = m.str("id"), familyId = m.str("familyId"), babyId = m.str("babyId"), key = m.str("key"),
        achievedAt = m.long("achievedAt"), note = m.str("note"), updatedAt = m.long("updatedAt"),
        deleted = m.bool("deleted"), dirty = false,
    )
}
