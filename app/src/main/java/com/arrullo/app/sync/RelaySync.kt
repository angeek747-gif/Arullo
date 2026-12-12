package com.arrullo.app.sync

import android.util.Log
import com.arrullo.app.data.Prefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Datos de la familia que el teléfono anfitrión entrega a quien se une. */
data class Welcome(val familyId: String, val secret: ByteArray, val code: String)

/** Lo que necesita un anfitrión para responder a quien se une con el código. */
data class HostInfo(val familyId: String, val secret: ByteArray, val code: String)

/**
 * Sincronización por internet a través de ntfy.sh (servicio público, gratis, sin cuenta).
 *
 * - Todo va cifrado con la llave de la familia: ntfy solo guarda texto ilegible.
 * - ntfy guarda los mensajes unas 12 horas. Si un teléfono estuvo más tiempo apagado,
 *   pide al otro que reenvíe lo reciente ("want"); en casa, el Wi-Fi iguala todo.
 * - Solo se escucha con la app abierta; los cambios hechos con la app cerrada (widget,
 *   notificación) se publican desde SyncWorker.
 */
class RelaySync(
    private val changes: ChangeSet,
    private val prefs: Prefs,
) {
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    private var job: Job? = null
    private val publishMutex = Mutex()
    @Volatile private var lastWantAnswered = 0L

    // ---------- Escucha ----------

    fun start(scope: CoroutineScope, keys: SyncCrypto.FamilyKeys, familyId: String, deviceId: String, host: HostInfo) {
        stop()
        job = scope.launch(Dispatchers.IO) {
            var backoff = 2_000L
            var catchUpAsked = false
            while (isActive) {
                try {
                    if (!catchUpAsked) {
                        catchUpAsked = true
                        askCatchUpIfNeeded(keys, deviceId)
                    }
                    listen(keys, familyId, deviceId, host)
                    backoff = 2_000L
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "ntfy desconectado: ${e.message}")
                }
                _connected.value = false
                delay(backoff)
                backoff = (backoff * 2).coerceAtMost(60_000L)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        _connected.value = false
    }

    private suspend fun listen(keys: SyncCrypto.FamilyKeys, familyId: String, deviceId: String, host: HostInfo) {
        val inviteTopic = SyncCrypto.inviteTopic(host.code)
        val lastTime = prefs.syncLong(K_LAST_TIME)
        val nowSec = System.currentTimeMillis() / 1000
        // ntfy guarda ~12 h; pedimos desde el último mensaje visto (o 12 h si nunca hubo).
        val since = if (lastTime > nowSec - 12 * 3600) lastTime.toString() else "12h"
        val conn = open("$BASE/${keys.topic},$inviteTopic/json?since=$since", readTimeoutMs = 75_000)
        readLines(conn) { line ->
            val msg = runCatching { JSONObject(line) }.getOrNull() ?: return@readLines false
            when (msg.optString("event")) {
                "open" -> _connected.value = true
                "message" -> {
                    val topic = msg.optString("topic")
                    val time = msg.optLong("time")
                    val body = msg.optString("message")
                    if (topic == keys.topic) {
                        handleFamilyMessage(keys, familyId, deviceId, body)
                        prefs.raiseSyncLong(K_LAST_TIME, time)
                    } else if (topic == inviteTopic && time > nowSec - 180) {
                        handleInvite(inviteTopic, body, host)
                    }
                }
            }
            false
        }
    }

    private suspend fun handleFamilyMessage(keys: SyncCrypto.FamilyKeys, familyId: String, deviceId: String, body: String) {
        val payload = runCatching { JSONObject(SyncCrypto.openJson(keys.enc, body)) }.getOrNull() ?: return
        if (payload.optString("dev") == deviceId) return
        when (payload.optString("t")) {
            "chg" -> {
                val records = changes.fromJson(payload.optJSONArray("r"))
                changes.apply(familyId, records)
                records.maxOfOrNull { it.updatedAt }?.let { prefs.raiseSyncLong(K_RECV_UP_TO, it) }
            }
            "want" -> {
                // Otro teléfono estuvo desconectado: reenviamos lo reciente (máx. una vez cada 10 min).
                val now = System.currentTimeMillis()
                if (now - lastWantAnswered < 10 * 60_000L) return
                lastWantAnswered = now
                val floor = now - 3 * 24 * 3600_000L
                val since = payload.optLong("since").coerceAtLeast(floor)
                publishRecords(keys, deviceId, changes.since(familyId, since, skipEchoes = false).records)
            }
        }
    }

    /** Si este teléfono estuvo más de ~11 h sin escuchar, pide a los demás lo que se perdió. */
    private suspend fun askCatchUpIfNeeded(keys: SyncCrypto.FamilyKeys, deviceId: String) {
        val lastTime = prefs.syncLong(K_LAST_TIME)
        if (lastTime == 0L) return
        if (lastTime > System.currentTimeMillis() / 1000 - 11 * 3600) return
        val since = (prefs.syncLong(K_RECV_UP_TO) - 3600_000L).coerceAtLeast(0L)
        val json = JSONObject().put("t", "want").put("dev", deviceId).put("since", since).toString()
        runCatching { post(keys.topic, SyncCrypto.sealJson(keys.enc, json)) }
    }

    // ---------- Publicación ----------

    /** Publica todo lo cambiado desde la última vez. Lo llama SyncWorker tras cada cambio local. */
    suspend fun publishPending(keys: SyncCrypto.FamilyKeys, familyId: String, deviceId: String) = publishMutex.withLock {
        val sentUpTo = prefs.syncLong(K_SENT_UP_TO)
        val batch = changes.since(familyId, sentUpTo)
        if (batch.records.isNotEmpty()) publishRecords(keys, deviceId, batch.records)
        prefs.raiseSyncLong(K_SENT_UP_TO, batch.upTo)
    }

    /** Tras unirse: al conectar, pedir a los demás lo de los últimos días. */
    suspend fun markNeedsCatchUp() = prefs.setSyncLong(K_LAST_TIME, 1L)

    /** No subir todo el historial a ntfy: el historial pasa por Wi-Fi al unirse. */
    suspend fun skipHistory(upTo: Long) = prefs.raiseSyncLong(K_SENT_UP_TO, upTo)

    private suspend fun publishRecords(keys: SyncCrypto.FamilyKeys, deviceId: String, records: List<Record>) {
        if (records.isEmpty()) return
        for (body in pack(keys, deviceId, records)) post(keys.topic, body)
    }

    /** Parte los registros en mensajes que caben en el límite de ntfy (4 KB). */
    private fun pack(keys: SyncCrypto.FamilyKeys, deviceId: String, records: List<Record>): List<String> {
        val json = JSONObject().put("t", "chg").put("dev", deviceId).put("r", changes.toJson(records)).toString()
        val sealed = SyncCrypto.sealJson(keys.enc, json)
        if (sealed.length <= MAX_BODY || records.size == 1) return listOf(sealed)
        val half = records.size / 2
        return pack(keys, deviceId, records.subList(0, half)) + pack(keys, deviceId, records.subList(half, records.size))
    }

    // ---------- Unirse con código ----------

    /** Anfitrión: alguien escribió nuestro código; le enviamos el secreto cifrado con ese código. */
    private suspend fun handleInvite(inviteTopic: String, body: String, host: HostInfo) {
        val msg = runCatching { JSONObject(body) }.getOrNull() ?: return
        if (msg.optString("t") != "join") return
        val nonce = msg.optString("nonce")
        if (nonce.isBlank()) return
        val box = sealWelcome(host, SyncCrypto.unb64(nonce))
        runCatching { post(inviteTopic, JSONObject().put("t", "welcome").put("nonce", nonce).put("box", box).toString()) }
    }

    /** Quien se une: pide el secreto por internet. El otro teléfono debe tener Arrullo abierto. */
    suspend fun requestJoin(code: String, timeoutMs: Long = 60_000): Welcome? = withContext(Dispatchers.IO) {
        val topic = SyncCrypto.inviteTopic(code)
        val nonce = SyncCrypto.randomBytes(16)
        val nonceB64 = SyncCrypto.b64(nonce)
        val joinBody = JSONObject().put("t", "join").put("nonce", nonceB64).toString()
        var result: Welcome? = null
        try {
            withTimeoutOrNull(timeoutMs) {
                coroutineScope {
                    val conn = open("$BASE/$topic/json?since=${System.currentTimeMillis() / 1000}", readTimeoutMs = 70_000)
                    // Repetimos la petición cada 10 s por si el otro teléfono abre la app un poco después.
                    val asker = launch {
                        delay(1_500)
                        while (isActive) {
                            runCatching { post(topic, joinBody) }
                            delay(10_000)
                        }
                    }
                    try {
                        readLines(conn) { line ->
                            val msg = runCatching { JSONObject(line) }.getOrNull() ?: return@readLines false
                            if (msg.optString("event") != "message") return@readLines false
                            val body = runCatching { JSONObject(msg.optString("message")) }.getOrNull()
                            if (body?.optString("t") == "welcome" && body.optString("nonce") == nonceB64) {
                                result = openWelcome(code, nonce, body.optString("box"))
                            }
                            result != null
                        }
                    } finally {
                        asker.cancel()
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Unirse por internet falló: ${e.message}")
        }
        result
    }

    // ---------- HTTP ----------

    private fun open(url: String, readTimeoutMs: Int): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = readTimeoutMs
            setRequestProperty("User-Agent", "Arrullo")
        }

    private fun post(topic: String, body: String) {
        val conn = (URL("$BASE/$topic").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("User-Agent", "Arrullo")
            setRequestProperty("Content-Type", "text/plain; charset=utf-8")
            setRequestProperty("X-Firebase", "no") // que ntfy no lo reenvíe a terceros
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray()) }
            val code = conn.responseCode
            if (code !in 200..299) throw java.io.IOException("ntfy respondió $code")
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Lee líneas de una conexión abierta hasta que [onLine] devuelva true o se corte.
     * Cancelar la corrutina cierra la conexión al instante.
     */
    private suspend fun readLines(conn: HttpURLConnection, onLine: suspend (String) -> Boolean) {
        val reader = suspendBlocking(conn) {
            val code = conn.responseCode
            if (code !in 200..299) throw java.io.IOException("ntfy respondió $code")
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8))
        }
        try {
            while (true) {
                val line = suspendBlocking(conn) { reader.readLine() } ?: return
                if (line.isNotBlank() && onLine(line)) return
            }
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    private suspend fun <T> suspendBlocking(conn: HttpURLConnection, block: () -> T): T =
        suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { runCatching { conn.disconnect() } }
            thread(isDaemon = true, name = "arrullo-ntfy") {
                try {
                    val value = block()
                    if (cont.isActive) cont.resume(value)
                } catch (e: Throwable) {
                    if (cont.isActive) cont.resumeWithException(e)
                }
            }
        }

    companion object {
        private const val TAG = "ArrulloRelay"
        private const val BASE = "https://ntfy.sh"
        private const val MAX_BODY = 3_900
        private const val K_LAST_TIME = "relay_last_time"
        private const val K_SENT_UP_TO = "relay_sent_up_to"
        private const val K_RECV_UP_TO = "relay_recv_up_to"

        fun sealWelcome(host: HostInfo, nonce: ByteArray): String {
            val json = JSONObject()
                .put("familyId", host.familyId)
                .put("secret", SyncCrypto.b64(host.secret))
                .put("code", host.code)
                .toString()
            return SyncCrypto.seal(SyncCrypto.codeKey(host.code, nonce), json.toByteArray())
        }

        /** null si el código no corresponde (otra familia o código mal escrito). */
        fun openWelcome(code: String, nonce: ByteArray, box: String): Welcome? = runCatching {
            val json = JSONObject(String(SyncCrypto.open(SyncCrypto.codeKey(code, nonce), box), Charsets.UTF_8))
            Welcome(json.getString("familyId"), SyncCrypto.unb64(json.getString("secret")), json.getString("code"))
        }.getOrNull()
    }
}
