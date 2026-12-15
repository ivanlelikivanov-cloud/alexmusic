@echo off
chcp 65001 >nul
cd /d "%~dp0"

:: Запуск прокси Яндекс+ВК на 8485
start "AlexMusic Proxy" /min python yandex_vk_proxy.py

:: Релей googlevideo-потоков на 8486 (телефон получает 403 напрямую)
start "AlexMusic Relay" /min python stream_relay.py

:: Ждём пока прокси поднимется
timeout /t 2 /nobreak >nul

:: Запуск HTTP сервера для приложения на 8731
start "" "http://127.0.0.1:8731/"
python -m http.server 8731 --bind 127.0.0.1
