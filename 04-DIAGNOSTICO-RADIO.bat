@echo off
setlocal
cd /d "%~dp0"
call windows\ambiente.bat
call windows\um-radio.bat || (pause & exit /b 1)
echo Modelo:
"%DMR_ADB%" shell getprop ro.product.model
echo Android:
"%DMR_ADB%" shell getprop ro.build.version.release
echo API:
"%DMR_ADB%" shell getprop ro.build.version.sdk
echo Arquiteturas:
"%DMR_ADB%" shell getprop ro.product.cpu.abilist
"%DMR_ADB%" shell getprop ro.product.cpu.abi
echo Tela:
"%DMR_ADB%" shell wm size
"%DMR_ADB%" shell wm density
echo Somente leitura - nenhum dado foi alterado.
pause
exit /b 0
