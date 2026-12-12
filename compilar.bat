@echo off
chcp 65001 >nul
setlocal EnableDelayedExpansion
cd /d "%~dp0"
echo.
echo  ==========================================
echo    Arrullo - compilar APK y AAB firmados
echo  ==========================================
echo.

REM ---- 1. Java (usa el que trae Android Studio) ----
if not defined JAVA_HOME (
    if exist "%ProgramFiles%\Android\Android Studio\jbr\bin\java.exe" set "JAVA_HOME=%ProgramFiles%\Android\Android Studio\jbr"
)
if not defined JAVA_HOME (
    if exist "%LOCALAPPDATA%\Programs\Android Studio\jbr\bin\java.exe" set "JAVA_HOME=%LOCALAPPDATA%\Programs\Android Studio\jbr"
)
if not defined JAVA_HOME (
    echo [X] No encuentro Java. Instala Android Studio desde developer.android.com/studio,
    echo     abrelo una vez para que descargue el SDK, y vuelve a ejecutar este archivo.
    pause
    exit /b 1
)
set "PATH=%JAVA_HOME%\bin;%PATH%"
echo [OK] Java: %JAVA_HOME%

REM ---- 2. Android SDK ----
if not defined ANDROID_HOME set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
if not exist "%ANDROID_HOME%\platform-tools" (
    echo [X] No encuentro el Android SDK en %ANDROID_HOME%.
    echo     Abre Android Studio una vez y deja que termine la configuracion inicial.
    pause
    exit /b 1
)
set "SDKPATH=%ANDROID_HOME:\=\\%"
> local.properties echo sdk.dir=!SDKPATH!
echo [OK] Android SDK: %ANDROID_HOME%

REM ---- 3. Sincronizacion familiar (Firebase) ----
if exist "app\google-services.json" (
    echo [OK] Sincronizacion familiar ACTIVADA
) else (
    echo [i]  Sin app\google-services.json: la app funcionara completa, pero solo en este telefono.
    echo      Para compartir con tu pareja sigue GUIA-FIREBASE.md y vuelve a compilar.
)

REM ---- 4. Llave de firma (solo la primera vez) ----
if not exist "arrullo-release.jks" (
    echo.
    echo Vamos a crear TU llave de firma. Guardala bien: sin ella no podras actualizar la app en Google Play.
    echo Usa una contrasena de al menos 6 caracteres, sin el simbolo de exclamacion.
    set /p "STOREPASS=Contrasena: "
    keytool -genkeypair -keystore arrullo-release.jks -alias arrullo -keyalg RSA -keysize 2048 -validity 10000 -storepass "!STOREPASS!" -keypass "!STOREPASS!" -dname "CN=Arrullo, O=Arrullo, C=VE"
    if errorlevel 1 (
        echo [X] No se pudo crear la llave.
        pause
        exit /b 1
    )
    (
        echo storeFile=arrullo-release.jks
        echo storePassword=!STOREPASS!
        echo keyAlias=arrullo
        echo keyPassword=!STOREPASS!
    ) > keystore.properties
    echo [OK] Llave creada: arrullo-release.jks  ^(haz una copia en un lugar seguro^)
)

REM ---- 5. Compilar ----
echo.
echo Compilando... la primera vez tarda varios minutos porque descarga herramientas.
echo Si falla al descargar, activa tu VPN y vuelve a intentarlo.
echo.
call gradlew.bat assembleRelease bundleRelease
if errorlevel 1 (
    echo.
    echo [X] La compilacion fallo. Copia el texto de error de arriba y pasaselo a Claude.
    pause
    exit /b 1
)

if not exist salida mkdir salida
copy /y "app\build\outputs\apk\release\app-release.apk" "salida\Arrullo.apk" >nul
copy /y "app\build\outputs\bundle\release\app-release.aab" "salida\Arrullo.aab" >nul
echo.
echo [OK] Listo:
echo      salida\Arrullo.apk  ^<- para instalar directo en tu telefono
echo      salida\Arrullo.aab  ^<- para subir a Google Play Console
echo.

REM ---- 6. Instalar en el telefono si esta conectado por USB ----
set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"
"%ADB%" get-state >nul 2>&1
if not errorlevel 1 (
    echo Telefono detectado por USB. Instalando...
    "%ADB%" install -r "salida\Arrullo.apk"
) else (
    echo No hay telefono conectado por USB ^(o falta activar la depuracion USB^).
    echo Puedes pasar salida\Arrullo.apk al telefono y abrirlo para instalar.
)
echo.
pause
