package com.arrullo.app.data

import com.arrullo.app.data.DayReading.Level
import com.arrullo.app.data.TestEvents.at
import com.arrullo.app.data.TestEvents.birth
import com.arrullo.app.data.TestEvents.birthMs
import com.arrullo.app.data.TestEvents.bottle
import com.arrullo.app.data.TestEvents.breast
import com.arrullo.app.data.TestEvents.diaper
import com.arrullo.app.data.TestEvents.normalDay
import com.arrullo.app.data.TestEvents.sleep
import com.arrullo.app.data.TestEvents.temp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DayReadingTest {
    private val day = birth.plusDays(7)

    private fun read(events: List<EventEntity>, d: LocalDate = day, current: Boolean = true) =
        DayReading.read(birthMs, events, Fmt.startOfDay(d), Fmt.startOfDay(d.plusDays(1)), current)

    private fun withHistory(today: List<EventEntity>, d: LocalDate = day) = listOf(breast(at(d.minusDays(1), 20))) + today
    private fun List<DayReading.Finding>.has(l: Level, s: String) = any { it.level == l && s in it.text }

    @Test fun diaNormalDeRecienNacido() {
        val r = read(withHistory(normalDay(day) + sleep(at(day, 0), at(day, 15))))
        assertTrue(r.toString(), r.all { it.level == Level.OK })
        assertEquals(4, r.size)
    }

    @Test fun pocoPipiAvisa() {
        val e = normalDay(day).filter { !it.data.contains("\"wet\"") }
        assertTrue(read(withHistory(e)).has(Level.WARN, "Pipí: 3 pañales"))
    }

    @Test fun losDuplicadosNoTapanUnaCantidadBaja() {
        val e = (0 until 5).flatMap { listOf(breast(at(day, it * 4 + 1)), breast(at(day, it * 4 + 1, 1))) } +
            normalDay(day).filter { it.type == EventType.DIAPER.name }
        val r = read(withHistory(e))
        assertTrue(r.toString(), r.has(Level.WARN, "Tomas: 5"))
        assertTrue(r.has(Level.INFO, "5 posibles registros duplicados"))
    }

    @Test fun fiebreHastaTresMeses() {
        val r = read(withHistory(normalDay(day) + temp(at(day, 10), 38.0)))
        assertEquals(Level.ALERT, r.first().level)
        assertTrue("Fiebre" in r.first().text)
        assertTrue(read(withHistory(normalDay(day) + temp(at(day, 10), 37.9))).has(Level.WARN, "axila"))
        assertTrue(read(withHistory(normalDay(day) + temp(at(day, 10), 37.0))).has(Level.OK, "sin fiebre"))
        val m3 = birth.plusMonths(3)
        assertTrue(read(listOf(temp(at(m3, 10), 38.1)), m3).has(Level.ALERT, "Fiebre"))
    }

    @Test fun fiebreSegunEdad() {
        val m5 = birth.plusMonths(5)
        assertTrue(read(listOf(temp(at(m5, 10), 38.3)), m5).has(Level.WARN, "Fiebre"))
        assertTrue(read(listOf(temp(at(m5, 10), 38.1)), m5).has(Level.INFO, "Fiebre"))
        val m8 = birth.plusMonths(8)
        assertTrue(read(listOf(temp(at(m8, 10), 39.4)), m8).has(Level.WARN, "Fiebre alta"))
        assertTrue(read(listOf(temp(at(m8, 10), 39.0)), m8).has(Level.INFO, "Fiebre"))
    }

    @Test fun laFiebreNoLaOcultaUnaTomaPosteriorNormalNiUnaBaja() {
        val r = read(withHistory(normalDay(day) + temp(at(day, 10), 38.4) + temp(at(day, 14), 35.2)))
        assertEquals(2, r.count { it.level == Level.ALERT })
    }

    @Test fun temperaturaBaja() {
        assertTrue(read(listOf(temp(at(day, 10), 35.4))).has(Level.ALERT, "muy baja"))
        assertTrue(read(listOf(temp(at(day, 10), 36.4))).has(Level.WARN, "algo baja"))
    }

    @Test fun coloresDeAlarma() {
        for (c in listOf("Rojo", "Blanco", "Negro"))
            assertTrue(c, read(listOf(diaper(at(day, 5), Diaper.DIRTY, c))).has(Level.ALERT, c.lowercase()))
        assertFalse(read(listOf(diaper(at(day, 5), Diaper.DIRTY, "Verde"))).any { it.level == Level.ALERT })
        assertFalse(read(listOf(diaper(at(day, 5), Diaper.WET, "Rojo"))).any { it.level == Level.ALERT })
        val d2 = birth.plusDays(2)
        assertFalse(read(listOf(diaper(at(d2, 5), Diaper.DIRTY, "Negro")), d2).any { it.level == Level.ALERT })
    }

    @Test fun pocosRegistrosNuncaDicenTodoBien() {
        val r = read(withHistory(listOf(breast(at(day, 3)), diaper(at(day, 4), Diaper.WET))))
        assertEquals(1, r.size)
        assertTrue(r.has(Level.WARN, "Faltan datos"))
        assertTrue(read(emptyList()).has(Level.INFO, "Faltan datos"))
    }

    @Test fun primerDiaDeUso() {
        val e = listOf(9, 12, 15, 18, 21).map { breast(at(day, it)) }
        val r = read(e)
        assertEquals(1, r.size)
        assertTrue(r.has(Level.INFO, "todavía no hay 24 h"))
    }

    @Test fun soloFormulaNoExigePopo() {
        val d = birth.plusDays(22)
        val e = (0 until 6).map { bottle(at(d, it * 4)) } + (0 until 6).map { diaper(at(d, it * 4 + 1), Diaper.WET) }
        val r = read(withHistory(e, d), d)
        assertTrue(r.toString(), r.none { it.level == Level.WARN })
        val milk = (0 until 8).map { bottle(at(d, it * 3), content = "breastmilk") } + (0 until 6).map { diaper(at(d, it * 4 + 1), Diaper.WET) }
        assertTrue(read(withHistory(milk, d), d).has(Level.WARN, "Popó: 0"))
    }

    @Test fun sinPipiAvisaACualquierEdad() {
        val d = birth.plusMonths(4)
        val r = read(withHistory((0 until 6).map { bottle(at(d, it * 4)) }, d), d)
        assertTrue(r.has(Level.WARN, "No hay pañales de pipí"))
    }

    @Test fun antesDeNacerNoHayLectura() = assertTrue(read(emptyList(), birth.minusDays(1)).isEmpty())
    @Test fun registrosBorradosNoCuentan() =
        assertFalse(read(listOf(temp(at(day, 10), 39.0).copy(deleted = true))).any { it.level == Level.ALERT })
}
