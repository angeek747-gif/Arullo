# Arrullo · app de cuidado y seguimiento del bebé (Android)

Tu propia app, con código escrito desde cero y marca propia. Funciona **100 % sin
internet**. La sincronización entre teléfonos viene **lista sin configurar nada**:
por Wi-Fi en casa y por internet (cifrada) cuando están lejos. No necesitas cuentas ni
servidores propios. Firebase sigue siendo opcional (GUIA-FIREBASE.md).

## Qué incluye

- **Registro con un toque**: pecho izquierdo/derecho con pausa, cambio de lado y
  cronómetro; biberón (ml/oz); extracción con cronómetro; sueño (siesta/noche) con un
  solo botón.
- **Pañales en un toque** (pipí, popó, mixto, seco) con color y consistencia opcionales.
  También sólidos, temperatura (con aviso de fiebre), medicinas, vacunas, actividades y notas.
- **Resumen de hoy** en Inicio: tomas, pañales y sueño comparados con ayer a la misma hora,
  con una **lectura orientativa** según los rangos pediátricos para la edad (no es un
  diagnóstico). Se puede compartir como texto.
- **Línea de tiempo** por día, con barra de 24 h (sueño, tomas y pañales) y
  **patrones de 7 días** (horas de sueño, tomas, ml, pañales y tiempo medio entre tomas).
- **Curvas de crecimiento OMS** (peso, talla y perímetro cefálico, de 0 a 36 meses), con
  el percentil exacto de cada medida. Las tablas oficiales van dentro de la app.
- **Hitos del desarrollo** de 0 a 3 años, para marcar lo que ya logró.
- **Varios bebés** (gemelos o hermanos) y **varios cuidadores**. Cada registro dice quién lo anotó.
- **Modo noche automático por horario**: colores ciruela y ámbar tenue, sin blancos.
  Los botones grandes están abajo, para usarlos con una mano.
- **Widget de pantalla de inicio**: pecho izq/der, sueño, pipí, popó y terminar,
  sin abrir la app.
- **Notificación con cronómetro vivo** y botones de pausar, cambiar lado y terminar.
- **PDF para el pediatra** (7, 14 o 30 días): promedios, tabla diaria, crecimiento con
  percentiles y gráfica OMS, temperaturas, medicinas y vacunas.
- **Copia de seguridad en archivo** (guardar y restaurar, sin duplicados) además de la nube.
- **Gratis**, sin anuncios ni muros de pago.

## Compilar en tu PC (Windows)

1. Instala **Android Studio** (https://developer.android.com/studio). Ábrelo una vez y
   deja que termine la configuración inicial: así se descargan Java y el SDK.
2. *(Opcional)* Para compartir con tu pareja, sigue **GUIA-FIREBASE.md** (10 minutos).
3. Haz doble clic en **`compilar.bat`**. La primera vez:
   - te pide una contraseña para crear **tu llave de firma** (`arrullo-release.jks`).
     **Guárdala junto con la contraseña en un lugar seguro**: sin ella no podrás publicar
     actualizaciones en Google Play.
   - descarga herramientas durante varios minutos. Si falla la descarga, activa tu VPN
     y vuelve a intentarlo.
4. El resultado queda en la carpeta **`salida`**:
   - `Arrullo.apk`: para instalar directo en tu teléfono.
   - `Arrullo.aab`: para subir a Google Play Console.

Si conectas el teléfono por USB con la **depuración USB** activada (Ajustes › Acerca del
teléfono › toca 7 veces "Número de compilación" › Opciones de desarrollador), el script
lo instala solo.

**Alternativa:** abre esta carpeta con Android Studio y usa **Run ▶** para probar en el
emulador, o **Build › Generate Signed App Bundle / APK**.

**Mac o Linux:** `./compilar.sh`.

## Probarla (lista rápida)

- Modo avión: anota tomas, pañales y sueño. Todo funciona igual.
- Inicia el pecho izquierdo, cierra la app, vuelve a abrirla: el cronómetro sigue.
  Prueba pausar y cambiar de lado desde la notificación.
- Añade el widget: mantén pulsado el fondo de pantalla › Widgets › Arrullo.
- Crecer › Nueva medida: verás el punto sobre las curvas OMS y su percentil.
- Familia › Crear y compartir PDF.
- Compartir: con Arrullo abierto en el primer teléfono, en el segundo elige "Tengo un
  código" y escribe el código de Familia. Lo que anotes en uno aparece en el otro en
  segundos; si uno estaba desconectado, se pone al día al reconectar.

## Publicar en Google Play

- Cuenta de desarrollador: 25 USD, un solo pago.
- Las cuentas personales nuevas deben hacer antes una **prueba cerrada con 12 testers
  durante 14 días**.
- Sube `salida\Arrullo.aab`. Antes de publicar, comprueba que el nombre "Arrullo" esté
  libre en la tienda. Si quieres cambiarlo, edita `app_name` en
  `app/src/main/res/values/strings.xml`. Si cambias también el identificador
  (`applicationId` en `app/build.gradle.kts`), registra en Firebase el paquete nuevo.

## Estructura del código

```
app/src/main/java/com/arrullo/app/
  data/      Room (base local), repositorio, cronómetros, formatos, estadísticas
  sync/      Sincronización: Wi-Fi (LanSync), internet vía ntfy.sh (RelaySync),
             Firebase opcional (SyncManager); FamilySync coordina las tres
  growth/    Curvas OMS (método LMS) y catálogo de hitos
  export/    PDF para el pediatra y copia de seguridad
  notify/    Notificación con cronómetro
  widget/    Widget de pantalla de inicio (Glance)
  ui/        Tema día/noche, navegación y pantallas (Jetpack Compose)
app/src/main/assets/who_lms.csv   Tablas OMS 0–36 meses
firestore.rules                   Reglas de seguridad de la nube familiar
```

Cómo funciona la sincronización: cada registro se guarda primero en el teléfono. Con la
app abierta, los teléfonos de la familia se encuentran solos en el mismo Wi-Fi y se pasan
los cambios directamente, sin internet; una vez al día hacen un repaso completo. Fuera de
casa, los cambios viajan por ntfy.sh (servicio público y gratuito, sin cuenta), cifrados
con AES-256 con una llave que solo tienen los teléfonos de la familia; ntfy guarda los
mensajes unas 12 horas, y si un teléfono estuvo más tiempo apagado pide lo reciente y el
Wi-Fi iguala el resto. Al unirse con el código de 6 letras, el otro teléfono entrega la
llave cifrada con ese código. Si dos personas editan lo mismo, gana el cambio más
reciente. Los borrados también se sincronizan.

---
Créditos: datos de los Patrones de Crecimiento Infantil de la OMS. Tipografía Nunito
(SIL Open Font License). Esta app no sustituye el consejo médico.
