@echo off
chcp 65001 >nul
cd /d "%~dp0"
if exist "node_modules\.bin\electron.cmd" (
    start "" "node_modules\.bin\electron.cmd" .
) else (
    npm start
)

