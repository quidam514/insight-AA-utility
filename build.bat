@echo off
setlocal enabledelayedexpansion

echo ===================================================
echo  Insight AA Utility - Application APK Build Script
echo ===================================================

set "ROOT_DIR=%~dp0"
if "%ROOT_DIR:~-1%"=="\" set "ROOT_DIR=%ROOT_DIR:~0,-1%"
set "ANDROID_DIR=%ROOT_DIR%\android"
set "BUILD_DIR=%ROOT_DIR%\build"
set "RES_DIR=%ANDROID_DIR%\app\src\main\res"

:: 0. Launcher icon preflight. The app uses a vector adaptive icon (minSdk 26),
:: so the legacy mipmap-*dpi PNGs must stay deleted or the icon gets blurry again.
set "ICON_OK=1"
for %%F in (
    "%RES_DIR%\drawable\ic_launcher_background.xml"
    "%RES_DIR%\drawable\ic_launcher_foreground.xml"
    "%RES_DIR%\drawable\ic_launcher_monochrome.xml"
    "%RES_DIR%\mipmap-anydpi-v26\ic_launcher.xml"
    "%RES_DIR%\mipmap-anydpi-v26\ic_launcher_round.xml"
) do (
    if not exist "%%~F" (
        echo [ERROR] Missing launcher icon resource: %%~F
        set "ICON_OK=0"
    )
)
if "!ICON_OK!"=="0" (
    echo [ERROR] The vector adaptive launcher icon is incomplete. Restore the files above before building.
    exit /b 1
)
for %%D in (mdpi hdpi xhdpi xxhdpi xxxhdpi) do (
    if exist "%RES_DIR%\mipmap-%%D\ic_launcher.png" echo [WARN] Legacy raster icon found: %RES_DIR%\mipmap-%%D\ic_launcher.png
    if exist "%RES_DIR%\mipmap-%%D\ic_launcher_foreground.png" echo [WARN] Legacy raster foreground found: %RES_DIR%\mipmap-%%D\ic_launcher_foreground.png
    if exist "%RES_DIR%\mipmap-%%D\ic_launcher_round.png" echo [WARN] Legacy raster icon found: %RES_DIR%\mipmap-%%D\ic_launcher_round.png
)

:: 1. Detect and set Android SDK and Java JDK
if "%ANDROID_HOME%"=="" (
    if exist "%LOCALAPPDATA%\Android\Sdk" (
        set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
    )
)

if "%JAVA_HOME%"=="" (
    for /d %%D in ("C:\Program Files\Eclipse Adoptium\jdk-17*" "C:\Program Files\Java\jdk-17*" "C:\Program Files\Java\jdk-21*" "C:\Program Files\Microsoft\jdk-17*" "C:\Program Files\Zulu\zulu-17*") do (
        if exist "%%~D\bin\javac.exe" (
            set "JAVA_HOME=%%~D"
        )
    )
)

if not exist "%ANDROID_DIR%\local.properties" (
    if defined ANDROID_HOME (
        echo [INFO] Creating local.properties with ANDROID_HOME...
        set "ESCAPED_SDK=%ANDROID_HOME:\=\\%"
        echo sdk.dir=!ESCAPED_SDK!> "%ANDROID_DIR%\local.properties"
    )
)

:: 2. Ensure release keystore exists
if not exist "%ANDROID_DIR%\release.keystore" (
    echo [INFO] Generating release keystore...
    where keytool >nul 2>&1
    if !ERRORLEVEL! equ 0 (
        keytool -genkeypair -v -keystore "%ANDROID_DIR%\release.keystore" -alias insightaautility -keyalg RSA -keysize 2048 -validity 10000 -storepass insightaautility -keypass insightaautility -dname "CN=Insight AA Utility, OU=Insight, O=Insight, C=US"
    ) else (
        echo [WARN] keytool not found in PATH.
    )
)

:: 3. Ensure root build output folder exists
if not exist "%BUILD_DIR%" (
    mkdir "%BUILD_DIR%"
)

:: 4. Run Gradle assemble
cd /d "%ANDROID_DIR%"
echo [INFO] Building APK via Gradle...

set "BUILD_TASK=assembleRelease"
set "BUILD_TYPE=release"
if /i "%~1"=="debug" (
    set "BUILD_TASK=assembleDebug"
    set "BUILD_TYPE=debug"
)

:: Remove stale APKs first so a failed build can never leave an old one behind
if exist "%BUILD_DIR%\*.apk" del /q "%BUILD_DIR%\*.apk"

:: Stop any Gradle daemon left running (for example by a lint run) so cached files are not locked
call "%ANDROID_DIR%\gradlew.bat" --stop >nul 2>&1

:: Delete stale output APKs for the build type we are about to produce
if /i "%BUILD_TYPE%"=="release" (
    if exist "%ANDROID_DIR%\app\build\outputs\apk\release\*.apk" del /q "%ANDROID_DIR%\app\build\outputs\apk\release\*.apk"
) else (
    if exist "%ANDROID_DIR%\app\build\outputs\apk\debug\*.apk" del /q "%ANDROID_DIR%\app\build\outputs\apk\debug\*.apk"
)

:: Best-effort clean: a locked cache file must not stop a fresh package from being built
call "%ANDROID_DIR%\gradlew.bat" clean --no-daemon
if %ERRORLEVEL% neq 0 echo [WARN] Clean could not remove every cached file; continuing with the incremental build.

:: Use the full path: with NoDefaultCurrentDirectoryInExePath=1 a bare "gradlew.bat" is not found
call "%ANDROID_DIR%\gradlew.bat" %BUILD_TASK% --no-daemon
if %ERRORLEVEL% neq 0 (
    echo [WARN] %BUILD_TASK% failed, attempting assembleDebug...
    if exist "%ANDROID_DIR%\app\build\outputs\apk\debug\*.apk" del /q "%ANDROID_DIR%\app\build\outputs\apk\debug\*.apk"
    call "%ANDROID_DIR%\gradlew.bat" assembleDebug --no-daemon
    if !ERRORLEVEL! neq 0 (
        echo [ERROR] Gradle build failed.
        cd /d "%ROOT_DIR%"
        exit /b 1
    )
    set "BUILD_TYPE=debug"
)

:: 5. Copy the single generated APK to the root build folder
cd /d "%ROOT_DIR%"
echo [INFO] Copying output APK to %BUILD_DIR%...

if exist "%BUILD_DIR%\*.apk" del /q "%BUILD_DIR%\*.apk"
set "COPIED=0"
for %%F in ("%ANDROID_DIR%\app\build\outputs\apk\%BUILD_TYPE%\*.apk") do (
    echo [COPY] %%~nxF -^> "%BUILD_DIR%\"
    copy /y "%%F" "%BUILD_DIR%\" >nul
    set "COPIED=1"
)

if "!COPIED!"=="1" (
    echo.
    echo ===================================================
    echo  Build successful. Output APK:
    echo ===================================================
    dir /b "%BUILD_DIR%\*.apk"
    for %%F in ("%BUILD_DIR%\*.apk") do (
        echo [INFO] SHA-256:
        certutil -hashfile "%%F" SHA256 | findstr /v /i "hash CertUtil"
    )
    echo ===================================================
    exit /b 0
) else (
    echo [ERROR] No APK files found in outputs directory.
    exit /b 1
)
