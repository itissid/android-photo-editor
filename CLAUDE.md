# Android Photo Editor

## Device Configuration
- Primary test device: Pixel 7 Pro (device ID: `29071FDH300966`)
- Always use `-s 29071FDH300966` flag with adb commands
- If device is not available, ask user to connect it before proceeding

## Build Commands
- Build debug APK: `./gradlew assembleDebug`
- Install on device: `adb -s 29071FDH300966 install -r app/build/outputs/apk/debug/app-debug.apk`
- Launch app: `adb -s 29071FDH300966 shell am start -n com.example.photoeditor/.MainActivity`
