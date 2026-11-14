@echo off
setlocal
title Soul Knight Remake

chcp 65001 >nul
cd /d "%~dp0"

:: Auto-detect project root if run from outer folder
if not exist "src" (
    if exist "OurFirstGameOOP-main\src" (
        cd /d "%~dp0OurFirstGameOOP-main"
    )
)

if not exist "src" goto :err_no_src

:: Check if javac is available in PATH
set "JAVAC_BIN=javac"
set "JAVA_BIN=java"

where javac >nul 2>nul
if %errorlevel% equ 0 goto :jdk_ready

:: Check JAVA_HOME
if defined JAVA_HOME (
    if exist "%JAVA_HOME%\bin\javac.exe" (
        set "JAVAC_BIN=%JAVA_HOME%\bin\javac.exe"
        set "JAVA_BIN=%JAVA_HOME%\bin\java.exe"
        goto :jdk_ready
    )
)

:: Search common 64-bit JDK paths
for /d %%D in ("C:\Program Files\Java\jdk*" "C:\Program Files\Eclipse Adoptium\jdk*" "C:\Program Files\Microsoft\jdk*" "C:\Program Files\Amazon Corretto\jdk*" "C:\Program Files\Zulu\zulu*") do (
    if exist "%%D\bin\javac.exe" (
        set "JAVAC_BIN=%%D\bin\javac.exe"
        set "JAVA_BIN=%%D\bin\java.exe"
        goto :jdk_ready
    )
)

:: Search common 32-bit JDK paths
for /d %%D in ("C:\Program Files (x86)\Java\jdk*") do (
    if exist "%%D\bin\javac.exe" (
        set "JAVAC_BIN=%%D\bin\javac.exe"
        set "JAVA_BIN=%%D\bin\java.exe"
        goto :jdk_ready
    )
)

goto :err_no_jdk

:jdk_ready
:: Build phase
echo ======================================================================
echo [1/2] Dang bien dich ma nguon Java (javac)...
echo ======================================================================

if not exist "out" mkdir "out"

set "SOURCES_LIST=%TEMP%\game_sources_%RANDOM%.txt"
if exist "%SOURCES_LIST%" del "%SOURCES_LIST%"

setlocal enabledelayedexpansion
for /r src %%i in (*.java) do (
    set "f=%%i"
    set "f=!f:\=/!"
    echo "!f!">>"%SOURCES_LIST%"
)
endlocal

"%JAVAC_BIN%" -encoding UTF-8 -d "out" @"%SOURCES_LIST%"
set "COMPILE_ERROR=%errorlevel%"

if exist "%SOURCES_LIST%" del "%SOURCES_LIST%"

if %COMPILE_ERROR% neq 0 (
    echo.
    echo ======================================================================
    echo [LOI] Bien dich that bai voi ma loi %COMPILE_ERROR%!
    echo ======================================================================
    pause
    exit /b %COMPILE_ERROR%
)

echo Bien dich thanh cong!

:: Check for build-only flags
if /i "%~1"=="--build-only" goto :done
if /i "%~1"=="-b" goto :done
if /i "%~1"=="build" goto :done

:: Run phase
echo.
echo ======================================================================
echo [2/2] Dang khoi dong game (Main.Main)...
echo ======================================================================
echo.

"%JAVA_BIN%" -cp "out;res" Main.Main
set "RUN_ERROR=%errorlevel%"

if %RUN_ERROR% neq 0 (
    echo.
    echo ======================================================================
    echo Game da thoat voi ma loi: %RUN_ERROR%
    echo ======================================================================
    pause
    exit /b %RUN_ERROR%
)

:done
exit /b 0

:err_no_jdk
echo ======================================================================
echo [LOI] Khong tim thay Java Development Kit (JDK) tren he thong!
echo ======================================================================
echo De bien dich va chay game nay, may tinh can duoc cai dat JDK (Java 17+).
echo.
echo Ban co the cai dat JDK nhanh bang cach mo PowerShell hoac CMD va chay:
echo     winget install Microsoft.OpenJDK.21
echo.
echo Hoac tai bo cai dat truc tiep tu:
echo     https://adoptium.net/
echo.
echo Sau khi cai dat xong, hay mo lai file run.bat!
echo ======================================================================
echo.
pause
exit /b 1

:err_no_src
echo ======================================================================
echo [LOI] Khong tim thay thu muc 'src'!
echo Vui long dam bao file run.bat nam trong thu muc chua ma nguon du an.
echo ======================================================================
echo.
pause
exit /b 1
