@echo off
setlocal EnableExtensions DisableDelayedExpansion
cd /d "%~dp0"
set "PKG=br.com.yuriphb.dmr"
set "LAB=15"
set "MODE=%~1"
set "RC=1"
set "WORK="
if /i "%MODE%"=="verificar" goto preparar
if /i "%MODE%"=="antigas" goto preparar
if /i "%MODE%"=="desinstalar" goto preparar
echo Uso: execute um dos tres BATs de manutencao.
exit /b 1

:preparar
set "ADB="
if exist "%~dp0adb.exe" set "ADB=%~dp0adb.exe"
if not defined ADB if defined ANDROID_HOME if exist "%ANDROID_HOME%\platform-tools\adb.exe" set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"
if not defined ADB if defined ANDROID_SDK_ROOT if exist "%ANDROID_SDK_ROOT%\platform-tools\adb.exe" set "ADB=%ANDROID_SDK_ROOT%\platform-tools\adb.exe"
if not defined ADB if exist "%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe" set "ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"
if not defined ADB for /f "delims=" %%A in ('where adb.exe 2^>nul') do if not defined ADB set "ADB=%%A"
if not defined ADB (
  echo [ERRO] ADB nao encontrado. Instale Android SDK Platform-Tools.
  goto fim
)
set "ANDROID_SERIAL="
set "CANDIDATE=%TEMP%\yuriphb-dmr-%RANDOM%-%RANDOM%-%RANDOM%"
mkdir "%CANDIDATE%" 2>nul || goto fim
set "WORK=%CANDIDATE%"
call :alvo || goto fim
set "TARGET=%SERIAL%"
call :versao || goto fim
if "%PRESENTE%"=="0" (
  echo O pacote DMR nao esta instalado neste radio.
  set "RC=0"
  goto fim
)
echo Pacote: %PKG%
echo versionCode=%VERSION%
findstr /r /c:"^[ ]*versionName=" "%WORK%\pacote.txt"
if /i "%MODE%"=="verificar" (
  set "RC=0"
  goto fim
)
if /i "%MODE%"=="antigas" if %VERSION% GEQ %LAB% (
  echo [PROTEGIDO] LAB 15 ou superior. Nenhuma remocao realizada.
  set "RC=0"
  goto fim
)
set "ORIGINAL=%VERSION%"
echo.
echo ATENCAO: a remocao apaga perfil, senha guardada, historico e favoritos.
echo Desconecte BM, encerre TX, registre o perfil e selecione o launcher original.
if /i "%MODE%"=="desinstalar" (
  echo Este modo pode remover inclusive o LAB funcional.
  choice /c SN /n /m "Deseja remover completamente o YuriPHB DMR? [S/N] "
  if errorlevel 2 goto cancelado
  if not errorlevel 1 goto cancelado
)
choice /c SN /n /m "Confirma backup manual e exclusao do pacote exibido? [S/N] "
if errorlevel 2 goto cancelado
if not errorlevel 1 goto cancelado
rem Revalida alvo e versao apos confirmacao. Nao usa outro dispositivo.
call :alvo || goto fim
if not "%SERIAL%"=="%TARGET%" (
  echo [ERRO] O dispositivo mudou. Cancelado.
  goto fim
)
call :versao || goto fim
if not "%PRESENTE%"=="1" goto fim
if not "%VERSION%"=="%ORIGINAL%" (
  echo [ERRO] A versao mudou. Cancelado.
  goto fim
)
if /i "%MODE%"=="antigas" if %VERSION% GEQ %LAB% goto fim
"%ADB%" -s "%TARGET%" uninstall %PKG% > "%WORK%\remocao.txt" 2>&1
if errorlevel 1 (
  type "%WORK%\remocao.txt"
  goto fim
)
type "%WORK%\remocao.txt"
findstr /x /c:"Success" "%WORK%\remocao.txt" >nul || goto fim
call :versao || goto fim
if not "%PRESENTE%"=="0" (
  echo [ERRO] O pacote ainda aparece no radio. Nao tente remover outros apps.
  goto fim
)
echo Remocao confirmada. Nenhum outro pacote foi solicitado.
set "RC=0"
goto fim

