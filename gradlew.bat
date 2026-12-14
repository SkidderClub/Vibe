@echo off
call "%~dp0fabric\gradlew.bat" -p "%~dp0fabric" %*
exit /b %errorlevel%
