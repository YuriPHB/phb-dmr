@echo off
setlocal
cd /d "%~dp0"
call windows\ambiente.bat
where java.exe >nul 2>&1 && java -version || echo Java nao localizado. Instale JDK 17.
where javac.exe >nul 2>&1 || echo Compilador javac nao localizado no PATH.
if defined DMR_GRADLE (call "%DMR_GRADLE%" --version) else echo Gradle nao localizado. Necessario Gradle 8.7.
if defined DMR_SDK (echo SDK: %DMR_SDK%) else echo Android SDK nao localizado.
if defined DMR_SDK if not exist "%DMR_SDK%\platforms\android-35\android.jar" echo Instale Android SDK Platform 35.
if defined DMR_SDK if not exist "%DMR_SDK%\build-tools\34.0.0" echo Instale Android SDK Build-Tools 34.0.0.
if defined DMR_ADB ("%DMR_ADB%" version) else echo ADB nao localizado.
echo.
echo Consulte README.md para configurar as ferramentas oficiais.
pause
exit /b 0