:cancelado
echo Cancelado pelo usuario. Nenhuma exclusao solicitada.
set "RC=0"
goto fim

:alvo
set "SERIAL="
set "STATE="
set "COUNT=0"
"%ADB%" devices > "%WORK%\devices.txt" 2> "%WORK%\erro.txt"
if errorlevel 1 (
  echo [ERRO] Falha ao consultar ADB.
  exit /b 1
)
findstr /b /c:"List of devices attached" "%WORK%\devices.txt" >nul || exit /b 1
for /f "usebackq skip=1 tokens=1,2" %%A in ("%WORK%\devices.txt") do (
  set /a COUNT+=1 >nul
  set "SERIAL=%%A"
  set "STATE=%%B"
)
if not "%COUNT%"=="1" (
  echo [ERRO] Conecte somente um radio; nenhum outro dispositivo ou emulador.
  exit /b 1
)
if /i not "%STATE%"=="device" (
  echo [ERRO] Radio offline ou nao autorizado. Aceite a depuracao USB.
  exit /b 1
)
rem Serial restrito a caracteres usuais de ADB para evitar argumentos invalidos.
setlocal EnableDelayedExpansion
echo(!SERIAL!| findstr /r /x "[A-Za-z0-9_.:-][A-Za-z0-9_.:-]*" >nul
if errorlevel 1 (endlocal & exit /b 1)
endlocal
"%ADB%" -s "%SERIAL%" get-state > "%WORK%\estado.txt" 2>nul || exit /b 1
findstr /x /c:"device" "%WORK%\estado.txt" >nul || exit /b 1
exit /b 0

:versao
set "PRESENTE=0"
set "VERSION="
set "VC_COUNT=0"
"%ADB%" -s "%TARGET%" shell pm list packages %PKG% > "%WORK%\lista.txt" 2> "%WORK%\erro.txt"
if errorlevel 1 (
  echo [ERRO] Nao foi possivel consultar pacotes.
  exit /b 1
)
rem Rejeita respostas nao vazias que nao sejam linhas de pacotes.
findstr /r /v /c:"^package:[A-Za-z0-9_.][A-Za-z0-9_.]*$" /c:"^$" "%WORK%\lista.txt" >nul
if not errorlevel 1 (
  echo [ERRO] Resposta inesperada do gerenciador de pacotes.
  exit /b 1
)
findstr /x /c:"package:br.com.yuriphb.dmr" "%WORK%\lista.txt" >nul
if errorlevel 1 exit /b 0
set "PRESENTE=1"
"%ADB%" -s "%TARGET%" shell dumpsys package %PKG% > "%WORK%\pacote.txt" 2> "%WORK%\erro.txt"
if errorlevel 1 exit /b 1
for /f "tokens=2 delims== " %%V in ('findstr /r /c:"^[ ]*versionCode=[0-9][0-9]*" "%WORK%\pacote.txt"') do (
  set /a VC_COUNT+=1 >nul
  set "VERSION=%%V"
)
if not "%VC_COUNT%"=="1" (
  echo [ERRO] Nao foi possivel determinar uma unica versao. Nenhuma remocao.
  exit /b 1
)
setlocal EnableDelayedExpansion
echo(!VERSION!| findstr /r /x "[1-9][0-9]*" >nul
if errorlevel 1 (endlocal & exit /b 1)
if not "!VERSION:~9,1!"=="" (endlocal & exit /b 1)
endlocal
exit /b 0

:fim
if defined WORK if exist "%WORK%\" rd /s /q "%WORK%"
if not "%RC%"=="0" echo [ERRO] Operacao nao confirmada. Confira o radio; nao repita cegamente.
echo.
pause
exit /b %RC%
