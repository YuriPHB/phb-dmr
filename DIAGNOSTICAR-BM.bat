@echo off
setlocal
cd /d "%~dp0"
title YuriPHB DMR LAB - diagnostico BM
set "ADB="
if exist "%~dp0adb.exe" set "ADB=%~dp0adb.exe"
if not defined ADB if defined ANDROID_HOME if exist "%ANDROID_HOME%\platform-tools\adb.exe" set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"
if not defined ADB if defined ANDROID_SDK_ROOT if exist "%ANDROID_SDK_ROOT%\platform-tools\adb.exe" set "ADB=%ANDROID_SDK_ROOT%\platform-tools\adb.exe"
if not defined ADB if exist "%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe" set "ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"
if not defined ADB (where adb.exe >nul 2>nul && set "ADB=adb.exe")
if not defined ADB (echo ADB nao encontrado. Instale Platform Tools. & pause & exit /b 1)
set "STATE="
for /f "delims=" %%S in ('call "%ADB%" get-state 2^>nul') do set "STATE=%%S"
if /i not "%STATE%"=="device" (echo Conecte somente um radio USB autorizado. & pause & exit /b 1)
set "OUT=%~dp0DIAGNOSTICO-BM-%RANDOM%-%RANDOM%.txt"
(
 echo YuriPHB DMR LAB - diagnostico somente leitura
 echo Modelo:
 "%ADB%" shell getprop ro.product.model
 echo Fabricante:
 "%ADB%" shell getprop ro.product.manufacturer
 echo Plataforma:
 "%ADB%" shell getprop ro.board.platform
 echo Android / API / ABI:
 "%ADB%" shell getprop ro.build.version.release
 "%ADB%" shell getprop ro.build.version.sdk
 "%ADB%" shell getprop ro.product.cpu.abi
 echo Tela / RAM / data:
 "%ADB%" shell wm size
 "%ADB%" shell cat /proc/meminfo | findstr /b "MemTotal:"
 "%ADB%" shell date
 echo Pacote e permissoes:
 "%ADB%" shell dumpsys package br.com.yuriphb.dmr | findstr /i "versionName versionCode android.permission.INTERNET android.permission.RECORD_AUDIO android.permission.ACCESS_NETWORK_STATE"
 echo PTT - identificacao do perfil (sem serial ou IMEI):
 "%ADB%" shell getprop ro.product.device
 echo Eventos BM do proprio aplicativo (TX/RX/eco/PTT nativo):
 "%ADB%" logcat -d -s YuriPHB-DMR:I *:S
) > "%OUT%" 2>&1
if not exist "%OUT%" (echo Nao foi possivel salvar. & pause & exit /b 1)
echo Salvo: %OUT%
echo Revise o arquivo antes de compartilhar. Nenhuma senha, chave ou pacote UDP bruto e solicitado.
pause
