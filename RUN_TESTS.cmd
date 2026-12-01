@echo off
setlocal
cd /d "%~dp0"
py -3 tools\h51231\test_first_folder.py
if errorlevel 1 exit /b 1
where javac >nul 2>&1
if errorlevel 1 (
  echo Java contract tests skipped: JDK not installed
  exit /b 0
)
set "OUT=%TEMP%\LensDrop_H51231_Java_Test"
if not exist "%OUT%" mkdir "%OUT%"
javac -d "%OUT%" tools\h51231\FirstFolderRouteContractTest.java
if errorlevel 1 exit /b 1
java -cp "%OUT%" FirstFolderRouteContractTest
exit /b %errorlevel%
