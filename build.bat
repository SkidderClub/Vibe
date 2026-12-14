@echo off
setlocal
if defined VIBE_FABRIC_JAVA_HOME (
    set "JAVA_HOME=%VIBE_FABRIC_JAVA_HOME%"
) else (
    for /d %%D in ("%LOCALAPPDATA%\VibeFabricToolchain\jdk-25*") do if exist "%%~fD\bin\javac.exe" set "JAVA_HOME=%%~fD"
)
if "%~1"=="" (
    call "%~dp0gradlew.bat" build
) else (
    call "%~dp0gradlew.bat" %*
)
exit /b %errorlevel%
