@echo off
setlocal
cd /d "%~dp0"
if not defined ANDROID_HOME set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
if exist "%ProgramFiles%\Android\Android Studio\jbr\bin\java.exe" set "JAVA_HOME=%ProgramFiles%\Android\Android Studio\jbr"
set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"
if not exist "%ADB%" echo Android SDK not found. Install Android Studio and open it once. & goto end

if exist gradle-8.7\bin\gradle.bat goto build
echo Downloading Gradle (first run only)...
curl -L -f -o gradle.zip https://services.gradle.org/distributions/gradle-8.7-bin.zip || goto fail
tar -xf gradle.zip || goto fail

:build
echo Building app...
call gradle-8.7\bin\gradle.bat assembleDebug || goto fail

echo Installing...
"%ADB%" install -r app\build\outputs\apk\debug\app-debug.apk || goto fail
"%ADB%" shell pm grant com.eyeawake android.permission.CAMERA || goto fail
"%ADB%" shell pm grant com.eyeawake android.permission.POST_NOTIFICATIONS 2>nul
"%ADB%" shell am start -n com.eyeawake/.StartActivity || goto fail
echo DONE. EyeAwake is running.
goto end

:fail
echo FAILED. Copy the error shown above.
:end
pause
