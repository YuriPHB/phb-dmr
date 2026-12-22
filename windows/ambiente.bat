@echo off
rem Called by scripts with working directory project root. No downloads or settings changes.
set "DMR_GRADLE="
set "DMR_ADB="
set "DMR_SDK="
if defined ANDROID_HOME set "DMR_SDK=%ANDROID_HOME%"
if not defined DMR_SDK if defined ANDROID_SDK_ROOT set "DMR_SDK=%ANDROID_SDK_ROOT%"
if not defined DMR_SDK if exist "%LOCALAPPDATA%\Android\Sdk" set "DMR_SDK=%LOCALAPPDATA%\Android\Sdk"
if defined DMR_SDK if exist "%DMR_SDK%\platform-tools\adb.exe" set "DMR_ADB=%DMR_SDK%\platform-tools\adb.exe"
if not defined DMR_ADB for /f "delims=" %%A in ('where adb.exe 2^>nul') do if not defined DMR_ADB set "DMR_ADB=%%A"
if exist "%CD%\gradlew.bat" set "DMR_GRADLE=%CD%\gradlew.bat"
if not defined DMR_GRADLE for /f "delims=" %%G in ('where gradle.bat 2^>nul') do if not defined DMR_GRADLE set "DMR_GRADLE=%%G"
exit /b 0
