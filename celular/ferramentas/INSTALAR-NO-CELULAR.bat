@echo off
setlocal
title PHB DMR Celular - instalar via USB (adb)
echo Conecte o celular no USB com depuracao USB ligada.
echo Coloque PHB-DMR-celular.apk nesta mesma pasta.
pause
adb devices
adb install -r PHB-DMR-celular.apk
if errorlevel 1 (echo. & echo FALHOU - veja a mensagem acima. & pause & exit /b 1)
echo Instalado. Abra o PHB DMR no celular.
pause
