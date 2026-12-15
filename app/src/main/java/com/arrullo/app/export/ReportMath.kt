package com.arrullo.app.export

import java.time.LocalDate
import kotlin.math.abs

/**
 * Cálculos del informe para el pediatra, sin dependencias de Android
 * para poder probarlos en la JVM.
 */
object ReportMath {

    /** Dos registros del mismo tipo con menos de esta separación se marcan como posible duplicado. */
    const val DUPLICATE_WINDOW_MS: Long = 2 * 60 * 1000L

    /**
     * Primer día del informe: el más tardío entre el inicio pedido, el nacimiento
     * y el primer registro (así no aparecen días vacíos antes de empezar a anotar).
     * Nunca pasa de [today].
     */
    fun reportStart(
        requestedFrom: LocalDate,
        birthDay: LocalDate,
        firstEventDay: LocalDate?,
        today: LocalDate,
    ): LocalDate {
        val start = listOfNotNull(requestedFrom, birthDay, firstEventDay).max()
        return if (start.isAfter(today)) today else start
    }

    /**
     * Días que cuentan para los promedios: días completos (anteriores a [today])
     * que tienen al menos un registro. Si aún no hay ninguno completo, se usa
     * el día en curso para no dejar el informe vacío.
     */
    fun daysForAverages(daysWithData: List<LocalDate>, today: LocalDate): List<LocalDate> {
        val complete = daysWithData.filter { it.isBefore(today) }
        return complete.ifEmpty { daysWithData.filter { it == today } }
    }

    data class Item(val id: String, val type: String, val startAt: Long)

    /**
     * Ids de registros que parecen duplicados: mismo tipo y empiezan a menos de
     * [windowMs] del registro anterior de ese tipo. El primero de cada grupo no
     * se marca; solo los que vienen detrás.
     */
    fun likelyDuplicates(items: List<Item>, windowMs: Long = DUPLICATE_WINDOW_MS): Set<String> {
        val result = mutableSetOf<String>()
        items.groupBy { it.type }.values.forEach { sameType ->
            val sorted = sameType.sortedBy { it.startAt }
            for (i in 1 until sorted.size) {
                if (abs(sorted[i].startAt - sorted[i - 1].startAt) < windowMs) result += sorted[i].id
            }
        }
        return result
    }
}
