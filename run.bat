@echo off
rem Compiles FundBridge and starts it (Windows). Then open http://localhost:8080 in a browser.
cd /d "%~dp0"
if not exist out mkdir out
javac --release 17 -encoding UTF-8 -d out src\*.java && java -cp out Main
pause
