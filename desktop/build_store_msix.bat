@echo off
setlocal
chcp 65001 > nul
set "NODE_EXE=E:\boss\nodejs\node.exe"
if not exist "%NODE_EXE%" set "NODE_EXE=C:\boss\nodejs\node.exe"
if not exist "%NODE_EXE%" set "NODE_EXE=node"
set "PATH=E:\boss\nodejs;C:\boss\nodejs;%PATH%"

cd /d "%~dp0"
echo ========================================================
echo   Building Sabbeh BiKhushue Microsoft Store MSIX Package (v1.8.0)
echo ========================================================
echo.
"%NODE_EXE%" "%~dp0pack_msix_v1.3.js"

if %ERRORLEVEL% equ 0 (
    echo.
    echo ========================================================
    echo   [SUCCESS] Package built successfully!
    echo   Path: %~dp0dist_store\Sabbeh_BiKhushue_v1.8_MicrosoftStore.msix
    echo ========================================================
) else (
    echo.
    echo [ERROR] Build failed with error code: %ERRORLEVEL%
    exit /b %ERRORLEVEL%
)
endlocal
