@echo off
if not defined DMR_ADB (
 echo ADB nao encontrado. Instale Android SDK Platform-Tools.
 exit /b 1
)
"%DMR_ADB%" devices
set "DMR_STATE="
for /f "delims=" %%S in ('call "%DMR_ADB%" get-state 2^>nul') do set "DMR_STATE=%%S"
if /i not "%DMR_STATE%"=="device" (
 echo Nenhum radio autorizado ou mais de um dispositivo conectado.
 echo Conecte apenas o radio alvo, desbloqueie a tela e autorize a depuracao USB.
 exit /b 1
)
exit /b 0
