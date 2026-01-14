@echo off
REM Motor SDK Release Build Script for Windows
REM This script builds the release AAR files for Sender SDK and Receiver SDK

setlocal enabledelayedexpansion

echo =========================================
echo Motor SDK Release Build Script
echo Version: 1.0.0
echo Date: %date%
echo =========================================
echo.

REM Configuration
set VERSION=1.0.0
set OUTPUT_DIR=release
set SENDER_SDK_MODULE=sender-sdk
set RECEIVER_SDK_MODULE=receiver-sdk
set DEMO_APP_MODULE=demo-app

REM Create output directory
echo Creating output directory...
if not exist "%OUTPUT_DIR%" mkdir "%OUTPUT_DIR%"
echo [OK] Output directory created: %OUTPUT_DIR%
echo.

REM Clean previous builds
echo Cleaning previous builds...
call gradlew.bat clean
if errorlevel 1 (
    echo [ERROR] Clean failed
    exit /b 1
)
echo [OK] Clean completed
echo.

REM Build Sender SDK
echo Building Sender SDK...
call gradlew.bat :%SENDER_SDK_MODULE%:assembleRelease
if errorlevel 1 (
    echo [ERROR] Sender SDK build failed
    exit /b 1
)
echo [OK] Sender SDK build successful

REM Copy Sender SDK AAR
set SENDER_AAR_SRC=%SENDER_SDK_MODULE%\build\outputs\aar\%SENDER_SDK_MODULE%-release.aar
set SENDER_AAR_DEST=%OUTPUT_DIR%\sender-sdk-%VERSION%.aar

if exist "%SENDER_AAR_SRC%" (
    copy "%SENDER_AAR_SRC%" "%SENDER_AAR_DEST%" >nul
    echo [OK] Sender SDK AAR copied to: %SENDER_AAR_DEST%
    
    REM Get file size
    for %%A in ("%SENDER_AAR_DEST%") do set SIZE=%%~zA
    echo   Size: !SIZE! bytes
) else (
    echo [ERROR] Sender SDK AAR not found
    exit /b 1
)
echo.

REM Build Receiver SDK
echo Building Receiver SDK...
call gradlew.bat :%RECEIVER_SDK_MODULE%:assembleRelease
if errorlevel 1 (
    echo [ERROR] Receiver SDK build failed
    exit /b 1
)
echo [OK] Receiver SDK build successful

REM Copy Receiver SDK AAR
set RECEIVER_AAR_SRC=%RECEIVER_SDK_MODULE%\build\outputs\aar\%RECEIVER_SDK_MODULE%-release.aar
set RECEIVER_AAR_DEST=%OUTPUT_DIR%\receiver-sdk-%VERSION%.aar

if exist "%RECEIVER_AAR_SRC%" (
    copy "%RECEIVER_AAR_SRC%" "%RECEIVER_AAR_DEST%" >nul
    echo [OK] Receiver SDK AAR copied to: %RECEIVER_AAR_DEST%
    
    REM Get file size
    for %%A in ("%RECEIVER_AAR_DEST%") do set SIZE=%%~zA
    echo   Size: !SIZE! bytes
) else (
    echo [ERROR] Receiver SDK AAR not found
    exit /b 1
)
echo.

REM Build Demo App
echo Building Demo App...
call gradlew.bat :%DEMO_APP_MODULE%:assembleDebug
if errorlevel 1 (
    echo [ERROR] Demo App build failed
    exit /b 1
)
echo [OK] Demo App build successful

REM Copy Demo App APK
set DEMO_APK_SRC=%DEMO_APP_MODULE%\build\outputs\apk\debug\%DEMO_APP_MODULE%-debug.apk
set DEMO_APK_DEST=%OUTPUT_DIR%\demo-app-%VERSION%.apk

