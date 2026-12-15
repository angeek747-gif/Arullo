# Resumen diario: plan

**Spec:** ../specs/2026-12-15-resumen-diario-design.md
**Restricciones:** Kotlin 2.1, minSdk 26, sin dependencias nuevas en la app (solo JUnit y org.json para pruebas).

- [x] 1. `data/Stats.kt`: `summarize(date, events, now, from, to)` recorta el sueño a la ventana; `sameTimeYesterday(day, now)`. Pruebas en `StatsTest`.
- [x] 2. `data/DayReading.kt`: `DayReading.read(birthDate, events, from, to, current): List<Finding>`. Pruebas en `DayReadingTest`.
- [x] 3. `ui/components/DaySummaryCard.kt`, integrada en Inicio y Día a día; compartir texto.
- [x] 4. Patrones y PDF cargan un día extra hacia atrás para repartir el sueño.
- [x] 5. GitHub Actions ejecuta las pruebas antes de compilar.

**Casos que más pueden fallar:** cronómetro de sueño en curso, sueño pausado, registros duplicados por los dos
teléfonos, mañana con pocos registros, primer día de uso.
