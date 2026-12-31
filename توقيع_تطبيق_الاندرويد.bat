@echo off
chcp 65001 > nul
setlocal
title توقيع وتثبيت حزمة تطبيق سبح بخشوع (الإصدار 4.9 - كود 33)

set "KEYSTORE_PATH=C:\sabh\last_key.jks"
set "AAB_SOURCE=E:\quran.master\app\build\outputs\bundle\release\app-release.aab"
set "APK_SOURCE=E:\quran.master\app\build\outputs\apk\release\app-release-unsigned.apk"
set "AAB_SIGNED_OUT=E:\quran.master\app\release\app-release.aab"
set "APK_ALIGNED_TMP=E:\quran.master\app\release\app-release-aligned.apk"
set "APK_SIGNED_OUT=E:\quran.master\app\release\app-release.apk"
set "AAB_DESKTOP_OUT=%USERPROFILE%\OneDrive\Desktop\Sabbeh_Android_v4.9_code33_Signed.aab"
set "APK_DESKTOP_OUT=%USERPROFILE%\OneDrive\Desktop\Sabbeh_Android_v4.9_code33_Signed.apk"
set "ANDROID_SDK=C:\Users\vcol4\AppData\Local\Android\Sdk"
set "BUILD_TOOLS=%ANDROID_SDK%\build-tools\36.0.0"

echo ============================================================================
echo   توقيع حزمة الأندرويد الرسمية (v4.9 - versionCode 33) وتحديث الهاتف
echo   المفتاح المستخدم: %KEYSTORE_PATH%
echo ============================================================================
echo.

if not exist "%KEYSTORE_PATH%" (
    echo [خطأ] لم يتم العثور على ملف المفتاح في: %KEYSTORE_PATH%
    pause
    exit /b 1
)

if not exist "%AAB_SOURCE%" (
    echo [تنبيه] جارٍ بناء حزمة الإصدار 33 أولاً...
    cd /d "E:\quran.master"
    call gradlew.bat bundleRelease assembleRelease -x lintVitalRelease
)

:: البحث عن أداة jarsigner و keytool
set "JARSIGNER_EXE=jarsigner"
set "KEYTOOL_EXE=keytool"
for %%D in (
    "C:\Users\vcol4\AppData\Local\Programs\Eclipse Adoptium\jdk-25.0.4.101-hotspot\bin"
    "C:\Program Files\Android\Android Studio\jbr\bin"
) do (
    if exist "%%~D\jarsigner.exe" (
        set "JARSIGNER_EXE=%%~D\jarsigner.exe"
        set "KEYTOOL_EXE=%%~D\keytool.exe"
    )
)

echo.
set /p "KS_PASS=أدخل كلمة مرور المفتاح (Keystore Password) ثم اضغط Enter: "
echo.

:: استخراج اسم الـ Alias تلقائياً من ملف المفتاح
set "KEY_ALIAS=key0"
for /f "tokens=1 delims=," %%A in ('"%KEYTOOL_EXE%" -list -keystore "%KEYSTORE_PATH%" -storepass "%KS_PASS%" ^| findstr /i "PrivateKeyEntry"') do (
    set "KEY_ALIAS=%%A"
)

echo جارٍ توقيع حزمة Google Play (AAB) باستخدام الـ Alias: [%KEY_ALIAS%] ...
if not exist "E:\quran.master\app\release" mkdir "E:\quran.master\app\release"
copy /Y "%AAB_SOURCE%" "%AAB_SIGNED_OUT%" > nul

"%JARSIGNER_EXE%" -verbose -sigalg SHA256withRSA -digestalg SHA-256 -keystore "%KEYSTORE_PATH%" -storepass "%KS_PASS%" -keypass "%KS_PASS%" "%AAB_SIGNED_OUT%" "%KEY_ALIAS%"

if %ERRORLEVEL% neq 0 (
    echo.
    echo [خطأ] فشل توقيع الحزمة. تأكد من صحة كلمة المرور المدخلة.
    pause
    exit /b 1
)

copy /Y "%AAB_SIGNED_OUT%" "%AAB_DESKTOP_OUT%" > nul

if exist "%APK_SOURCE%" (
    echo.
    echo جارٍ محاذاة وتوقيع ملف APK الرسمي للهاتف و Android TV ...
    if exist "%APK_ALIGNED_TMP%" del /F /Q "%APK_ALIGNED_TMP%"
    if exist "%BUILD_TOOLS%\zipalign.exe" (
        "%BUILD_TOOLS%\zipalign.exe" -f -p 4 "%APK_SOURCE%" "%APK_ALIGNED_TMP%"
    ) else (
        copy /Y "%APK_SOURCE%" "%APK_ALIGNED_TMP%" > nul
    )

    if exist "%BUILD_TOOLS%\apksigner.bat" (
        call "%BUILD_TOOLS%\apksigner.bat" sign --ks "%KEYSTORE_PATH%" --ks-key-alias "%KEY_ALIAS%" --ks-pass "pass:%KS_PASS%" --key-pass "pass:%KS_PASS%" --out "%APK_SIGNED_OUT%" "%APK_ALIGNED_TMP%"
    ) else (
        copy /Y "%APK_ALIGNED_TMP%" "%APK_SIGNED_OUT%" > nul
        "%JARSIGNER_EXE%" -sigalg SHA256withRSA -digestalg SHA-256 -keystore "%KEYSTORE_PATH%" -storepass "%KS_PASS%" -keypass "%KS_PASS%" "%APK_SIGNED_OUT%" "%KEY_ALIAS%"
    )
    if exist "%APK_ALIGNED_TMP%" del /F /Q "%APK_ALIGNED_TMP%"

    if exist "%APK_SIGNED_OUT%" (
        copy /Y "%APK_SIGNED_OUT%" "%APK_DESKTOP_OUT%" > nul
        echo.
        echo جارٍ تثبيت / تحديث التطبيق على الهاتف المتصل...
        adb install -r "%APK_SIGNED_OUT%"
    )
)

echo.
echo ============================================================================
echo   [تم بنجاح!] تم تجهيز وتوقيع الإصدار (v4.9 - versionCode 33)!
echo   1. حزمة Google Play (AAB): %AAB_DESKTOP_OUT%
echo   2. ملف التثبيت للهاتف و Android TV (APK): %APK_DESKTOP_OUT%
echo ============================================================================
echo.
pause
endlocal
