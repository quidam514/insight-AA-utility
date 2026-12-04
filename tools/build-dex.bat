@echo off
setlocal enabledelayedexpansion

echo ===================================================
echo  Insight AA Utility - Helper Dex Build Script
echo ===================================================

set "TOOLSDIR=%~dp0"
set "ROOTDIR=%TOOLSDIR%.."

:: 1. Locate a JDK (same discovery rules as build.bat)
if "%JAVA_HOME%"=="" (
    for /d %%D in ("C:\Program Files\Eclipse Adoptium\jdk-17*" "C:\Program Files\Java\jdk-17*" "C:\Program Files\Java\jdk-21*" "C:\Program Files\Microsoft\jdk-17*" "C:\Program Files\Zulu\zulu-17*") do (
        if exist "%%~D\bin\javac.exe" set "JAVA_HOME=%%~D"
    )
)
if "%JAVA_HOME%"=="" (
    echo [ERROR] No JDK found. Install JDK 17 or set JAVA_HOME.
    exit /b 1
)

:: 2. Locate the Android SDK (same discovery rules as build.bat)
set "SDK="
if defined ANDROID_HOME if exist "%ANDROID_HOME%\platforms" set "SDK=%ANDROID_HOME%"
if "%SDK%"=="" if exist "%LOCALAPPDATA%\Android\Sdk\platforms" set "SDK=%LOCALAPPDATA%\Android\Sdk"
if "%SDK%"=="" (
    echo [ERROR] Android SDK not found. Set ANDROID_HOME.
    exit /b 1
)

set "PLATFORM=%SDK%\platforms\android-36\android.jar"
if not exist "%PLATFORM%" (
    echo [ERROR] Missing %PLATFORM%
    exit /b 1
)

set "BT="
for /f "delims=" %%D in ('dir /b /ad "%SDK%\build-tools"') do (
    set "BTVER=%%D"
    set "BT=%SDK%\build-tools\%%D"
)
if "%BT%"=="" (
    echo [ERROR] No build-tools found in %SDK%\build-tools.
    exit /b 1
)
set "PATH=%JAVA_HOME%\bin;%PATH%"
echo [INFO] JDK: %JAVA_HOME%
echo [INFO] build-tools: %BTVER%

:: Library jars the helpers compile against (runtime classes ship inside car.dex / shizuku.dex)
set "CP=%PLATFORM%;%TOOLSDIR%car-lib\car-app-1.7.0.jar;%TOOLSDIR%car-lib\shizuku-api-13.1.5.jar;%TOOLSDIR%car-lib\lifecycle-common.jar"

:: 3. Clean and prepare the output tree (git-ignored)
set "OUT=%TOOLSDIR%build-nav"
rd /s /q "%OUT%" >nul 2>&1
mkdir "%OUT%\classes" >nul 2>&1
mkdir "%OUT%\nav" >nul 2>&1
mkdir "%OUT%\kbd" >nul 2>&1
if not exist "%OUT%\classes" exit /b 1

:: 4. Compile the injected helper sources (navigation + keyboard)
pushd "%TOOLSDIR%src"
(
    echo com\insightaautility\nav\NavigationActivity.java
    echo com\insightaautility\nav\NavigationCarService.java
    echo com\insightaautility\nav\TouchBridge.java
    echo com\insightaautility\game\KeyboardStay.java
) > "%OUT%\sources.txt"
"%JAVA_HOME%\bin\javac.exe" -encoding UTF-8 --release 8 -nowarn -cp "%CP%" -sourcepath . -d "%OUT%\classes" "@%OUT%\sources.txt"
set "JAC_ERR=%ERRORLEVEL%"
popd
if not "%JAC_ERR%"=="0" (
    echo [ERROR] javac failed.
    exit /b 1
)

:: 5. Jar one archive per dex so composition matches the shipped dexes exactly
"%JAVA_HOME%\bin\jar.exe" cf "%OUT%\nav.jar" -C "%OUT%\classes" com/insightaautility/nav
if errorlevel 1 exit /b 1
"%JAVA_HOME%\bin\jar.exe" cf "%OUT%\kbd.jar" -C "%OUT%\classes" com/insightaautility/game
if errorlevel 1 exit /b 1

:: 6. Dex (min-api 21 forces lambda desugaring so the helpers run in any patched app)
call "%BT%\d8.bat" --release --lib "%PLATFORM%" --classpath "%OUT%\classes" --classpath "%PLATFORM%" --classpath "%TOOLSDIR%car-lib\car-app-1.7.0.jar" --classpath "%TOOLSDIR%car-lib\shizuku-api-13.1.5.jar" --classpath "%TOOLSDIR%car-lib\lifecycle-common.jar" --min-api 21 --output "%OUT%\nav" "%OUT%\nav.jar"
if errorlevel 1 (
    echo [ERROR] d8 failed for navigation.dex.
    exit /b 1
)
call "%BT%\d8.bat" --release --lib "%PLATFORM%" --classpath "%OUT%\classes" --classpath "%PLATFORM%" --classpath "%TOOLSDIR%car-lib\car-app-1.7.0.jar" --classpath "%TOOLSDIR%car-lib\shizuku-api-13.1.5.jar" --classpath "%TOOLSDIR%car-lib\lifecycle-common.jar" --min-api 21 --output "%OUT%\kbd" "%OUT%\kbd.jar"
if errorlevel 1 (
    echo [ERROR] d8 failed for keyboard.dex.
    exit /b 1
)

:: 7. Install into tools\ (used by unit tests) and app assets (shipped in the APK)
copy /y "%OUT%\nav\classes.dex" "%TOOLSDIR%navigation.dex" >nul
copy /y "%OUT%\nav\classes.dex" "%ROOTDIR%\android\app\src\main\assets\navigation.dex" >nul
copy /y "%OUT%\kbd\classes.dex" "%TOOLSDIR%keyboard.dex" >nul
copy /y "%OUT%\kbd\classes.dex" "%ROOTDIR%\android\app\src\main\assets\keyboard.dex" >nul

echo [INFO] Rebuilt navigation.dex and keyboard.dex into tools\ and app assets.
exit /b 0
