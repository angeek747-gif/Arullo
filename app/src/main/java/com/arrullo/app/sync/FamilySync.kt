package com.arrullo.app.sync

import android.content.Context
import android.util.Log
import com.arrullo.app.data.Prefs
import com.arrullo.app.data.Repository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Punto único de la sincronización familiar. Combina:
 *  - Wi-Fi (LanSync): teléfonos en la misma red, directo y sin internet.
 *  - Internet (RelaySync): ntfy.sh, cifrado, para cuando están lejos.
 *  - Firebase (SyncManager): solo si la app se compiló con google-services.json.
 *
 * Todas las vías mueven los mismos registros y gana siempre el cambio más reciente,
 * así que pueden funcionar a la vez sin pisarse.
 */
class FamilySync(
    context: Context,
    private val repo: Repository,
    private val prefs: Prefs,
) {
    val firebase = SyncManager(context, repo, prefs)
    private val changes = ChangeSet(repo)
    val lan = LanSync(context, changes, prefs)
    val relay = RelaySync(changes, prefs)

    /** Wi-Fi e internet funcionan siempre, sin configurar nada. */
    val isConfigured: Boolean get() = true

    /** Teléfonos de la familia conectados ahora por Wi-Fi. */
    val lanPeers: StateFlow<Int> get() = lan.peers
    /** true mientras está conectado al canal de internet. */
    val internetConnected: StateFlow<Boolean> get() = relay.connected

    private val keyMutex = Mutex()
    private var startJob: Job? = null

    // ---------- Identidad ----------

    private suspend fun deviceId(): String = keyMutex.withLock {
        prefs.string(Prefs.Keys.DEVICE_ID).ifBlank {
            val id = SyncCrypto.hex(SyncCrypto.randomBytes(8))
            prefs.edit { it[Prefs.Keys.DEVICE_ID] = id }
            id
        }
    }

    /** Secreto familiar. Quien creó la familia lo genera la primera vez; quien se une lo recibe. */
    private suspend fun secret(): ByteArray = keyMutex.withLock {
        val stored = prefs.string(Prefs.Keys.SYNC_SECRET)
        if (stored.isNotBlank()) return@withLock SyncCrypto.unb64(stored)
        val fresh = SyncCrypto.randomBytes(32)
        prefs.edit { it[Prefs.Keys.SYNC_SECRET] = SyncCrypto.b64(fresh) }
        // El historial existente no se sube a internet: pasa por Wi-Fi cuando el otro se une.
        relay.skipHistory(System.currentTimeMillis())
        fresh
    }

    // ---------- Unirse con código ----------

    /**
     * Pide el secreto familiar al teléfono que tiene este código. Prueba a la vez por Wi-Fi
     * y por internet; el otro teléfono solo necesita tener Arrullo abierto.
     * Devuelve el id de la familia (después hay que llamar a Repository.completeJoin).
     */
    suspend fun joinWithCode(rawCode: String): String {
        val code = rawCode.trim().uppercase()
        if (code.length != 6) throw SyncException("El código tiene 6 caracteres.")
        if (firebase.isConfigured) {
            runCatching { return firebase.joinWithCode(code) }
                .onFailure { Log.w(TAG, "Firebase no encontró el código, probando Wi-Fi/internet", it) }
        }
        val welcome = coroutineScope {
            val result = CompletableDeferred<Welcome?>()
            val viaLan = launch { runCatching { lan.requestJoin(code) }.getOrNull()?.let { result.complete(it) } }
            val viaNet = launch { runCatching { relay.requestJoin(code) }.getOrNull()?.let { result.complete(it) } }
            launch {
                viaLan.join()
                viaNet.join()
                result.complete(null)
            }
            val w = result.await()
            coroutineContext.cancelChildren()
            w
        } ?: throw SyncException(
            "No encontramos ese código. Abre Arrullo en el otro teléfono, revisa el código y vuelve a intentarlo."
        )
        keyMutex.withLock {
            prefs.edit { it[Prefs.Keys.SYNC_SECRET] = SyncCrypto.b64(welcome.secret) }
        }
        // Si nos unimos por internet, al conectar pedimos lo de los últimos días.
        relay.markNeedsCatchUp()
        return welcome.familyId
    }

    // ---------- Escucha (app abierta) ----------

    fun startListening(scope: CoroutineScope) {
        stopListening()
        firebase.startListening(scope)
        startJob = scope.launch(Dispatchers.IO) {
            try {
                val s = prefs.current()
                if (!s.onboarded || s.familyId.isBlank()) return@launch
                val secret = secret()
                val keys = SyncCrypto.FamilyKeys(secret)
                val dev = deviceId()
                val host = HostInfo(s.familyId, secret, s.inviteCode)
                ensureActive()
                lan.start(scope, keys, s.familyId, dev, host)
                relay.start(scope, keys, s.familyId, dev, host)
                runCatching { relay.publishPending(keys, s.familyId, dev) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo iniciar la sincronización", e)
            }
        }
    }

    fun stopListening() {
        startJob?.cancel()
        startJob = null
        firebase.stopListening()
        lan.stop()
        relay.stop()
    }

    // ---------- Subida (tras cada cambio local; la llama SyncWorker) ----------

    suspend fun pushAll() {
        var failure: Exception? = null
        if (firebase.isConfigured) {
            try { firebase.pushAll() } catch (e: Exception) { failure = e }
        }
        val s = prefs.current()
        if (!s.onboarded || s.familyId.isBlank()) return
        val keys = SyncCrypto.FamilyKeys(secret())
        runCatching { lan.pushPending(s.familyId) }
        try {
            relay.publishPending(keys, s.familyId, deviceId())
        } catch (e: Exception) {
            failure = e
        }
        failure?.let { throw it }
    }

    private companion object {
        const val TAG = "ArrulloFamilySync"
    }
}
