package com.arrullo.app.data

import org.json.JSONObject

/**
 * Lógica pura de los cronómetros. El estado vive dentro del JSON del evento para
 * que ambos padres vean y controlen el mismo cronómetro desde su teléfono.
 *
 * Pecho:  {leftMs, rightMs, side: "L"|"R", runningSince (0 = en pausa), firstSide}
 * Otros:  {accMs, runningSince}
 */
object Timers {

    fun json(e: EventEntity): JSONObject = runCatching { JSONObject(e.data) }.getOrDefault(JSONObject())

    fun breastStart(side: String, now: Long): JSONObject = JSONObject()
        .put("leftMs", 0L).put("rightMs", 0L)
        .put("side", side).put("firstSide", side)
        .put("runningSince", now)

    fun simpleStart(now: Long): JSONObject = JSONObject().put("accMs", 0L).put("runningSince", now)

    fun isRunning(d: JSONObject): Boolean = d.optLong("runningSince", 0L) > 0L

    /** Milisegundos por lado (izquierdo, derecho). */
    fun breastElapsed(d: JSONObject, now: Long): Pair<Long, Long> {
        var left = d.optLong("leftMs", 0L)
        var right = d.optLong("rightMs", 0L)
        val since = d.optLong("runningSince", 0L)
        if (since > 0L) {
            val extra = (now - since).coerceAtLeast(0L)
            if (d.optString("side") == "L") left += extra else right += extra
        }
        return left to right
    }

    fun simpleElapsed(d: JSONObject, now: Long): Long {
        val since = d.optLong("runningSince", 0L)
        val acc = d.optLong("accMs", 0L)
        return acc + if (since > 0L) (now - since).coerceAtLeast(0L) else 0L
    }

    /** Pausa: suma lo que corría al acumulado. */
    fun pause(type: EventType, d: JSONObject, now: Long): JSONObject {
        if (!isRunning(d)) return d
        if (type == EventType.BREAST) {
            val (l, r) = breastElapsed(d, now)
            d.put("leftMs", l).put("rightMs", r)
        } else {
            d.put("accMs", simpleElapsed(d, now))
        }
        return d.put("runningSince", 0L)
    }

    /** Reanuda; en pecho permite elegir lado (cambiar de lado = pausar + reanudar en el otro). */
    fun resume(type: EventType, d: JSONObject, now: Long, side: String? = null): JSONObject {
        pause(type, d, now)
        if (type == EventType.BREAST && side != null) d.put("side", side)
        return d.put("runningSince", now)
    }

    /** Duración total de un evento (en curso o terminado). */
    fun durationMs(e: EventEntity, now: Long = System.currentTimeMillis()): Long {
        val type = EventType.of(e.type)
        val d = json(e)
        return when {
            type == EventType.BREAST -> breastElapsed(d, now).let { it.first + it.second }
            d.has("accMs") -> simpleElapsed(d, now)
            e.endAt != null -> (e.endAt - e.startAt).coerceAtLeast(0L)
            else -> (now - e.startAt).coerceAtLeast(0L)
        }
    }
}
