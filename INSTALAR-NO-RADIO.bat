@echo off
setlocal
cd /d "%~dp0"
title YuriPHB DMR - Instalar no radio
echo ==========================================
echo   YuriPHB DMR beta-lab 16 - bancada
echo ==========================================
set "RC=1"
set "APK=%~dp0YuriPHB-DMR-beta-debug.apk"
if not exist "%APK%" (
  echo [ERRO] Coloque YuriPHB-DMR-beta-debug.apk nesta pasta.
  goto fim
)
set "ADB="
if exist "%~dp0adb.exe" set "ADB=%~dp0adb.exe"
if not defined ADB if defined ANDROID_HOME if exist "%ANDROID_HOME%\platform-tools\adb.exe" set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"
if not defined ADB if defined ANDROID_SDK_ROOT if exist "%ANDROID_SDK_ROOT%\platform-tools\adb.exe" set "ADB=%ANDROID_SDK_ROOT%\platform-tools\adb.exe"
if not defined ADB if exist "%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe" set "ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"
if not defined ADB (where adb.exe >nul 2>nul && set "ADB=adb.exe")
if not defined ADB (
  echo [ERRO] Instale Android SDK Platform-Tools ou coloque adb.exe e suas DLLs nesta pasta.
  goto fim
)
"%ADB%" devices
set "STATE="
for /f "delims=" %%S in ('call "%ADB%" get-state 2^>nul') do set "STATE=%%S"
if /i not "%STATE%"=="device" (
  echo [ERRO] Conecte somente um radio autorizado, desbloqueie e aceite a depuracao USB.
  goto fim
)
set "API="
for /f "delims=" %%A in ('call "%ADB%" shell getprop ro.build.version.sdk 2^>nul') do set "API=%%A"
if not defined API (
  echo [ERRO] API Android nao detectada.
  goto fim
)
echo %API%| findstr /r /x "[0-9][0-9]*" >nul
if errorlevel 1 goto fim
if %API% LSS 22 (
  echo [ERRO] Este dispositivo tem Android anterior a 5.1.
  goto fim
)
echo Android API %API%. APK debug LAB, DMR e LAN experimentais; teste de bancada.
choice /c SN /n /m "Instalar neste radio? [S/N] "
if errorlevel 2 (set "RC=0" & goto fim)
set "INSTALLLOG=%TEMP%\yuriphb-install-%RANDOM%-%RANDOM%.txt"
"%ADB%" install -r "%APK%" > "%INSTALLLOG%" 2>&1
set "INSTALLRC=%ERRORLEVEL%"
type "%INSTALLLOG%"
findstr /i /c:"Failure" /c:"Error" "%INSTALLLOG%" >nul
if not errorlevel 1 (
  del "%INSTALLLOG%" >nul 2>nul
  echo [ERRO] A instalacao falhou. Nao foi aberta a versao anterior.
  echo Se a assinatura divergir, remova manualmente somente o YuriPHB DMR apos backup.
  goto fim
)
findstr /i /c:"Success" "%INSTALLLOG%" >nul
set "INSTALLSUCCESS=%ERRORLEVEL%"
del "%INSTALLLOG%" >nul 2>nul
if not "%INSTALLRC%"=="0" goto fim
if not "%INSTALLSUCCESS%"=="0" (
  echo [ERRO] O ADB nao confirmou Success.
  goto fim
)
"%ADB%" shell dumpsys package br.com.yuriphb.dmr | findstr /c:"versionName=beta-lab" >nul
if errorlevel 1 (
  echo [ERRO] A versao esperada beta-lab nao foi encontrada.
  goto fim
)
"%ADB%" shell dumpsys package br.com.yuriphb.dmr | findstr /r /c:"versionCode=16[ ]" >nul
if errorlevel 1 (
  echo [ERRO] versionCode 16 nao confirmado.
  goto fim
)
echo Verificando pacote instalado...
"%ADB%" shell pm path br.com.yuriphb.dmr | findstr /b "package:"
if errorlevel 1 goto fim
echo Abrindo aplicativo...
set "LAUNCHLOG=%TEMP%\yuriphb-launch-%RANDOM%-%RANDOM%.txt"
"%ADB%" shell am start -W -n br.com.yuriphb.dmr/.MainActivity > "%LAUNCHLOG%" 2>&1
type "%LAUNCHLOG%"
findstr /i /c:"Error" /c:"Exception" "%LAUNCHLOG%" >nul
if not errorlevel 1 (
  del "%LAUNCHLOG%" >nul 2>nul
  echo [ERRO] Activity nao abriu. Confira a resposta acima.
  goto fim
)
findstr /i /c:"Status: ok" "%LAUNCHLOG%" >nul
set "STARTED=%ERRORLEVEL%"
del "%LAUNCHLOG%" >nul 2>nul
if not "%STARTED%"=="0" (
  echo [ERRO] Nao foi possivel abrir. Confira a resposta do Android.
  goto fim
)
echo Confira a tela do radio. Nenhum launcher ou firmware foi alterado.
set "RC=0"
:fim
echo.
pause
exit /b %RC%


