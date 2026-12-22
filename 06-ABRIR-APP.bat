@echo off
setlocal
cd /d "%~dp0"
call windows\ambiente.bat
call windows\um-radio.bat || (pause & exit /b 1)
"%DMR_ADB%" shell am start -n br.com.yuriphb.dmr/.MainActivity
if errorlevel 1 (echo Nao foi possivel abrir. & pause & exit /b 1)
echo Para escolher a tela inicial, no aplicativo: Ajustes - Escolher launcher padrao.
echo Se preferir, mantenha o launcher original e abra YuriPHB DMR como app comum.
pause
exit /b 0
