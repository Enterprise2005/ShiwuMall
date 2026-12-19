@echo off
setlocal
cd /d "%~dp0"
set "MALL_PWSH="
for /d %%D in ("%~dp0.tools\powershell-*") do if exist "%%~fD\pwsh.exe" if not defined MALL_PWSH set "MALL_PWSH=%%~fD\pwsh.exe"
for /f "delims=" %%P in ('where pwsh.exe 2^>nul') do if not defined MALL_PWSH set "MALL_PWSH=%%P"
if not defined MALL_PWSH if exist "%ProgramFiles%\PowerShell\7\pwsh.exe" set "MALL_PWSH=%ProgramFiles%\PowerShell\7\pwsh.exe"
if not defined MALL_PWSH if exist "%LOCALAPPDATA%\Microsoft\PowerShell\7\pwsh.exe" set "MALL_PWSH=%LOCALAPPDATA%\Microsoft\PowerShell\7\pwsh.exe"
if not defined MALL_PWSH (
  echo PowerShell 7 is required. Install it and reopen this launcher.
  pause
  exit /b 1
)
"%MALL_PWSH%" -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0ops\start-app.ps1" %*
if errorlevel 1 (
  pause
  exit /b 1
)
