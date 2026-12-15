@echo off
chcp 65001 >nul
cd /d "%~dp0"

echo ============================================
echo   AlexMusic - Debug Build
echo ============================================
echo.

if not exist gradlew.bat (
    echo [!] gradlew.bat not found.
    echo     Open this project in Android Studio first.
    pause
    exit /b 1
)

call gradlew.bat assembleDebug 2&gt;&amp;1

if %ERRORLEVEL% equ 0 (
    echo.
    echo [OK] Debug APK built successfully.
    echo      Output: app\build\outputs\apk\debug\app-debug.apk
) else (
    echo.
    echo [FAIL] Build failed. Check the output above.
)

echo.
pause
