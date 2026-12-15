@echo off
chcp 65001 >nul
cd /d "%~dp0"

echo ============================================
echo   AlexMusic - Release Build (unsigned)
echo ============================================
echo.

if not exist gradlew.bat (
    echo [!] gradlew.bat not found.
    echo     Open this project in Android Studio first.
    pause
    exit /b 1
)

call gradlew.bat assembleRelease 2&gt;&amp;1

if %ERRORLEVEL% equ 0 (
    echo.
    echo [OK] Release APK built successfully (unsigned).
    echo      Output: app\build\outputs\apk\release\app-release-unsigned.apk
    echo.
    echo      To sign: Build ^> Generate Signed Bundle / APK
) else (
    echo.
    echo [FAIL] Build failed. Check the output above.
)

echo.
pause
