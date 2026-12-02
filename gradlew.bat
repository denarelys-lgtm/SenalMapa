@echo off
setlocal
set GRADLE_VERSION=8.9
if not defined GRADLE_USER_HOME set GRADLE_USER_HOME=%USERPROFILE%\.gradle
set BASE=%GRADLE_USER_HOME%\senalmapa-wrapper
set DIST=%BASE%\gradle-%GRADLE_VERSION%
set GRADLE_BIN=%DIST%\bin\gradle.bat
if not exist "%GRADLE_BIN%" (
  if not exist "%BASE%" mkdir "%BASE%"
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$ErrorActionPreference='Stop'; $base='%BASE%'; New-Item -ItemType Directory -Force -Path $base | Out-Null; $zip=Join-Path $base 'gradle.zip'; Invoke-WebRequest 'https://services.gradle.org/distributions/gradle-%GRADLE_VERSION%-bin.zip' -OutFile $zip; Expand-Archive -Path $zip -DestinationPath $base -Force; Remove-Item $zip -Force"
  if errorlevel 1 exit /b 1
)
if not exist "%GRADLE_BIN%" (
  echo Gradle bootstrap failed.
  exit /b 1
)
call "%GRADLE_BIN%" %*
exit /b %ERRORLEVEL%
