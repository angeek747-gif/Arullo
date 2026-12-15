package com.arrullo.app.data

import com.arrullo.app.data.TestEvents.at
import com.arrullo.app.data.TestEvents.birth
import com.arrullo.app.data.TestEvents.bottle
import com.arrullo.app.data.TestEvents.normalDay
import com.arrullo.app.data.TestEvents.sleep
import com.arrullo.app.data.TestEvents.temp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DayShareTest {
    @Test fun textoParaCompartir() {
        val d = birth.plusDays(7)
        val prev = d.minusDays(1)
        val e = normalDay(prev) + normalDay(d) + bottle(at(d, 13)) +
            sleep(at(prev, 22), at(d, 2)) + sleep(at(d, 4), at(d, 5)) + temp(at(d, 10), 36.8)
        val now = at(d.plusDays(2), 8)
        val s = Stats.summarize(d, e, now)
        val r = DayReading.read(TestEvents.birthMs, e, Fmt.startOfDay(d), Fmt.startOfDay(d.plusDays(1)), false)
        val t = DayShare.text("Bebé", "Dom 8 mar", s, Stats.previous(d, e, now), "vs. el día anterior", r, false)
        println(t)
        assertTrue("Tomas: 10 (+1 vs. el día anterior)" in t)
        assertTrue("Pañales: 6 (= vs. el día anterior)" in t)
        assertTrue("6 pipí · 3 popó (3 mixtos)" in t)
        assertTrue("Sueño: 3 h 00 min (+1 h 00 min vs. el día anterior)" in t)
        assertTrue(t.endsWith(DayReading.DISCLAIMER))
        assertFalse("Extracción" in t)
    }
}
