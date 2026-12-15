@echo off
chcp 65001 >nul
cd /d "%~dp0"

echo ============================================
echo   AlexMusic - Gradle Wrapper Setup
echo ============================================
echo.

where gradle >nul 2>nul
if %ERRORLEVEL% neq 0 (
    echo [!] Gradle not found in PATH.
    echo     Option A: Install Gradle 8.7+ (https://gradle.org) and re-run this script.
    echo     Option B: Open this project in Android Studio - it generates the wrapper on sync.
    echo.
    pause
    exit /b 1
)

echo Generating Gradle wrapper (8.7)...
call gradle wrapper --gradle-version 8.7

if %ERRORLEVEL% equ 0 (
    echo.
    echo [OK] Wrapper generated. You can now run build.bat / run_tests.bat.
) else (
    echo.
    echo [FAIL] Wrapper generation failed. Check the output above.
)

echo.
pause
