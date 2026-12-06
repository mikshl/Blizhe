@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo Сервер для телефонов в этой Wi-Fi сети: http://192.168.1.150:8765
python server\server.py
pause
