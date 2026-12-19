@echo off
setlocal
if not exist "%~dp0.runtime\" exit /b 0
> "%~dp0.runtime\stop-app.signal" (echo stop) || exit /b 1
echo Stop requested. MySQL and local data remain available.
