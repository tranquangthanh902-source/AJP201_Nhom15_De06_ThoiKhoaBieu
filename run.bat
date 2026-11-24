@echo off
chcp 65001 >nul
set "JDK_BIN=C:\Users\ADMIN\Downloads\eclipse\plugins\org.eclipse.justj.openjdk.hotspot.jre.full.win32.x86_64_25.0.4.v20260826-0822\jre\bin"

if exist "%JDK_BIN%\java.exe" (
    set "JAVA_EXE=%JDK_BIN%\java.exe"
) else (
    set "JAVA_EXE=java"
)

"%JAVA_EXE%" -Dfile.encoding=UTF-8 -jar "%~dp0thoi-khoa-bieu.jar" %*
