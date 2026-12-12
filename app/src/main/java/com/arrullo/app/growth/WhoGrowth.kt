package com.arrullo.app.growth

import android.content.Context
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow

enum class Indicator(val label: String, val unit: String, val key: String) {
    WEIGHT("Peso", "kg", "weight"),
    LENGTH("Talla", "cm", "length"),
    HEAD("Perímetro cefálico", "cm", "head"),
}

/**
 * Patrones de Crecimiento Infantil de la OMS (0–36 meses), método LMS.
 * Datos públicos de la OMS incluidos en assets/who_lms.csv (sin internet).
 */
class WhoGrowth(context: Context) {

    private data class Lms(val l: Double, val m: Double, val s: Double)

    // clave: "weight_F" -> lista indexada por mes 0..36
    private val tables: Map<String, List<Lms>> = load(context)

    private fun load(context: Context): Map<String, List<Lms>> {
        val raw = mutableMapOf<String, MutableMap<Int, Lms>>()
        context.assets.open("who_lms.csv").bufferedReader().useLines { lines ->
            lines.drop(1).forEach { line ->
                val p = line.split(",")
                if (p.size < 6) return@forEach
                val key = "${p[0]}_${p[1]}"
                val month = p[2].toInt()
                // Si un mes aparece dos veces (cambio de longitud a estatura a los 24 m) se queda el primero.
                raw.getOrPut(key) { mutableMapOf() }.putIfAbsent(month, Lms(p[3].toDouble(), p[4].toDouble(), p[5].toDouble()))
            }
        }
        return raw.mapValues { (_, byMonth) -> byMonth.toSortedMap().values.toList() }
    }

    val maxMonth: Int get() = 36

    private fun lmsAt(indicator: Indicator, sex: String, month: Double): Lms? {
        val list = tables["${indicator.key}_${if (sex == "M") "M" else "F"}"] ?: return null
        if (list.isEmpty()) return null
        val m = month.coerceIn(0.0, (list.size - 1).toDouble())
        val i = m.toInt().coerceAtMost(list.size - 2)
        val f = m - i
        val a = list[i]
        val b = list[i + 1]
        return Lms(a.l + (b.l - a.l) * f, a.m + (b.m - a.m) * f, a.s + (b.s - a.s) * f)
    }

    /** Valor del indicador en un percentil dado (z-score). */
    fun valueAt(indicator: Indicator, sex: String, month: Double, z: Double): Double? {
        val p = lmsAt(indicator, sex, month) ?: return null
        return if (abs(p.l) < 1e-9) p.m * exp(p.s * z) else p.m * (1 + p.l * p.s * z).pow(1 / p.l)
    }

    fun zScore(indicator: Indicator, sex: String, month: Double, value: Double): Double? {
        val p = lmsAt(indicator, sex, month) ?: return null
        if (value <= 0) return null
        return if (abs(p.l) < 1e-9) ln(value / p.m) / p.s else ((value / p.m).pow(p.l) - 1) / (p.l * p.s)
    }

    fun percentile(indicator: Indicator, sex: String, month: Double, value: Double): Double? =
        zScore(indicator, sex, month, value)?.let { normalCdf(it) * 100 }

    companion object {
        /** Curvas que se dibujan: etiqueta -> z-score. */
        val CURVES = listOf("P3" to -1.881, "P15" to -1.036, "P50" to 0.0, "P85" to 1.036, "P97" to 1.881)

        /** Aproximación de Abramowitz-Stegun para la función de distribución normal. */
        fun normalCdf(z: Double): Double {
            val t = 1 / (1 + 0.2316419 * abs(z))
            val d = 0.3989422804014327 * exp(-z * z / 2)
            val p = d * t * (0.319381530 + t * (-0.356563782 + t * (1.781477937 + t * (-1.821255978 + t * 1.330274429))))
            return if (z >= 0) 1 - p else p
        }

    }
}
