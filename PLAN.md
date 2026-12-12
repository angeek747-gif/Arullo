# PLAN — "Arrullo" · app propia de cuidado y seguimiento del bebé (Android)

> Estado: **pendiente de tu OK**. Referencia usada solo para entender el funcionamiento: Baby Care – Newborn Tracker (Yalintech, `com.yalin.babycare`). No se usa su nombre, logo, gráficos, textos ni código.

---

## 0. Estado del entorno (fase 1)

| Comprobación | Resultado |
|---|---|
| Tu PC (SDK, Gradle, ADB, emulador) | **No verificado**: este chat no está enlazado a tu computadora. |
| Mi espacio de trabajo en la nube | Tiene Java, Gradle y Node 22, pero **bloquea los servidores de Google de Android** (dl.google.com, maven.google.com, services.gradle.org, Maven Central). Aquí no se puede compilar un APK tal como está. |

**Dos caminos para compilar (eliges en tu OK):**
- **A (recomendado, lo que pediste):** enlazas tu PC desde la app de escritorio de Claude (menú + › "Añadir carpeta"). Yo verifico/instalo JDK 17, Android SDK, Gradle y emulador allí, compilo el APK y el AAB firmado, y lo pruebo. La USB/ADB a tu teléfono no se ve afectada por la VPN (solo bloquea dispositivos de la red local, no el cable).
- **B:** escribo todo el proyecto aquí y te entrego un ZIP con un script `compilar.bat` de un clic para tu PC.

---

## 1. Qué hace la referencia (análisis)

- Registro de tomas (pecho con lado de inicio y duración, biberón con cantidad), extracción de leche, pañales (tipo, hora, notas), sueño (siestas y noche), actividades (tiempo boca abajo, juego, primeros pasos), crecimiento, página de historial y varios hijos con color propio.
- Pantallas: panel de inicio, historial, ajustes de bebés.
- Monetización: **anuncios**. Valoración 4,6 (≈100 reseñas), 50 mil+ descargas. Su ficha dice que **los datos no se pueden borrar**; una reseña se queja de que "no sube" (fallo de sincronización/respaldo).

## 2. Lo que se quejan los usuarios de este tipo de apps (reseñas Play/App Store)

1. Funciones básicas tras **muro de pago** (predicciones, sincronización, gráficos).
2. **Sincronización entre padres que falla** o sobrescribe registros.
3. **Pérdida de datos** al actualizar o cambiar de teléfono.
4. Registrar es **lento** cuando tienes al bebé en brazos a las 3 a.m.
5. Faltan **widgets** útiles o se quitaron.

## 3. Mejoras de Arrullo frente al original

1. **Widget de pantalla de inicio** (2 tamaños): iniciar/pausar pecho izq/der, sueño, y botón de pañal en 1 toque, con cronómetro vivo y "última toma hace X".
2. **Modo nocturno automático por horario** (ej. 20:00–07:00): paleta ámbar tenue, sin blancos, brillo bajo; botones grandes abajo para una mano.
3. **PDF limpio para el pediatra**: resumen por rango de fechas (tomas/día, ml, pañales, sueño total, curvas de crecimiento con percentiles OMS, vacunas y medicinas).
4. **100% gratis, sin anuncios ni muro de pago.**
5. **Cero pérdida de datos**: todo vive en el teléfono + copia en la nube de la familia + exportar/importar copia de seguridad en archivo.
6. Cada registro muestra **quién lo anotó** (mamá, papá, abuela…).

## 4. Arquitectura offline-first + sincronización gratis

```
Pantalla (Compose) → ViewModel → Repositorio → Room (SQLite local)  ← fuente de verdad, instantáneo, sin internet
                                                   ↕  SyncWorker (WorkManager, cuando hay internet)
                                         Firebase Firestore (capa gratis Spark) + Auth anónimo
```
- Se guarda **siempre primero en local**; la nube es solo para compartir entre teléfonos.
- **Vinculación familiar**: el creador genera un **código de 6 caracteres** (o enlace/QR); el otro padre lo escribe y entra a la misma familia. Sin correo ni contraseña.
- Conflictos: cada registro tiene `updatedAt` y borrado lógico; gana el cambio más reciente (sin sobrescribir registros distintos, porque cada uno tiene su propio ID único).
- Cronómetros activos se guardan como registro "abierto": si el otro padre lo ve, puede pausarlo/terminarlo desde su teléfono.
- **Coste $0**: Firestore gratis = 50.000 lecturas y 20.000 escrituras al día y 1 GB; una familia usa una fracción mínima. Sin servidores propios.
- Alternativa evaluada: Supabase (gratis, pero **pausa el proyecto tras 1 semana sin uso**, malo para una app familiar) → se descarta.

## 5. Stack elegido

- **Kotlin + Jetpack Compose (Material 3)**, **Room**, **Hilt**, **WorkManager**, **Glance** (widgets), **DataStore** (ajustes).
- Gráficos: Vico (curvas y patrones). PDF: `PdfDocument` nativo de Android (sin librerías de pago).
- Firebase BoM (Firestore + Auth anónimo). Firma: keystore propio guardado solo en tu PC.
- minSdk 26 (Android 8), targetSdk 35. Salidas: `app-release.apk` y `app-release.aab` firmado.
- Por qué nativo y no Flutter/Expo: los widgets y el cronómetro en notificación necesitan código nativo de todos modos; Room es lo que pediste.

