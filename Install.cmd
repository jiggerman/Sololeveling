@echo off
setlocal
pushd "%~dp0" || exit /b 1
if "%~1"=="" (
    powershell.exe -NoProfile -ExecutionPolicy Bypass -File ".\Install.ps1"
) else (
    powershell.exe -NoProfile -ExecutionPolicy Bypass -File ".\Install.ps1" -GameRoot "%~f1"
)
set "result=%errorlevel%"
popd
pause
exit /b %result%
