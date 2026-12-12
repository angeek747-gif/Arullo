package com.arrullo.app.data

import android.content.Context
import com.arrullo.app.notify.TimerNotifier
import com.arrullo.app.sync.SyncWorker
import com.arrullo.app.widget.WidgetUpdater
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.security.SecureRandom
import java.time.LocalDate
import java.util.UUID

/**
 * Única puerta de entrada a los datos. Todo se escribe primero en el teléfono (Room)
 * y después se programa la subida a la nube familiar si está configurada.
 */
class Repository(
    private val context: Context,
    private val db: AppDatabase,
    val prefs: Prefs,
) {
    val settings: Flow<Settings> = prefs.settings

    private fun now() = System.currentTimeMillis()
    private fun newId() = UUID.randomUUID().toString()

    /** Tras cada cambio local: subir a la nube, refrescar widget y notificación. */
    private suspend fun afterLocalChange() {
        SyncWorker.enqueue(context)
        refreshSurfaces()
    }

    suspend fun refreshSurfaces() {
        WidgetUpdater.update(context)
        TimerNotifier.refresh(context, this)
    }

    // ---------- Familia y onboarding ----------

    suspend fun createFamily(myName: String, babyName: String, birthDate: Long, sex: String) {
        val familyId = newId()
        val me = newId()
        val t = now()
        db.caregivers().upsert(CaregiverEntity(me, familyId, myName.trim(), t))
        val baby = BabyEntity(newId(), familyId, babyName.trim(), birthDate, sex, 0, t)
        db.babies().upsert(baby)
        prefs.edit {
            it[Prefs.Keys.FAMILY_ID] = familyId
            it[Prefs.Keys.INVITE_CODE] = InviteCode.generate()
            it[Prefs.Keys.FAMILY_REGISTERED] = false
            it[Prefs.Keys.MY_ID] = me
            it[Prefs.Keys.MY_NAME] = myName.trim()
            it[Prefs.Keys.SELECTED_BABY] = baby.id
            it[Prefs.Keys.ONBOARDED] = true
        }
        afterLocalChange()
    }

    /** Se llama cuando el otro teléfono ya validó el código en la nube. */
    suspend fun completeJoin(familyId: String, code: String, myName: String) {
        val me = newId()
        db.caregivers().upsert(CaregiverEntity(me, familyId, myName.trim(), now()))
        prefs.edit {
            it[Prefs.Keys.FAMILY_ID] = familyId
            it[Prefs.Keys.INVITE_CODE] = code.uppercase()
            it[Prefs.Keys.FAMILY_REGISTERED] = true
            it[Prefs.Keys.MY_ID] = me
            it[Prefs.Keys.MY_NAME] = myName.trim()
            it[Prefs.Keys.ONBOARDED] = true
        }
        afterLocalChange()
    }

    suspend fun setMyName(name: String) {
        val s = prefs.current()
        prefs.edit { it[Prefs.Keys.MY_NAME] = name.trim() }
        db.caregivers().get(s.myId)?.let {
            db.caregivers().upsert(it.copy(name = name.trim(), updatedAt = now(), dirty = true))
            afterLocalChange()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun caregivers(): Flow<List<CaregiverEntity>> =
        settings.map { it.familyId }.distinctUntilChanged().flatMapLatest { db.caregivers().observe(it) }

    // ---------- Bebés ----------

    @OptIn(ExperimentalCoroutinesApi::class)
    fun babies(): Flow<List<BabyEntity>> =
        settings.map { it.familyId }.distinctUntilChanged().flatMapLatest { db.babies().observe(it) }

    suspend fun selectBaby(id: String) {
        prefs.edit { it[Prefs.Keys.SELECTED_BABY] = id }
        refreshSurfaces()
    }

    /** Bebé elegido (o el primero). Lo usan el widget y las notificaciones. */
    suspend fun currentBaby(): BabyEntity? {
        val s = prefs.current()
        val list = db.babies().list(s.familyId)
        return list.firstOrNull { it.id == s.selectedBabyId } ?: list.firstOrNull()
    }

    suspend fun saveBaby(id: String?, name: String, birthDate: Long, sex: String, colorIndex: Int) {
        val s = prefs.current()
        val existing = id?.let { db.babies().get(it) }
        val baby = existing?.copy(
            name = name.trim(), birthDate = birthDate, sex = sex, colorIndex = colorIndex,
            updatedAt = now(), dirty = true,
        ) ?: BabyEntity(newId(), s.familyId, name.trim(), birthDate, sex, colorIndex, now())
        db.babies().upsert(baby)
        if (existing == null) prefs.edit { it[Prefs.Keys.SELECTED_BABY] = baby.id }
        afterLocalChange()
    }

    suspend fun deleteBaby(baby: BabyEntity) {
        db.babies().upsert(baby.copy(deleted = true, updatedAt = now(), dirty = true))
        afterLocalChange()
    }

    // ---------- Eventos ----------

    fun eventsForDay(babyId: String, date: LocalDate): Flow<List<EventEntity>> =
        db.events().observeRange(babyId, Fmt.startOfDay(date), Fmt.startOfDay(date.plusDays(1)))

    fun eventsBetween(babyId: String, from: Long, to: Long): Flow<List<EventEntity>> =
        db.events().observeRange(babyId, from, to)

    suspend fun listEvents(babyId: String, from: Long, to: Long): List<EventEntity> =
        db.events().listRange(babyId, from, to)

    fun activeTimers(babyId: String): Flow<List<EventEntity>> = db.events().observeActive(babyId)

    suspend fun activeInFamily(): List<EventEntity> = db.events().activeInFamily(prefs.current().familyId)

    fun latest(babyId: String, types: List<String>): Flow<EventEntity?> = db.events().observeLatest(babyId, types)

    suspend fun latestNow(babyId: String, types: List<String>): EventEntity? = db.events().latest(babyId, types)

    suspend fun getEvent(id: String): EventEntity? = db.events().get(id)

    suspend fun logEvent(
        babyId: String,
        type: EventType,
        startAt: Long = now(),
        endAt: Long? = startAt,
        data: JSONObject = JSONObject(),
        note: String = "",
    ): EventEntity {
        val s = prefs.current()
        val e = EventEntity(
            id = newId(), familyId = s.familyId, babyId = babyId, type = type.name,
            startAt = startAt, endAt = endAt, data = data.toString(), note = note.trim(),
            createdBy = s.myName, updatedAt = now(),
        )
        db.events().upsert(e)
        afterLocalChange()
        return e
    }

    suspend fun updateEvent(e: EventEntity) {
        db.events().upsert(e.copy(updatedAt = now(), dirty = true))
        afterLocalChange()
    }

    suspend fun deleteEvent(e: EventEntity) = updateEvent(e.copy(deleted = true))

    // ---------- Cronómetros ----------

    private suspend fun activeOf(babyId: String, type: EventType): EventEntity? =
        db.events().active(babyId).firstOrNull { it.type == type.name }

    /**
     * Toque en "Izquierdo"/"Derecho": inicia, cambia de lado, pausa o reanuda según el estado.
     * Es el mismo comportamiento en la app, el widget y la notificación.
     */
    suspend fun breastTap(babyId: String, side: String) {
        val t = now()
        val active = activeOf(babyId, EventType.BREAST)
        if (active == null) {
            logEvent(babyId, EventType.BREAST, startAt = t, endAt = null, data = Timers.breastStart(side, t))
            return
        }
        val d = Timers.json(active)
        val newData = when {
            Timers.isRunning(d) && d.optString("side") == side -> Timers.pause(EventType.BREAST, d, t)
            else -> Timers.resume(EventType.BREAST, d, t, side)
        }
        updateEvent(active.copy(data = newData.toString()))
    }

    suspend fun startTimer(babyId: String, type: EventType, extra: JSONObject = JSONObject()): EventEntity {
        activeOf(babyId, type)?.let { return it }
        val t = now()
        val d = Timers.simpleStart(t)
        extra.keys().forEach { k -> d.put(k, extra.get(k)) }
        return logEvent(babyId, type, startAt = t, endAt = null, data = d)
    }

    suspend fun togglePause(e: EventEntity) {
        val type = EventType.of(e.type)
        val d = Timers.json(e)
        val t = now()
        val newData = if (Timers.isRunning(d)) Timers.pause(type, d, t) else Timers.resume(type, d, t)
        updateEvent(e.copy(data = newData.toString()))
    }

    suspend fun stopTimer(e: EventEntity, extra: JSONObject? = null) {
        val t = now()
        val d = Timers.pause(EventType.of(e.type), Timers.json(e), t)
        extra?.let { ex -> ex.keys().forEach { k -> d.put(k, ex.get(k)) } }
        updateEvent(e.copy(endAt = t, data = d.toString()))
    }

    suspend fun toggleSleep(babyId: String) {
        val active = activeOf(babyId, EventType.SLEEP)
        if (active != null) stopTimer(active)
        else startTimer(babyId, EventType.SLEEP, JSONObject().put("kind", suggestedSleepKind()))
    }

    suspend fun suggestedSleepKind(): String {
        val s = prefs.current()
        return if (isNight(java.time.LocalTime.now().hour, s.nightStart, s.nightEnd)) Sleep.NIGHT else Sleep.NAP
    }

    // ---------- Crecimiento e hitos ----------

    fun growth(babyId: String): Flow<List<GrowthEntity>> = db.growth().observe(babyId)
    suspend fun growthList(babyId: String): List<GrowthEntity> = db.growth().list(babyId)

    suspend fun addGrowth(babyId: String, date: Long, weightKg: Double?, lengthCm: Double?, headCm: Double?) {
        val s = prefs.current()
        db.growth().upsert(GrowthEntity(newId(), s.familyId, babyId, date, weightKg, lengthCm, headCm, now()))
        afterLocalChange()
    }

    suspend fun deleteGrowth(g: GrowthEntity) {
        db.growth().upsert(g.copy(deleted = true, updatedAt = now(), dirty = true))
        afterLocalChange()
    }

    fun milestones(babyId: String): Flow<List<MilestoneEntity>> = db.milestones().observe(babyId)

    suspend fun toggleMilestone(babyId: String, key: String, achieved: Boolean) {
        val s = prefs.current()
        val id = "${babyId}_$key"
        val existing = db.milestones().get(id)
        val item = (existing ?: MilestoneEntity(id, s.familyId, babyId, key, now(), updatedAt = now()))
            .copy(achievedAt = if (achieved) now() else existing?.achievedAt ?: now(),
                deleted = !achieved, updatedAt = now(), dirty = true)
        db.milestones().upsert(item)
        afterLocalChange()
    }

    // ---------- Preferencias ----------

    suspend fun setUseOz(value: Boolean) = prefs.edit { it[Prefs.Keys.USE_OZ] = value }
    suspend fun setThemeMode(mode: ThemeMode) = prefs.edit { it[Prefs.Keys.THEME_MODE] = mode.name }
    suspend fun setNightHours(start: Int, end: Int) = prefs.edit {
        it[Prefs.Keys.NIGHT_START] = start.mod(24)
        it[Prefs.Keys.NIGHT_END] = end.mod(24)
    }

    // ---------- Sincronización (lo usa SyncManager) ----------

    internal val database: AppDatabase get() = db

    /** Aplica un cambio llegado de la nube: solo si es más reciente que lo local. */
    suspend fun mergeRemote(collection: String, m: Map<String, Any?>): Boolean = when (collection) {
        COL_BABIES -> Mappers.baby(m).let { r -> mergeIfNewer(db.babies().get(r.id)?.updatedAt, r.updatedAt) { db.babies().upsert(r) } }
        COL_CAREGIVERS -> Mappers.caregiver(m).let { r -> mergeIfNewer(db.caregivers().get(r.id)?.updatedAt, r.updatedAt) { db.caregivers().upsert(r) } }
        COL_EVENTS -> Mappers.event(m).let { r -> mergeIfNewer(db.events().get(r.id)?.updatedAt, r.updatedAt) { db.events().upsert(r) } }
        COL_GROWTH -> Mappers.growth(m).let { r -> mergeIfNewer(db.growth().get(r.id)?.updatedAt, r.updatedAt) { db.growth().upsert(r) } }
        COL_MILESTONES -> Mappers.milestone(m).let { r -> mergeIfNewer(db.milestones().get(r.id)?.updatedAt, r.updatedAt) { db.milestones().upsert(r) } }
        else -> false
    }

    /** Restaura un registro desde una copia de seguridad: lo adopta en la familia actual y lo sube. */
    suspend fun importMap(collection: String, m: Map<String, Any?>): Boolean {
        val fid = prefs.current().familyId
        return when (collection) {
            COL_BABIES -> Mappers.baby(m).copy(familyId = fid, dirty = true).let { r -> mergeIfNewer(db.babies().get(r.id)?.updatedAt, r.updatedAt) { db.babies().upsert(r) } }
            COL_CAREGIVERS -> Mappers.caregiver(m).copy(familyId = fid, dirty = true).let { r -> mergeIfNewer(db.caregivers().get(r.id)?.updatedAt, r.updatedAt) { db.caregivers().upsert(r) } }
            COL_EVENTS -> Mappers.event(m).copy(familyId = fid, dirty = true).let { r -> mergeIfNewer(db.events().get(r.id)?.updatedAt, r.updatedAt) { db.events().upsert(r) } }
            COL_GROWTH -> Mappers.growth(m).copy(familyId = fid, dirty = true).let { r -> mergeIfNewer(db.growth().get(r.id)?.updatedAt, r.updatedAt) { db.growth().upsert(r) } }
            COL_MILESTONES -> Mappers.milestone(m).copy(familyId = fid, dirty = true).let { r -> mergeIfNewer(db.milestones().get(r.id)?.updatedAt, r.updatedAt) { db.milestones().upsert(r) } }
            else -> false
        }
    }

    suspend fun finishImport() = afterLocalChange()

    /** Todo lo de la familia actual, para la copia de seguridad. */
    suspend fun exportAll(): Map<String, List<Map<String, Any?>>> {
        val fid = prefs.current().familyId
        return mapOf(
            COL_BABIES to db.babies().all(fid).map { Mappers.toMap(it) },
            COL_CAREGIVERS to db.caregivers().all(fid).map { Mappers.toMap(it) },
            COL_EVENTS to db.events().all(fid).map { Mappers.toMap(it) },
            COL_GROWTH to db.growth().all(fid).map { Mappers.toMap(it) },
            COL_MILESTONES to db.milestones().all(fid).map { Mappers.toMap(it) },
        )
    }

    private suspend fun mergeIfNewer(localUpdatedAt: Long?, remoteUpdatedAt: Long, write: suspend () -> Unit): Boolean {
        if (localUpdatedAt != null && localUpdatedAt >= remoteUpdatedAt) return false
        write()
        return true
    }

    companion object {
        const val COL_BABIES = "babies"
        const val COL_CAREGIVERS = "caregivers"
        const val COL_EVENTS = "events"
        const val COL_GROWTH = "growth"
        const val COL_MILESTONES = "milestones"
        val COLLECTIONS = listOf(COL_BABIES, COL_CAREGIVERS, COL_EVENTS, COL_GROWTH, COL_MILESTONES)
    }
}

/** ¿Es de noche según el horario configurado? Soporta horarios que cruzan medianoche. */
fun isNight(hour: Int, start: Int, end: Int): Boolean =
    if (start == end) false else if (start < end) hour in start until end else hour >= start || hour < end

object InviteCode {
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // sin 0/O ni 1/I
    private val random = SecureRandom()
    fun generate(): String = (1..6).map { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("")
}