if exist "%DEMO_APK_SRC%" (
    copy "%DEMO_APK_SRC%" "%DEMO_APK_DEST%" >nul
    echo [OK] Demo App APK copied to: %DEMO_APK_DEST%
    
    REM Get file size
    for %%A in ("%DEMO_APK_DEST%") do set SIZE=%%~zA
    echo   Size: !SIZE! bytes
) else (
    echo [ERROR] Demo App APK not found
    exit /b 1
)
echo.

REM Copy documentation
echo Copying documentation...
if not exist "%OUTPUT_DIR%\docs" mkdir "%OUTPUT_DIR%\docs"
copy sender-sdk\README.md "%OUTPUT_DIR%\docs\SENDER_SDK_README.md" >nul
copy receiver-sdk\README.md "%OUTPUT_DIR%\docs\RECEIVER_SDK_README.md" >nul
copy docs\API_REFERENCE.md "%OUTPUT_DIR%\docs\" >nul
copy docs\FAQ.md "%OUTPUT_DIR%\docs\" >nul
copy demo-app\INTEGRATION_GUIDE.md "%OUTPUT_DIR%\docs\" >nul
copy RELEASE_NOTES.md "%OUTPUT_DIR%\" >nul
echo [OK] Documentation copied
echo.

REM Copy example code
echo Copying example code...
if not exist "%OUTPUT_DIR%\examples" mkdir "%OUTPUT_DIR%\examples"
xcopy /E /I /Q demo-app\src\main\java "%OUTPUT_DIR%\examples\java" >nul
xcopy /E /I /Q demo-app\src\main\res "%OUTPUT_DIR%\examples\res" >nul
copy demo-app\src\main\AndroidManifest.xml "%OUTPUT_DIR%\examples\" >nul
echo [OK] Example code copied
echo.

REM Generate release summary
echo Generating release summary...
(
echo Motor SDK Release Summary
echo =========================
echo.
echo Version: %VERSION%
echo Date: %date%
echo Time: %time%
echo.
echo Files:
echo ------
echo 1. sender-sdk-%VERSION%.aar
echo    - Sender SDK library for Android phones
echo.
echo 2. receiver-sdk-%VERSION%.aar
echo    - Receiver SDK library for motorcycle instruments
echo.
echo 3. demo-app-%VERSION%.apk
echo    - Demo application showcasing SDK features
echo.
echo Documentation:
echo --------------
echo - SENDER_SDK_README.md: Sender SDK integration guide
echo - RECEIVER_SDK_README.md: Receiver SDK integration guide
echo - API_REFERENCE.md: Complete API reference
echo - FAQ.md: Frequently asked questions
echo - INTEGRATION_GUIDE.md: Integration guide with examples
echo - RELEASE_NOTES.md: Release notes and changelog
echo.
echo Examples:
echo ---------
echo - Complete Demo App source code
echo - Integration examples
echo - UI layouts and resources
echo.
echo Installation:
echo -------------
echo 1. Copy sender-sdk-%VERSION%.aar to your project's libs folder
echo 2. Add dependency in build.gradle.kts:
echo    implementation^(files^("libs/sender-sdk-%VERSION%.aar"^)^)
echo 3. Follow the integration guide in docs/
echo.
echo Support:
echo --------
echo - Documentation: See docs/ folder
echo - Issues: Submit to project repository
echo.
) > "%OUTPUT_DIR%\RELEASE_SUMMARY.txt"

echo [OK] Release summary generated
echo.

REM Print summary
echo =========================================
echo Build completed successfully!
echo =========================================
echo.
echo Release files:
echo   - %OUTPUT_DIR%\sender-sdk-%VERSION%.aar
echo   - %OUTPUT_DIR%\receiver-sdk-%VERSION%.aar
echo   - %OUTPUT_DIR%\demo-app-%VERSION%.apk
echo.
echo Documentation:
echo   - %OUTPUT_DIR%\docs\
echo.
echo Examples:
echo   - %OUTPUT_DIR%\examples\
echo.
echo Release summary:
echo   - %OUTPUT_DIR%\RELEASE_SUMMARY.txt
echo.
echo All files are ready for distribution!
echo.

endlocal
