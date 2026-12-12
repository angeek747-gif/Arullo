@file:Suppress("DEPRECATION") // NsdServiceInfo.host: la alternativa solo existe desde Android 14

package com.arrullo.app.sync

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import com.arrullo.app.data.Prefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Sincronización por Wi-Fi, sin internet ni servidores.
 *
 * Con la app abierta, cada teléfono se anuncia en la red local (mDNS/NSD) como
 * "arrullo-<etiqueta de familia>-<teléfono>" y busca a los demás de su familia. Al
 * encontrarse abren una conexión directa, cifrada con la llave familiar, se pasan lo que
 * le falta al otro y la mantienen abierta para enviar cada cambio al instante.
 * Una vez al día hacen un repaso completo, por si algo se perdió por otra vía.
 */
class LanSync(
    context: Context,
    private val changes: ChangeSet,
    private val prefs: Prefs,
) {
    private val nsd = context.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager

    private val _peers = MutableStateFlow(0)
    /** Cuántos teléfonos de la familia están conectados ahora mismo por Wi-Fi. */
    val peers: StateFlow<Int> = _peers

    private var job: Job? = null
    private var server: ServerSocket? = null
    private var registration: NsdManager.RegistrationListener? = null
    private var discovery: NsdManager.DiscoveryListener? = null
    private val sessions = ConcurrentHashMap<String, Session>()
    private val connecting: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val sockets: MutableSet<Socket> = ConcurrentHashMap.newKeySet()

    private class Session(val writer: BufferedWriter, val keys: SyncCrypto.FamilyKeys) {
        /** updatedAt más alto ya enviado a este teléfono; -1 hasta que nos diga qué le falta. */
        @Volatile var sentUpTo = -1L

        fun send(json: JSONObject) {
            val line = SyncCrypto.sealJson(keys.enc, json.toString())
            synchronized(writer) {
                writer.write(line)
                writer.newLine()
                writer.flush()
            }
        }
    }

    // ---------- Arranque y parada ----------

    fun start(scope: CoroutineScope, keys: SyncCrypto.FamilyKeys, familyId: String, deviceId: String, host: HostInfo) {
        stop()
        val myTag = deviceId.take(8)
        job = scope.launch(Dispatchers.IO) {
            try {
                val srv = ServerSocket(0)
                server = srv
                launch { acceptLoop(srv, keys, familyId, deviceId, host) }

                val toResolve = Channel<NsdServiceInfo>(Channel.UNLIMITED)
                launch {
                    for (info in toResolve) {
                        val peerTag = parseName(info.serviceName)?.second ?: continue
                        if (sessions.containsKey(peerTag) || !connecting.add(peerTag)) continue
                        try {
                            val resolved = resolve(info) ?: continue
                            connectAndSync(resolved, keys, familyId, deviceId)
                        } finally {
                            connecting.remove(peerTag)
                        }
                    }
                }

                register("arrullo-${keys.lanTag}-$myTag", srv.localPort)
                discover { info ->
                    val (tag, peerTag) = parseName(info.serviceName) ?: return@discover
                    // Solo conecta el de etiqueta menor, así no se abren dos conexiones.
                    if (tag == keys.lanTag && peerTag != myTag && myTag < peerTag) toResolve.trySend(info)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo iniciar el Wi-Fi: ${e.message}")
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        registration?.let { runCatching { nsd.unregisterService(it) } }
        registration = null
        discovery?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        discovery = null
        runCatching { server?.close() }
        server = null
        sockets.forEach { runCatching { it.close() } }
        sockets.clear()
        sessions.clear()
        connecting.clear()
        _peers.value = 0
    }

    /** Envía lo nuevo a todos los teléfonos conectados por Wi-Fi. */
    suspend fun pushPending(familyId: String) = withContext(Dispatchers.IO) {
        for (session in sessions.values) {
            if (session.sentUpTo < 0) continue
            runCatching { sendSince(session, familyId, session.sentUpTo, full = false) }
        }
    }

    // ---------- Conexiones ----------

    private suspend fun acceptLoop(srv: ServerSocket, keys: SyncCrypto.FamilyKeys, familyId: String, deviceId: String, host: HostInfo) =
        withContext(Dispatchers.IO) {
            val scope = this
            while (isActive) {
                val socket = try {
                    srv.accept()
                } catch (e: Exception) {
                    return@withContext // servidor cerrado
                }
                scope.launch { handleIncoming(socket, keys, familyId, deviceId, host) }
            }
        }

    private suspend fun handleIncoming(socket: Socket, keys: SyncCrypto.FamilyKeys, familyId: String, deviceId: String, host: HostInfo) {
        sockets += socket
        try {
            socket.soTimeout = 15_000
            val reader = socket.getInputStream().bufferedReader()
            val writer = socket.getOutputStream().bufferedWriter()
            val first = JSONObject(reader.readLine() ?: return)
            when (first.optString("t")) {
                "join" -> {
                    // Alguien escribió un código: respondemos cifrado con NUESTRO código.
                    // Si no coincide con el suyo, no podrá abrirlo.
                    val nonce = SyncCrypto.unb64(first.getString("nonce"))
                    writer.write(JSONObject().put("t", "welcome").put("box", RelaySync.sealWelcome(host, nonce)).toString())
                    writer.newLine()
                    writer.flush()
                }
                "hello" -> {
                    if (first.optString("tag") != keys.lanTag) return
                    val peer = first.optString("dev").take(8)
                    if (peer.isBlank()) return
                    writer.write(JSONObject().put("t", "hello").put("dev", deviceId).toString())
                    writer.newLine()
                    writer.flush()
                    runSession(socket, reader, writer, peer, keys, familyId)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Conexión entrante cerrada: ${e.message}")
        } finally {
            sockets -= socket
            runCatching { socket.close() }
        }
    }

    private suspend fun connectAndSync(info: NsdServiceInfo, keys: SyncCrypto.FamilyKeys, familyId: String, deviceId: String) {
        val address = info.host ?: return
        val socket = Socket()
        sockets += socket
        try {
            socket.connect(InetSocketAddress(address, info.port), 5_000)
            socket.soTimeout = 15_000
            val reader = socket.getInputStream().bufferedReader()
            val writer = socket.getOutputStream().bufferedWriter()
            writer.write(JSONObject().put("t", "hello").put("tag", keys.lanTag).put("dev", deviceId).toString())
            writer.newLine()
            writer.flush()
            val reply = JSONObject(reader.readLine() ?: return)
            val peer = reply.optString("dev").take(8)
            if (reply.optString("t") != "hello" || peer.isBlank()) return
            runSession(socket, reader, writer, peer, keys, familyId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "No se pudo conectar por Wi-Fi: ${e.message}")
        } finally {
            sockets -= socket
            runCatching { socket.close() }
        }
    }

    private suspend fun runSession(
        socket: Socket,
        reader: BufferedReader,
        writer: BufferedWriter,
        peer: String,
        keys: SyncCrypto.FamilyKeys,
        familyId: String,
    ) = withContext(Dispatchers.IO) {
        val session = Session(writer, keys)
        if (sessions.putIfAbsent(peer, session) != null) return@withContext // ya conectados
        _peers.value = sessions.size
        val pinger = launch {
            while (isActive) {
                delay(30_000)
                runCatching { session.send(JSONObject().put("t", "ping")) }
            }
        }
        try {
            socket.soTimeout = 95_000
            // Le decimos qué nos falta: desde lo último recibido, o todo una vez al día.
            val fullDue = System.currentTimeMillis() - prefs.syncLong("lan_full_$peer") > 24 * 3600_000L
            val since = if (fullDue) 0L else prefs.syncLong("lan_from_$peer")
            session.send(JSONObject().put("t", "want").put("since", since))

            while (isActive) {
                val line = reader.readLine() ?: break
                val msg = JSONObject(SyncCrypto.openJson(keys.enc, line))
                when (msg.optString("t")) {
                    "want" -> {
                        val wanted = msg.optLong("since")
                        sendSince(session, familyId, wanted, full = wanted == 0L)
                    }
                    "chg" -> {
                        changes.apply(familyId, changes.fromJson(msg.optJSONArray("r")))
                        if (msg.optBoolean("last")) {
                            prefs.raiseSyncLong("lan_from_$peer", msg.optLong("upTo"))
                            if (msg.optBoolean("full")) prefs.setSyncLong("lan_full_$peer", System.currentTimeMillis())
                        }
                    }
                }
            }
        } finally {
            pinger.cancel()
            sessions.remove(peer, session)
            _peers.value = sessions.size
        }
    }

    /** Envía en trozos de 300 registros todo lo cambiado después de [since]. */
    private suspend fun sendSince(session: Session, familyId: String, since: Long, full: Boolean) {
        val batch = changes.since(familyId, since, skipEchoes = !full)
        val chunks = batch.records.chunked(300).ifEmpty { listOf(emptyList()) }
        if (!full && batch.records.isEmpty() && session.sentUpTo >= 0) {
            session.sentUpTo = maxOf(session.sentUpTo, batch.upTo)
            return
        }
        chunks.forEachIndexed { i, chunk ->
            val last = i == chunks.lastIndex
            val msg = JSONObject().put("t", "chg").put("r", changes.toJson(chunk)).put("last", last)
            if (last) msg.put("upTo", batch.upTo).put("full", full)
            session.send(msg)
        }
        session.sentUpTo = maxOf(session.sentUpTo, batch.upTo)
    }

    // ---------- Unirse con código por Wi-Fi ----------

    /** Busca en el Wi-Fi un teléfono con Arrullo abierto que tenga este código. */
    suspend fun requestJoin(code: String, timeoutMs: Long = 60_000): Welcome? = withContext(Dispatchers.IO) {
        val found = Channel<NsdServiceInfo>(Channel.UNLIMITED)
        val tried = mutableSetOf<String>()
        var listener: NsdManager.DiscoveryListener? = null
        try {
            withTimeoutOrNull(timeoutMs) {
                listener = startDiscovery { info ->
                    if (info.serviceName.startsWith("arrullo-")) found.trySend(info)
                }
                for (info in found) {
                    if (!tried.add(info.serviceName)) continue
                    val resolved = resolve(info)
                    if (resolved == null) {
                        tried.remove(info.serviceName)
                        continue
                    }
                    val welcome = askWelcome(resolved, code)
                    if (welcome != null) return@withTimeoutOrNull welcome
                }
                null
            }
        } finally {
            listener?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        }
    }

    private fun askWelcome(info: NsdServiceInfo, code: String): Welcome? = runCatching {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(info.host, info.port), 5_000)
            socket.soTimeout = 15_000
            val nonce = SyncCrypto.randomBytes(16)
            val writer = socket.getOutputStream().bufferedWriter()
            writer.write(JSONObject().put("t", "join").put("nonce", SyncCrypto.b64(nonce)).toString())
            writer.newLine()
            writer.flush()
            val reply = JSONObject(socket.getInputStream().bufferedReader().readLine() ?: return@use null)
            if (reply.optString("t") != "welcome") return@use null
            RelaySync.openWelcome(code, nonce, reply.optString("box"))
        }
    }.getOrNull()

    // ---------- NSD (mDNS) ----------

    private fun register(name: String, servicePort: Int) {
        val info = NsdServiceInfo().apply {
            serviceName = name
            serviceType = SERVICE_TYPE
            port = servicePort
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {}
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                Log.w(TAG, "Registro NSD falló: $errorCode")
            }
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
        }
        registration = listener
        nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
    }

    private fun discover(onFound: (NsdServiceInfo) -> Unit) {
        discovery = startDiscovery(onFound)
    }

    private fun startDiscovery(onFound: (NsdServiceInfo) -> Unit): NsdManager.DiscoveryListener {
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onServiceFound(info: NsdServiceInfo) {
                if (info.serviceType.contains("_arrullo")) onFound(info)
            }
            override fun onServiceLost(info: NsdServiceInfo) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.w(TAG, "Búsqueda NSD falló: $errorCode")
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
        nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        return listener
    }

    /** Resuelve dirección y puerto (de uno en uno: Android no permite varios a la vez). */
    @Suppress("DEPRECATION")
    private suspend fun resolve(info: NsdServiceInfo): NsdServiceInfo? {
        repeat(3) { attempt ->
            val result = withTimeoutOrNull(10_000) {
                suspendCancellableCoroutine<Pair<NsdServiceInfo?, Int>> { cont ->
                    nsd.resolveService(info, object : NsdManager.ResolveListener {
                        override fun onServiceResolved(resolved: NsdServiceInfo) {
                            if (cont.isActive) cont.resume(resolved to 0)
                        }
                        override fun onResolveFailed(failed: NsdServiceInfo, errorCode: Int) {
                            if (cont.isActive) cont.resume(null to errorCode)
                        }
                    })
                }
            }
            val resolved = result?.first
            if (resolved?.host != null) return resolved
            if (result?.second != NsdManager.FAILURE_ALREADY_ACTIVE) return null
            delay(500L * (attempt + 1))
        }
        return null
    }

    companion object {
        private const val TAG = "ArrulloLan"
        private const val SERVICE_TYPE = "_arrullo._tcp."

        /** "arrullo-<tag>-<teléfono>" → (tag, teléfono). Tolera sufijos como " (2)". */
        fun parseName(name: String): Pair<String, String>? {
            val parts = name.split("-")
            if (parts.size < 3 || parts[0] != "arrullo") return null
            val peer = parts[2].takeWhile { it.isLetterOrDigit() }
            if (parts[1].isBlank() || peer.isBlank()) return null
            return parts[1] to peer
        }
    }
}
