@echo off
rem Compiles the application into .\bin  (needs a JDK 11+; javac must be on PATH)
cd /d "%~dp0"
if exist bin rmdir /s /q bin
mkdir bin
dir /s /b src\*.java > sources.txt
javac -encoding UTF-8 -cp "lib\*" -d bin @sources.txt
del sources.txt
if errorlevel 1 (echo Build FAILED & exit /b 1)
echo Build OK -^> bin\
