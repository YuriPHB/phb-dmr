@echo off
setlocal
cd /d "%~dp0"
:menu
cls
echo ==========================================
echo     YuriPHB DMR - Beta - bancada
echo ==========================================
echo 1. Verificar ferramentas no PC
echo 2. Testar nucleo DMR
echo 3. Compilar APK de bancada
echo 4. Diagnosticar radio por USB
echo 5. Instalar APK no radio
echo 6. Abrir app e configuracao de launcher
echo 7. Abrir instrucoes
echo 0. Sair
choice /c 12345670 /n /m "Opcao: "
if errorlevel 8 exit /b 0
if errorlevel 7 (start "" "%~dp0README.md" & goto menu)
if errorlevel 6 (call "%~dp006-ABRIR-APP.bat" & goto menu)
if errorlevel 5 (call "%~dp005-INSTALAR-RADIO.bat" & goto menu)
if errorlevel 4 (call "%~dp004-DIAGNOSTICO-RADIO.bat" & goto menu)
if errorlevel 3 (call "%~dp003-COMPILAR-APK.bat" & goto menu)
if errorlevel 2 (call "%~dp002-TESTAR-CORE.bat" & goto menu)
call "%~dp001-VERIFICAR-PC.bat"
goto menu

