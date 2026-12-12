@echo off
setlocal EnableExtensions DisableDelayedExpansion
title Vibe Fabric 26.4
pushd "%~dp0" || exit /b 1

if defined VIBE_FABRIC_JAVA_HOME (
    set "JAVA_HOME=%VIBE_FABRIC_JAVA_HOME%"
) else (
    for /d %%D in ("%LOCALAPPDATA%\VibeFabricToolchain\jdk-25*") do if exist "%%~fD\bin\javac.exe" set "JAVA_HOME=%%~fD"
)
if defined JAVA_HOME (
    if not exist "%JAVA_HOME%\bin\javac.exe" (
        echo Set VIBE_FABRIC_JAVA_HOME to a Java 25 JDK directory.
        popd
        exit /b 1
    )
)
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0..\tools\run-client.ps1" --fabric %*
set "VIBE_FABRIC_EXIT=%errorlevel%"
popd
exit /b %VIBE_FABRIC_EXIT%
