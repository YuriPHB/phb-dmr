@echo off
setlocal
cd /d "%~dp0"
call windows\ambiente.bat
set "APK=%CD%\app\build\outputs\apk\debug\app-debug.apk"
if not exist "%APK%" (echo Primeiro compile pelo 03-COMPILAR-APK.bat. & pause & exit /b 1)
call windows\um-radio.bat || (pause & exit /b 1)
set "API="
for /f "delims=" %%A in ('call "%DMR_ADB%" shell getprop ro.build.version.sdk') do set "API=%%A"
if not defined API (echo API nao detectada. & pause & exit /b 1)
if %API% LSS 22 (echo Este radio tem Android anterior a 5.1. & pause & exit /b 1)
echo Instalacao: YuriPHB DMR beta (APK debug). Nao altera firmware ou launcher padrao.
choice /c SN /n /m "Instalar neste radio? [S/N] "
if errorlevel 2 exit /b 0
"%DMR_ADB%" install -r "%APK%"
if errorlevel 1 (echo Instalacao falhou. Nao desinstalaremos nenhum app automaticamente. & pause & exit /b 1)
echo Instalacao concluida. Execute 06-ABRIR-APP.bat.
pause
exit /b 0

