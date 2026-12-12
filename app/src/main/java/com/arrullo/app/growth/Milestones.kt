package com.arrullo.app.growth

data class Milestone(val key: String, val month: Int, val area: String, val text: String)

/**
 * Catálogo orientativo propio de hitos del desarrollo (0–36 meses).
 * Cada bebé tiene su ritmo: es una guía para conversar con el pediatra, no un examen.
 */
object Milestones {
    const val SOCIAL = "Social"
    const val LANGUAGE = "Lenguaje"
    const val MOTOR = "Movimiento"
    const val COGNITIVE = "Descubrir"

    val all = listOf(
        Milestone("m2_smile", 2, SOCIAL, "Sonríe cuando le hablas"),
        Milestone("m2_sounds", 2, LANGUAGE, "Hace sonidos además del llanto"),
        Milestone("m2_head", 2, MOTOR, "Levanta la cabeza boca abajo"),
        Milestone("m2_watch", 2, COGNITIVE, "Sigue tu cara con la mirada"),
        Milestone("m4_laugh", 4, SOCIAL, "Se ríe a carcajadas"),
        Milestone("m4_coo", 4, LANGUAGE, "Balbucea respondiendo a tu voz"),
        Milestone("m4_push", 4, MOTOR, "Se apoya en los antebrazos boca abajo"),
        Milestone("m4_hands", 4, COGNITIVE, "Se lleva las manos a la boca"),
        Milestone("m6_names", 6, SOCIAL, "Reconoce caras conocidas"),
        Milestone("m6_babble", 6, LANGUAGE, "Hace sonidos como “ba”, “ma”"),
        Milestone("m6_roll", 6, MOTOR, "Se da la vuelta de boca arriba a boca abajo"),
        Milestone("m6_reach", 6, COGNITIVE, "Agarra objetos con la mano"),
        Milestone("m9_shy", 9, SOCIAL, "Muestra timidez con extraños"),
        Milestone("m9_mama", 9, LANGUAGE, "Dice “mamama” o “papapa” repetido"),
        Milestone("m9_sit", 9, MOTOR, "Se sienta sin apoyo"),
        Milestone("m9_peek", 9, COGNITIVE, "Busca un objeto que escondiste"),
        Milestone("m12_wave", 12, SOCIAL, "Dice adiós con la mano"),
        Milestone("m12_word", 12, LANGUAGE, "Dice su primera palabra con sentido"),
        Milestone("m12_stand", 12, MOTOR, "Se pone de pie agarrándose"),
        Milestone("m12_pincer", 12, COGNITIVE, "Toma cosas pequeñas con dos dedos"),
        Milestone("m15_point", 15, SOCIAL, "Señala lo que le interesa"),
        Milestone("m15_words", 15, LANGUAGE, "Usa 2 o 3 palabras"),
        Milestone("m15_walk", 15, MOTOR, "Da algunos pasos solo"),
        Milestone("m15_cup", 15, COGNITIVE, "Intenta beber de un vaso"),
        Milestone("m18_play", 18, SOCIAL, "Juega a imitarte (barrer, hablar por teléfono)"),
        Milestone("m18_words", 18, LANGUAGE, "Dice varias palabras sueltas"),
        Milestone("m18_walk", 18, MOTOR, "Camina con soltura"),
        Milestone("m18_spoon", 18, COGNITIVE, "Come con cuchara, aunque se ensucie"),
        Milestone("m24_others", 24, SOCIAL, "Se fija en cómo se sienten otros"),
        Milestone("m24_phrase", 24, LANGUAGE, "Une dos palabras (“más agua”)"),
        Milestone("m24_run", 24, MOTOR, "Corre y patea una pelota"),
        Milestone("m24_sort", 24, COGNITIVE, "Encaja formas sencillas"),
        Milestone("m30_turns", 30, SOCIAL, "Espera su turno en juegos simples"),
        Milestone("m30_sentence", 30, LANGUAGE, "Dice frases de varias palabras"),
        Milestone("m30_jump", 30, MOTOR, "Salta con los dos pies"),
        Milestone("m30_pretend", 30, COGNITIVE, "Juega a imaginar (dar de comer a un muñeco)"),
        Milestone("m36_friends", 36, SOCIAL, "Juega con otros niños"),
        Milestone("m36_talk", 36, LANGUAGE, "Mantiene una conversación corta"),
        Milestone("m36_stairs", 36, MOTOR, "Sube escaleras alternando pies"),
        Milestone("m36_draw", 36, COGNITIVE, "Dibuja un círculo"),
    )

    val months: List<Int> get() = all.map { it.month }.distinct().sorted()
}
