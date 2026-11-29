@echo off
setlocal enabledelayedexpansion
set "JDK_BIN="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javac.exe" set "JDK_BIN=%JAVA_HOME%\bin\"
if not defined JDK_BIN (
    for /d %%D in ("C:\Program Files\Java\jdk*") do (
        if exist "%%~fD\bin\javac.exe" set "JDK_BIN=%%~fD\bin\"
    )
)
if not exist out mkdir out
if exist sources.tmp del sources.tmp
for /f "delims=" %%F in ('dir /s /b src\*.java') do (
    set "LINE=%%F"
    set "LINE=!LINE:\=/!"
    echo "!LINE!">> sources.tmp
)
"%JDK_BIN%javac" --release 17 -encoding UTF-8 -d out @sources.tmp
set ERR=%ERRORLEVEL%
del sources.tmp
if %ERR% neq 0 (
    echo Build failed!
    exit /b %ERR%
)
"%JDK_BIN%jar" --create --file SlayLang.jar --main-class slaylang.Main -C out .
if %ERRORLEVEL% neq 0 (
    echo Packaging SlayLang.jar failed!
    exit /b %ERRORLEVEL%
)
echo Build succeeded: out\ and SlayLang.jar ready.
