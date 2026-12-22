@echo off
setlocal
cd /d "%~dp0"
call windows\ambiente.bat
if not defined DMR_GRADLE (echo Gradle 8.7 nao encontrado. & pause & exit /b 1)
if not defined DMR_SDK (echo Android SDK nao encontrado. & pause & exit /b 1)
if not exist "%DMR_SDK%\platforms\android-35\android.jar" (echo Instale SDK Platform 35. & pause & exit /b 1)
set "ANDROID_HOME=%DMR_SDK%"
call "%DMR_GRADLE%" :core:selfTest :app:testDebugUnitTest :app:assembleDebug --no-daemon
if errorlevel 1 (echo Compilacao falhou. & pause & exit /b 1)
if not exist "app\build\outputs\apk\debug\app-debug.apk" (echo APK nao encontrado. & pause & exit /b 1)
echo APK: app\build\outputs\apk\debug\app-debug.apk
echo Esta e uma versao BETA de bancada, sem transmissao.
pause
exit /b 0

