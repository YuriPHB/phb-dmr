@echo off
setlocal
if not exist "%~dp0DMR-MANUTENCAO.bat" (
  echo [ERRO] Baixe DMR-MANUTENCAO.bat e mantenha na mesma pasta.
  pause
  exit /b 1
)
call "%~dp0DMR-MANUTENCAO.bat" desinstalar
exit /b %ERRORLEVEL%
