@echo off

:: ------ ENVIRONMENT --------------------------------------------------------
setlocal enabledelayedexpansion

:: ----------- ENVIRONMENT CHECK ------------------------------------------
if "%PROJECT_VERSION%"=="" (
    echo Missing PROJECT_VERSION
    exit /b 1
)
if "%APP_VERSION%"=="" (
    echo Missing APP_VERSION
    exit /b 1
)

:: ----------- DOWNLOAD JVM ------------------------------------------------
set JVM=zulu25.38.201-ca-jdk25.0.5.1-win_x64
set ZIP=%JVM%.zip
set JAVA_HOME=.jdks\%JVM%

if exist "%JAVA_HOME%\" (
    echo Using existing JDK from %JAVA_HOME%
) else (
    rmdir /s /q "%JAVA_HOME%" 2>nul
    if not exist .jdks mkdir .jdks
    curl -fL -o %ZIP% https://cdn.azul.com/zulu/bin/%ZIP% || exit /b 1
    rem Expand-Archive is broken on some PowerShell versions, tar ships with Windows 10+
    rem Git Bash puts GNU tar first in the path and it can not extract zip files, so use the one from Windows
    "%SystemRoot%\System32\tar.exe" -xf %ZIP% -C .jdks || exit /b 1
)

if not exist "%JAVA_HOME%\bin\jpackage.exe" (
    echo Could not find a JDK in %JAVA_HOME%
    exit /b 1
)

set JAVA_VERSION=25
set MAIN_JAR=ugs-fx-%PROJECT_VERSION%.jar

echo Java home: %JAVA_HOME%
echo Project version: %PROJECT_VERSION%
echo App version: %APP_VERSION%
echo Main JAR file: %MAIN_JAR%

:: ----------- SETUP DIRECTORIES AND FILES --------------------------------
rmdir /s /q target\java-runtime 2>nul
rmdir /s /q target\installer 2>nul

mkdir target\installer\input\libs
copy target\libs\* target\installer\input\libs\
copy target\%MAIN_JAR% target\installer\input\libs\
copy installer\ugs.svg target\installer\input\libs\

:: ----------- REQUIRED MODULES -------------------------------------------
echo Detecting required modules...
"%JAVA_HOME%\bin\jdeps" -q --multi-release %JAVA_VERSION% --ignore-missing-deps --print-module-deps --class-path "target\installer\input\libs\*" target\classes\com\willwinder\universalgcodesender\fx\Main.class > temp.txt || exit /b 1

set /p detected_modules=<temp.txt
del temp.txt

:: ----------- EXTRA MODULES ----------------------------------------------
set extra_modules=,jdk.crypto.ec,jdk.localedata,jdk.dynalink,jdk.zipfs
echo Using modules: %detected_modules%%extra_modules%

:: ----------- RUNTIME IMAGE ----------------------------------------------
echo Creating Java runtime image...
"%JAVA_HOME%\bin\jlink" ^
  --strip-native-commands ^
  --no-header-files ^
  --no-man-pages ^
  --strip-debug ^
  --add-modules "%detected_modules%%extra_modules%" ^
  --include-locales=en,de ^
  --output target\java-runtime || exit /b 1

:: ----------- PACKAGING --------------------------------------------------
echo Packaging application...

for %%s in ("msi" "exe") do call "%JAVA_HOME%\bin\jpackage" ^
  --type %%s ^
  --dest target\installer ^
  --input target\installer\input\libs ^
  --name "Universal G-code Sender" ^
  --main-class com.willwinder.universalgcodesender.fx.Launcher ^
  --main-jar %MAIN_JAR% ^
  --resource-dir installer ^
  --java-options "--enable-native-access=ALL-UNNAMED -XX:MaxRAMPercentage=85.0 -Dprism.forceGPU=true -Djavafx.preloader=com.willwinder.universalgcodesender.fx.Preloader" ^
  --runtime-image target\java-runtime ^
  --icon installer\ugs.ico ^
  --app-version %APP_VERSION% ^
  --win-shortcut ^
  --win-menu ^
  --vendor "Universal G-code Sender" ^
  --copyright "Joacim Breiler" ^
  --license-file ..\COPYING ^
  --about-url https://universalgcodesender.com/ || exit /b 1

move "target\installer\Universal G-code Sender*.exe" "target\installer\ugs-%APP_VERSION%-x64.exe" || exit /b 1
move "target\installer\Universal G-code Sender*.msi" "target\installer\ugs-%APP_VERSION%-x64.msi" || exit /b 1
echo Done.
