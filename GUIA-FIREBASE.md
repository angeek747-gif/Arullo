# Activar la sincronización familiar (gratis, 10 minutos, una sola vez)

Arrullo funciona completo sin esto. Este paso solo sirve para que **dos o más teléfonos**
(mamá, papá, abuela…) vean lo mismo en tiempo real. Usa el plan gratuito **Spark** de
Firebase: no pide tarjeta y una familia usa una mínima parte del límite diario.

1. Entra en **https://console.firebase.google.com** con tu cuenta de Google y pulsa
   **Crear un proyecto**. Nombre: `arrullo`. Puedes desactivar Google Analytics.
2. Menú izquierdo › **Compilación › Authentication** › **Comenzar** › pestaña
   **Método de acceso** › **Anónimo** › **Habilitar** › Guardar.
3. Menú izquierdo › **Compilación › Firestore Database** › **Crear base de datos** ›
   ubicación la más cercana (por ejemplo `us-east1`) › **modo de producción** › Crear.
   Luego abre la pestaña **Reglas**, borra lo que hay, pega todo el contenido del archivo
   `firestore.rules` de esta carpeta y pulsa **Publicar**.
4. Arriba a la izquierda, el engranaje › **Configuración del proyecto** › en "Tus apps"
   pulsa el icono de **Android**. Nombre del paquete: `com.arrullo.app` › Registrar app ›
   **Descargar google-services.json**. Copia ese archivo dentro de la carpeta **`app`**
   de este proyecto (quedará como `app\google-services.json`). Los demás pasos del
   asistente puedes saltarlos.
5. Vuelve a ejecutar **compilar.bat**. Verás `[OK] Sincronizacion familiar ACTIVADA`.

**Cómo se vinculan los teléfonos:** en el primer teléfono creas la familia; en
*Familia* aparece un código de 6 letras. En el otro teléfono instalas el mismo APK,
eliges **"Tengo un código"** y lo escribes.

**Si cambias de teléfono:** instala Arrullo y únete con el mismo código. Todo se
descarga de nuevo. Además puedes guardar una copia en archivo desde *Familia › Copia de
seguridad*.

> `google-services.json` identifica tu proyecto; no lo publiques en repositorios públicos.
