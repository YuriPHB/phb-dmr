@echo off
setlocal
cd /d "%~dp0"
where javac.exe >nul 2>&1 || (echo JDK necessario. & pause & exit /b 1)
where java.exe >nul 2>&1 || (echo Java necessario. & pause & exit /b 1)
set "OUT=%TEMP%\YuriPHB-DMR-test-%RANDOM%-%RANDOM%"
mkdir "%OUT%" || exit /b 1
javac -source 8 -target 8 -d "%OUT%" core\src\main\java\br\com\yuriphb\dmr\core\*.java core\src\test\java\br\com\yuriphb\dmr\core\*.java
if errorlevel 1 goto fail
java -cp "%OUT%" br.com.yuriphb.dmr.core.CoreTest
if errorlevel 1 goto fail
rd /s /q "%OUT%"
pause
exit /b 0
:fail
rd /s /q "%OUT%"
echo Testes falharam.
pause
exit /b 1