## 6. Modelo de datos (Room ⇄ Firestore `families/{id}/…`)

- **Family**: id, inviteCode, createdAt.
- **Caregiver**: id, familyId, nombre, rol, color.
- **Baby**: id, familyId, nombre, fechaNacimiento, sexo (para curvas OMS), color, foto.
- **Event** (una tabla para todo lo diario): id (UUID), babyId, tipo, inicio, fin, datos (JSON), notas, createdBy, updatedAt, deleted.
  - `BREAST` {lado, segundosIzq, segundosDer, pausas[]} · `BOTTLE` {ml, contenido: leche materna/fórmula} · `PUMP` {mlIzq, mlDer} · `SLEEP` {tipo: siesta/noche} · `DIAPER` {mojado/sucio/mixto, color, consistencia} · `SOLIDS` {alimento, cantidad, reacción} · `TEMP` {°C} · `MEDICINE` {nombre, dosis} · `VACCINE` {nombre, dosis nº} · `ACTIVITY` {boca abajo, baño, juego}.
- **Growth**: id, babyId, fecha, pesoKg, tallaCm, perímetroCefálicoCm.
- **Milestone**: id, babyId, hitoId, fechaLogrado, notas (catálogo propio 0–36 meses por áreas: motor, lenguaje, social, cognitivo).
- **Datos OMS**: tablas LMS de los Patrones de Crecimiento Infantil de la OMS (0–5 años, por sexo) incluidas en la app, sin internet; percentiles P3/P15/P50/P85/P97 y el percentil exacto del bebé.

## 7. Mapa de pantallas

1. **Bienvenida**: crear familia + primer bebé, o "Unirme con código".
2. **Inicio**: selector de bebé arriba; tarjetas "última toma / último pañal / durmiendo desde"; cronómetros activos; **barra inferior de botones grandes**: Pecho · Biberón · Sueño · Pañal · Más.
3. **Pecho**: dos botones gigantes Izq/Der, pausa/reanudar, cambio de lado, total por lado; sigue en notificación y widget.
4. **Biberón / Extracción**: ml u oz con ruedita rápida y botones +10/+30.
5. **Sueño**: iniciar/terminar, o registrar a mano.
6. **Pañal** (hoja inferior, 1 toque): mojado / sucio / mixto + color/consistencia opcionales.
7. **Más**: sólidos, temperatura, medicina, vacuna, actividad, nota.
8. **Línea de tiempo**: día actual y anteriores (deslizar), vista de 24 h en barras para ver patrones de sueño y tomas.
9. **Resumen/Estadísticas**: totales diarios y semanales, intervalos entre tomas, horas de sueño.
10. **Crecimiento**: curvas OMS de peso, talla y perímetro cefálico.
11. **Hitos**: calendario por edad con lo esperado y lo logrado.
12. **Familia y bebés**: código de invitación, cuidadores, varios bebés (gemelos/hermanos).
13. **Ajustes**: unidades, horario del modo nocturno, copia de seguridad, **Exportar PDF**.
+ **Widgets** (pequeño y mediano) y notificación con cronómetro.

## 8. Marca propia

- **Nombre:** **Arrullo** (lo que se le canta a un bebé para dormirlo). Antes de publicar se confirma que no esté tomado en Google Play.
- **Paleta día:** crema `#FFF7EE`, melocotón `#F4A38C`, salvia `#8FB9A8`, texto cacao `#4A3B36`.
- **Paleta noche:** fondo ciruela profunda `#1E1A24`, superficies `#2A2432`, acento ámbar tenue `#E0A458`, texto arena `#D9CBB8` (sin blanco puro, sin azul brillante).
- **Tipografía:** Nunito (redondeada, gratuita) para todo; números del cronómetro en Nunito ExtraBold tabular.
- **Iconografía:** trazo redondeado propio (luna, gota, biberón, pañal) dibujado desde cero.
- **Tono:** cercano y tranquilo, tuteo. Ej.: "Todo anotado 💛 Descansa un poco", "Lleva 2 h 10 min durmiendo".

## 9. Cómo se construye y prueba (fase 4)

1. Recorrido principal primero: bienvenida → inicio → pecho/biberón/sueño/pañal → línea de tiempo.
2. Luego: crecimiento OMS, hitos, varios bebés, sincronización familiar, widgets, modo nocturno, PDF.
3. Pruebas en emulador: **modo avión** (todo funciona y se sincroniza al volver), cronómetros (pausa, cerrar app, reiniciar), gráficos, **dos cuentas en dos emuladores** con el mismo código familiar.
4. Compilar `APK` (instalar directo) y `AAB` firmado (Play Console).

**Lo único que harás tú:** crear un proyecto gratis en Firebase y descargar `google-services.json` (te guío en 4 pasos), y elegir una contraseña para la firma.

## 10. Costes

- Mantenimiento: **$0** (sin servidor; Firebase gratis).
- Único pago opcional: cuenta de desarrollador de Google Play, **25 USD una vez**. Las cuentas personales nuevas deben hacer una prueba cerrada (12 testers, 14 días) antes de publicar en producción.
- Tiempo estimado de construcción: una sesión larga para el recorrido principal; el resto en 1–2 sesiones más.
