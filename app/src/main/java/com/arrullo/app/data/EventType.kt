package com.arrullo.app.data

enum class EventType(val label: String, val emoji: String) {
    BREAST("Pecho", "🤱"),
    BOTTLE("Biberón", "🍼"),
    PUMP("Extracción", "🫙"),
    SLEEP("Sueño", "🌙"),
    DIAPER("Pañal", "🧷"),
    SOLIDS("Sólidos", "🥣"),
    TEMP("Temperatura", "🌡️"),
    MEDICINE("Medicina", "💊"),
    VACCINE("Vacuna", "💉"),
    ACTIVITY("Actividad", "🧸"),
    NOTE("Nota", "📝");

    companion object {
        fun of(name: String): EventType = entries.firstOrNull { it.name == name } ?: NOTE
        val FEEDS = listOf(BREAST.name, BOTTLE.name)
        val TIMED = setOf(BREAST, SLEEP, PUMP)
    }
}

/** Valores que se guardan dentro del JSON de cada evento. */
object Diaper {
    const val WET = "wet"
    const val DIRTY = "dirty"
    const val MIXED = "mixed"
    const val DRY = "dry"
    val labels = mapOf(WET to "Pipí", DIRTY to "Popó", MIXED to "Mixto", DRY to "Seco")
    val colors = listOf("Amarillo", "Mostaza", "Verde", "Marrón", "Negro", "Rojo", "Blanco")
    val textures = listOf("Líquida", "Blanda", "Pastosa", "Dura", "Con grumos")
}

object Bottle {
    val contents = mapOf("formula" to "Fórmula", "breastmilk" to "Leche materna", "other" to "Otra")
}

object Sleep {
    const val NAP = "nap"
    const val NIGHT = "night"
}
