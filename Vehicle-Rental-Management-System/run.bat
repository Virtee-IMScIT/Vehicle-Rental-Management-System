@echo off
rem Starts VRMS. Build first (build.bat) and configure config\db.properties (see README).
cd /d "%~dp0"
if not exist bin call build.bat
java -cp "bin;lib\*" com.vrms.main.MainApp
