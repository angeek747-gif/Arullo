package com.arrullo.app.sync

import com.arrullo.app.data.Mappers
import com.arrullo.app.data.Repository
import com.arrullo.app.data.Repository.Companion.COL_BABIES
import com.arrullo.app.data.Repository.Companion.COL_CAREGIVERS
import com.arrullo.app.data.Repository.Companion.COL_EVENTS
import com.arrullo.app.data.Repository.Companion.COL_GROWTH
import com.arrullo.app.data.Repository.Companion.COL_MILESTONES
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/** Un registro listo para viajar: colección + mapa (mismo formato que Firestore y la copia). */
data class Record(val collection: String, val map: Map<String, Any?>) {
    val id: String get() = map["id"].toString()
    val updatedAt: Long get() = (map["updatedAt"] as? Number)?.toLong() ?: 0L
}

/** Cambios desde una marca de agua; [upTo] es el updatedAt más alto incluido en la consulta. */
data class Batch(val records: List<Record>, val upTo: Long)

/**
 * Arma y aplica lotes de cambios. Lo comparten la sincronización por Wi-Fi y por internet.
 * Gana siempre el cambio más reciente (updatedAt), igual que con Firebase.
 */
class ChangeSet(private val repo: Repository) {

    /** id → updatedAt de lo recién llegado, para no devolverle al otro teléfono lo que él mandó. */
    private val received = object : LinkedHashMap<String, Long>(512, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?) = size > 5_000
    }
    private val applyMutex = Mutex()

    suspend fun since(familyId: String, since: Long, skipEchoes: Boolean = true): Batch {
        val db = repo.database
        val all = buildList {
            db.babies().since(familyId, since).forEach { add(Record(COL_BABIES, Mappers.toMap(it))) }
            db.caregivers().since(familyId, since).forEach { add(Record(COL_CAREGIVERS, Mappers.toMap(it))) }
            db.events().since(familyId, since).forEach { add(Record(COL_EVENTS, Mappers.toMap(it))) }
            db.growth().since(familyId, since).forEach { add(Record(COL_GROWTH, Mappers.toMap(it))) }
            db.milestones().since(familyId, since).forEach { add(Record(COL_MILESTONES, Mappers.toMap(it))) }
        }
        val upTo = maxOf(since, all.maxOfOrNull { it.updatedAt } ?: since)
        val out = if (!skipEchoes) all else synchronized(received) {
            all.filter { received[it.id] != it.updatedAt }
        }
        return Batch(out, upTo)
    }

    /** Aplica registros recibidos. Devuelve cuántos cambiaron algo en este teléfono. */
    suspend fun apply(familyId: String, records: List<Record>): Int = applyMutex.withLock {
        var changed = 0
        for (r in records) {
            // Nunca mezclar datos de otra familia.
            if (r.map["familyId"]?.toString() != familyId) continue
            synchronized(received) { received[r.id] = r.updatedAt }
            if (repo.mergeRemote(r.collection, r.map)) changed++
        }
        if (changed > 0) repo.refreshSurfaces()
        changed
    }

    // ---------- JSON ----------

    fun toJson(records: List<Record>): JSONArray = JSONArray().apply {
        records.forEach { r ->
            val obj = JSONObject()
            r.map.forEach { (k, v) -> obj.put(k, v ?: JSONObject.NULL) }
            put(JSONObject().put("c", r.collection).put("m", obj))
        }
    }

    fun fromJson(array: JSONArray?): List<Record> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val item = array.optJSONObject(i) ?: return@mapNotNull null
            val col = item.optString("c")
            val obj = item.optJSONObject("m") ?: return@mapNotNull null
            val map = buildMap<String, Any?> {
                obj.keys().forEach { k ->
                    val v = obj.get(k)
                    put(k, if (v == JSONObject.NULL) null else v)
                }
            }
            if (col.isBlank() || map["id"] == null) null else Record(col, map)
        }
    }
}
