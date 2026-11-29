@echo off
setlocal
set "JDK_BIN="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JDK_BIN=%JAVA_HOME%\bin\"
if not defined JDK_BIN (
    for /d %%D in ("C:\Program Files\Java\jdk*") do (
        if exist "%%~fD\bin\java.exe" set "JDK_BIN=%%~fD\bin\"
    )
)
if not exist out call build.bat
"%JDK_BIN%java" -cp out slaylang.IdeMain .
