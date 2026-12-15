package com.arrullo.app.data

import com.arrullo.app.data.TestEvents.at
import com.arrullo.app.data.TestEvents.bottle
import com.arrullo.app.data.TestEvents.breast
import com.arrullo.app.data.TestEvents.diaper
import com.arrullo.app.data.TestEvents.sleep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatsTest {
    private val h = 3600_000L
    private val d1 = TestEvents.birth.plusDays(6)
    private val d2 = d1.plusDays(1)
    private val later = at(d2.plusDays(3), 12)

    @Test fun suenoQueCruzaMedianocheSeReparte() {
        val e = listOf(sleep(at(d1, 22), at(d2, 2)))
        assertEquals(2 * h, Stats.summarize(d1, e, later).sleepMs)
        assertEquals(2 * h, Stats.summarize(d2, e, later).sleepMs)
        assertEquals(4 * h, Stats.summarize(d2, e, later).longestSleepMs)
    }

    @Test fun suenoEnCursoCuentaHastaAhora() {
        val start = at(d1, 23)
        val e = listOf(sleep(start, null, """{"kind":"night","accMs":0,"runningSince":$start}"""))
        val now = at(d2, 3)
        assertEquals(1 * h, Stats.summarize(d1, e, now).sleepMs)
        assertEquals(3 * h, Stats.summarize(d2, e, now).sleepMs)
    }

    @Test fun suenoConPausasNoSumaLaPausa() {
        val e = listOf(sleep(at(d1, 22), at(d2, 2), """{"kind":"night","accMs":${2 * h},"runningSince":0}"""))
        assertEquals(1 * h, Stats.summarize(d1, e, later).sleepMs)
        assertEquals(1 * h, Stats.summarize(d2, e, later).sleepMs)
    }

    @Test fun laSiestaCuentaElDiaEnQueEmpieza() {
        val e = listOf(sleep(at(d1, 23), at(d2, 1), """{"kind":"nap"}"""))
        assertEquals(1, Stats.summarize(d1, e, later).napCount)
        assertEquals(0, Stats.summarize(d2, e, later).napCount)
    }

    @Test fun cuentaTomasYPanales() {
        val e = listOf(
            breast(at(d1, 8)), bottle(at(d1, 11)), bottle(at(d1, 14), 90), breast(at(d2, 1)),
            diaper(at(d1, 9), Diaper.WET), diaper(at(d1, 10), Diaper.MIXED), diaper(at(d1, 12), Diaper.DRY),
        )
        val s = Stats.summarize(d1, e, later)
        assertEquals(3, s.feeds); assertEquals(1, s.breastFeeds); assertEquals(150.0, s.bottleMl, 0.01)
        assertEquals(3 * h, s.avgGapMs)
        assertEquals(2, s.wet); assertEquals(1, s.dirty); assertEquals(2, s.diapers)
    }

    @Test fun hoySeComparaConAyerHastaLaMismaHora() {
        val e = listOf(breast(at(d1, 8)), breast(at(d1, 20)), sleep(at(d1, 9), at(d1, 12)), breast(at(d2, 8)))
        val p = Stats.previous(d2, e, at(d2, 10))!!
        assertEquals(1, p.feeds)
        assertEquals(1 * h, p.sleepMs)
        assertEquals(2, Stats.previous(d2, e, later)!!.feeds)
        assertNull(Stats.previous(d1, e, later))
    }

    @Test fun laBarraMuestraElSuenoDeLaNocheAnterior() {
        val e = listOf(sleep(at(d1, 22), at(d2, 2)), breast(at(d1, 21)), breast(at(d2, 3)))
        assertEquals(2, Stats.touching(e, d2, later).size)
    }
}
