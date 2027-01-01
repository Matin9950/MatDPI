@echo off
setlocal
set "REPO_ROOT=%~dp0..\.."
for %%I in ("%REPO_ROOT%") do set "REPO_ROOT=%%~fI"
set "PROTON_ROOT=%REPO_ROOT%\third_party\proton-protun"
set "LOCK_FILE=%PROTON_ROOT%\Cargo.lock"
set "BACKUP_FILE=%TEMP%\matdpi-proton-cargo-lock-%RANDOM%.tmp"
set "HAD_LOCK=0"
if exist "%LOCK_FILE%" (
  copy /y "%LOCK_FILE%" "%BACKUP_FILE%" >nul
  set "HAD_LOCK=1"
)
if exist "%LOCK_FILE%" del "%LOCK_FILE%"
cd /d "%PROTON_ROOT%" || goto :fail
cargo update
if errorlevel 1 goto :fail
cargo update -p pvpnclient --precise 1.5.1
if errorlevel 1 goto :fail
rem Keep the Proton 1.5.x dependency family together: muon 2.4.1 and
rem BoringTun 3.0.0 both use proton-os-interface 0.2.x.
cargo update -p proton-boringtun --precise 3.0.0
if errorlevel 1 goto :fail
cargo update -p muon --precise 2.4.1
if errorlevel 1 goto :fail
cargo tree -i proton-os-interface@0.2.7
if errorlevel 1 goto :fail
cargo tree -i proton-os-interface@0.3.11
if not errorlevel 1 (
  echo Unexpected proton-os-interface 0.3.x dependency remains.
  goto :fail
)
cargo tree -i proton-os-interface@0.2.6
if not errorlevel 1 (
  cargo update -p proton-os-interface@0.2.6 --precise 0.2.7
  if errorlevel 1 goto :fail
)
cargo tree -d
if errorlevel 1 goto :fail
cd /d "%PROTON_ROOT%\vpn-core-android" || goto :fail
call gradlew.bat --no-daemon -PprotunCoreVersionName=0.1.0 :vpn-core-rust:assembleRelease :vpn-core:assembleRelease
if errorlevel 1 goto :fail
goto :success

:fail
set "RESULT=%ERRORLEVEL%"
if exist "%LOCK_FILE%" del "%LOCK_FILE%"
if "%HAD_LOCK%"=="1" copy /y "%BACKUP_FILE%" "%LOCK_FILE%" >nul
if exist "%BACKUP_FILE%" del "%BACKUP_FILE%"
exit /b %RESULT%

:success
if exist "%LOCK_FILE%" del "%LOCK_FILE%"
if "%HAD_LOCK%"=="1" copy /y "%BACKUP_FILE%" "%LOCK_FILE%" >nul
if exist "%BACKUP_FILE%" del "%BACKUP_FILE%"
exit /b 0
