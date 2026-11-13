@echo off
setlocal enabledelayedexpansion

echo ============================================================
echo   Wanyambi Class (SUZA) - Maandalizi ya Android Studio
echo ============================================================
echo.

REM 1. Hakikisha tuko ndani ya folda sahihi yenye settings.gradle.kts
if not exist "settings.gradle.kts" (
    echo [ONYO] Faili la settings.gradle.kts halipo kwenye folda hii: %CD%
    echo Tunatafuta folda sahihi ya mradi ndani yake...
    for /d %%D in (*) do (
        if exist "%%D\settings.gradle.kts" (
            echo.
            echo [IMEONEKANA!] Folda sahihi ya mradi ipo hapa:
            echo    %CD%\%%D
            echo.
            echo Kwenye Android Studio, bofya File ^> Open kisha chagua folda hiyo hapo juu!
            cd /d "%%D"
            goto :found_project
        )
    )
    echo [HITILAFU] Hatukupata settings.gradle.kts. Hakikisha ume-Extract ZIP yote vizuri.
    pause
    exit /b 1
)

:found_project
echo [1/3] Folda sahihi ya Gradle imethibitishwa: %CD%

REM 2. Tengeneza debug.keystore kutoka debug.keystore.base64 au keytool kama haipo
if not exist "debug.keystore" (
    if exist "debug.keystore.base64" (
        echo [2/3] Tunatengeneza debug.keystore kutoka debug.keystore.base64...
        powershell -NoProfile -ExecutionPolicy Bypass -Command "$b64 = (Get-Content 'debug.keystore.base64' -Raw).Trim(); [System.IO.File]::WriteAllBytes('debug.keystore', [System.Convert]::FromBase64String($b64))"
    ) else (
        echo [2/3] Tunatengeneza debug.keystore mpya kupitia keytool...
        keytool -genkeypair -keystore debug.keystore -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
    )
    if exist "debug.keystore" (
        echo      - debug.keystore imetengenezwa kikamilifu!
    ) else (
        echo      - [ONYO] Imeshindikana kutengeneza debug.keystore.
    )
) else (
    echo [2/3] debug.keystore tayari ipo.
)

REM 3. Hakikisha Gradle Wrapper inafanya kazi
echo [3/3] Tunakagua Gradle Wrapper (Gradle 9.3.1)...
if exist "gradlew.bat" (
    call gradlew.bat --version
) else (
    echo [ONYO] gradlew.bat haipo!
)

echo.
echo ============================================================
echo   TAYARI! Sasa fungua Android Studio:
echo   1. Bofya File ^> Close Project (kama kuna mradi mwingine wazi)
echo   2. Bofya Open
echo   3. Chagua folda HII HASA: %CD%
echo   4. Hakikisha File ^> Settings ^> Build Tools ^> Gradle ^>
echo      Gradle JDK ni JDK 21 (au jbr-21 Embedded JDK)
echo ============================================================
pause
