package com.arrullo.app.sync

import android.content.Context
import android.util.Log
import com.arrullo.app.data.Mappers
import com.arrullo.app.data.Prefs
import com.arrullo.app.data.Repository
import com.arrullo.app.data.Repository.Companion.COLLECTIONS
import com.arrullo.app.data.Repository.Companion.COL_BABIES
import com.arrullo.app.data.Repository.Companion.COL_CAREGIVERS
import com.arrullo.app.data.Repository.Companion.COL_EVENTS
import com.arrullo.app.data.Repository.Companion.COL_GROWTH
import com.arrullo.app.data.Repository.Companion.COL_MILESTONES
import com.arrullo.app.data.Settings
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.Date

class SyncException(message: String) : Exception(message)

/**
 * Sincronización familiar sin servidores propios (Firebase, capa gratuita).
 *
 * Estructura en la nube:
 *   invites/{código}                       -> { familyId }
 *   families/{familyId}/members/{uid}      -> pertenencia (la usan las reglas de seguridad)
 *   families/{familyId}/{colección}/{id}   -> babies, caregivers, events, growth, milestones
 *
 * Cada documento lleva "serverTs" (hora del servidor) para descargar solo lo nuevo.
 */
class SyncManager(
    private val context: Context,
    private val repo: Repository,
    private val prefs: Prefs,
) {
    /** true si la app se compiló con google-services.json. */
    val isConfigured: Boolean
        get() = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    private val firestore: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val pushMutex = Mutex()
    private val listeners = mutableListOf<ListenerRegistration>()
    private var listenJob: Job? = null

    private suspend fun uid(): String =
        auth.currentUser?.uid
            ?: auth.signInAnonymously().await().user?.uid
            ?: throw SyncException("No se pudo conectar con la nube familiar.")

    private fun family(familyId: String) = firestore.collection("families").document(familyId)

    // ---------- Unirse con código ----------

    suspend fun joinWithCode(rawCode: String): String {
        if (!isConfigured) throw SyncException("La sincronización familiar no está activada en esta copia de la app.")
        val code = rawCode.trim().uppercase()
        if (code.length != 6) throw SyncException("El código tiene 6 caracteres.")
        val uid = uid()
        val snap = firestore.collection("invites").document(code).get().await()
        val familyId = snap.getString("familyId")
            ?: throw SyncException("No encontramos ese código. Revísalo e inténtalo de nuevo.")
        family(familyId).collection("members").document(uid)
            .set(mapOf("joinedAt" to FieldValue.serverTimestamp())).await()
        return familyId
    }

    /** La primera vez, publica la familia y su código de invitación. */
    private suspend fun ensureRegistered(s: Settings) {
        if (s.familyRegistered) return
        val uid = uid()
        family(s.familyId).collection("members").document(uid)
            .set(mapOf("joinedAt" to FieldValue.serverTimestamp())).await()
        family(s.familyId)
            .set(mapOf("inviteCode" to s.inviteCode, "createdAt" to FieldValue.serverTimestamp()), SetOptions.merge())
            .await()
        firestore.collection("invites").document(s.inviteCode)
            .set(mapOf("familyId" to s.familyId, "createdAt" to FieldValue.serverTimestamp())).await()
        prefs.edit { it[Prefs.Keys.FAMILY_REGISTERED] = true }
    }

    // ---------- Subida ----------

    suspend fun pushAll() = pushMutex.withLock {
        if (!isConfigured) return@withLock
        val s = prefs.current()
        if (!s.onboarded || s.familyId.isBlank()) return@withLock
        uid()
        ensureRegistered(s)
        val db = repo.database
        push(s.familyId, COL_BABIES, db.babies().dirty().filter { it.familyId == s.familyId },
            { Mappers.toMap(it) }) { db.babies().markClean(it.id, it.updatedAt) }
        push(s.familyId, COL_CAREGIVERS, db.caregivers().dirty().filter { it.familyId == s.familyId },
            { Mappers.toMap(it) }) { db.caregivers().markClean(it.id, it.updatedAt) }
        push(s.familyId, COL_EVENTS, db.events().dirty().filter { it.familyId == s.familyId },
            { Mappers.toMap(it) }) { db.events().markClean(it.id, it.updatedAt) }
        push(s.familyId, COL_GROWTH, db.growth().dirty().filter { it.familyId == s.familyId },
            { Mappers.toMap(it) }) { db.growth().markClean(it.id, it.updatedAt) }
        push(s.familyId, COL_MILESTONES, db.milestones().dirty().filter { it.familyId == s.familyId },
            { Mappers.toMap(it) }) { db.milestones().markClean(it.id, it.updatedAt) }
    }

    private suspend fun <T> push(
        familyId: String,
        collection: String,
        items: List<T>,
        toMap: (T) -> Map<String, Any?>,
        markClean: suspend (T) -> Unit,
    ) {
        if (items.isEmpty()) return
        val ref = family(familyId).collection(collection)
        items.chunked(400).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { item ->
                val m = toMap(item)
                batch.set(ref.document(m["id"].toString()), m + ("serverTs" to FieldValue.serverTimestamp()))
            }
            batch.commit().await()
            chunk.forEach { markClean(it) }
        }
    }

    // ---------- Bajada en tiempo real ----------

    fun startListening(scope: CoroutineScope) {
        stopListening()
        if (!isConfigured) return
        listenJob = scope.launch(Dispatchers.IO) {
            try {
                val s = prefs.current()
                if (!s.onboarded || s.familyId.isBlank()) return@launch
                uid()
                ensureRegistered(s)
                for (col in COLLECTIONS) {
                    val since = prefs.lastPull(col)
                    val query = family(s.familyId).collection(col)
                        .whereGreaterThan("serverTs", Timestamp(Date(since)))
                    val reg = query.addSnapshotListener { snap, err ->
                        if (err != null || snap == null) {
                            if (err != null) Log.w(TAG, "Escucha de $col falló", err)
                            return@addSnapshotListener
                        }
                        scope.launch(Dispatchers.IO) { applySnapshot(col, snap) }
                    }
                    synchronized(listeners) { listeners += reg }
                }
                pushAll()
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo iniciar la sincronización", e)
            }
        }
    }

    fun stopListening() {
        listenJob?.cancel()
        listenJob = null
        synchronized(listeners) {
            listeners.forEach { it.remove() }
            listeners.clear()
        }
    }

    private suspend fun applySnapshot(collection: String, snap: QuerySnapshot) {
        var maxTs = 0L
        var changed = false
        for (change in snap.documentChanges) {
            if (change.type == DocumentChange.Type.REMOVED) continue
            val doc = change.document
            if (doc.metadata.hasPendingWrites()) continue
            val ts = doc.getTimestamp("serverTs")?.toDate()?.time ?: continue
            if (ts > maxTs) maxTs = ts
            if (repo.mergeRemote(collection, doc.data)) changed = true
        }
        if (maxTs > 0L) prefs.setLastPull(collection, maxTs)
        if (changed) repo.refreshSurfaces()
    }

    private companion object {
        const val TAG = "ArrulloSync"
    }
}
