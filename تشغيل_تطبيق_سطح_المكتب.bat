@echo off
chcp 65001 >nul
if exist "%~dp0Sabbeh_Portable\SabbehBiKhushue.exe" (
    start "" "%~dp0Sabbeh_Portable\SabbehBiKhushue.exe"
) else (
    cd /d "%~dp0desktop"
    npm start
)
