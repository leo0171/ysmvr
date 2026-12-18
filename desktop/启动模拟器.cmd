@echo off
setlocal
set "APP=%~dp0YSMVR-Desktop.jar"
if not exist "%APP%" (
    echo YSMVR-Desktop.jar is missing. Run gradlew.bat installDesktopSimulator in the project folder.
    pause
    exit /b 1
)
set "JAVA_EXE="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javaw.exe" set "JAVA_EXE=%JAVA_HOME%\bin\javaw.exe"
if exist "%ProgramFiles%\BellSoft\LibericaJDK-22\bin\javaw.exe" set "JAVA_EXE=%ProgramFiles%\BellSoft\LibericaJDK-22\bin\javaw.exe"
if exist "%ProgramFiles%\Microsoft\jdk-17.0.7.7-hotspot\bin\javaw.exe" set "JAVA_EXE=%ProgramFiles%\Microsoft\jdk-17.0.7.7-hotspot\bin\javaw.exe"
if not defined JAVA_EXE for %%J in (javaw.exe) do set "JAVA_EXE=%%~$PATH:J"
if not defined JAVA_EXE (
    echo YSMVR Desktop needs Java 17 or later. Please set JAVA_HOME.
    pause
    exit /b 1
)
if /i "%~1"=="--preview" goto preview
start "" "%JAVA_EXE%" -jar "%APP%"
exit /b %errorlevel%
:preview
for %%J in ("%JAVA_EXE%") do set "CONSOLE_JAVA=%%~dpJjava.exe"
"%CONSOLE_JAVA%" -Djava.awt.headless=true -jar "%APP%" --preview "%~dp0preview"
exit /b %errorlevel%
