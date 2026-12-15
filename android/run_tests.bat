@echo off
chcp 65001 >nul
cd /d "%~dp0"

echo ============================================
echo   AlexMusic - Unit Tests
echo ============================================
echo.

if not exist gradlew.bat (
    echo [!] gradlew.bat not found.
    echo     Open this project in Android Studio first.
    pause
    exit /b 1
)

call gradlew.bat test 2>&1

if %ERRORLEVEL% equ 0 (
    echo.
    echo [OK] All unit tests passed.
) else (
    echo.
    echo [FAIL] Some tests failed. Check the output above.
)

echo.
pause
