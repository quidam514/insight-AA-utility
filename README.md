# Insight AA Utility 1.0.0

Put an ordinary Android app on the car screen while the car is parked or moving.

Insight AA Utility takes an APK or an XAPK and prepares a single APK that Android Auto can offer as a parked game. The app's own screen stays available while the car is parked. You can save that APK, or install it on the phone directly from the Insight AA Utility app.

An XAPK with one base APK and its matching splits comes back as one normal APK. The split set can be stored directly in the XAPK or inside one nested `.apks` archive. Use a device-specific export if an archive contains multiple variants.

When you install from a session, Insight AA Utility attempts to restore any bundled expansion and app data files after Android confirms installation. Those files are separate from the APK, and your phone may restrict access to their folders.

Parked games need a phone on Android 15 or newer. The build adds `.InsightAA_Patched` to the package name and APK filename. If the source app is already installed, Insight AA Utility asks you to uninstall it before building.

## What you can do

- Start from an `.apk` or an `.xapk`.
- Prepare it as a parked game, available while the car is parked.
- Save the finished APK, or install it on the phone and wait until the package is actually there.
- Run more than one preparation at a time. Each one keeps its own files until you download the result, or until an abandoned session expires after an hour.

## Use the Android app

Install Insight AA Utility on the phone. The app itself runs on Android 8.0 or newer. The parked game you prepare still needs Android 15 or newer on the phone that will show it in the car.

1. Press **Choose an APK or XAPK** and select the file. The chooser lists every file so an `.xapk` can be selected.
2. Press **Create Android Auto package**. In Package Options, select **Parked game** or **Navigation** (Shizuku or root) and set controller support if needed.
3. Press **Create package**. The **Sessions** tab shows build progress and results.
4. Press **Save** to keep the APK, or **Install** to install it on this phone.

Each finished APK is also copied automatically to `Download/Insight AA Utility APK` on the phone. Android 10 and newer need no extra permission for this folder. On Android 8 and 9, allow storage access when the app asks. The copy stays in Downloads after the session expires or is discarded.

If Android asks for permission to install unknown apps, allow it for Insight AA Utility and press Install again. Complete the system installer. The card stays on **Installing** until the package is on the phone, or until it reports that the app was not installed. You can still save the APK if you cancel the installer.

### Phone status screen

Tap the phone icon in the upper-right toolbar to open **This phone**. It shows the model, Android release and API level, the access mode (Root, Shizuku, or Standard), the Android Auto version, storage free and total, and the battery level with charging state.

**Refresh** reads the values again. **Open Android Auto** and **Android Auto info** are enabled only when Android Auto is installed. **Installed apps** opens the same app list used by the converter. Values the phone does not report are labeled **Not available**; the screen does not estimate them.

## Build the Android app

Build this on Windows with JDK 17 and the Android SDK. The project uses Gradle 8.11.1 through the wrapper in `android`.

1. Install JDK 17. `android/gradle.properties` points Gradle at `C:\Program Files\Java\jdk-17`. If your JDK lives somewhere else, change `org.gradle.java.home` to that folder.
2. Install the Android SDK with platform 36 and build-tools. Android Studio can do this, or use an existing SDK.
3. Create `android/local.properties` if it is not there. Point it at the SDK. Escape backslashes:

```properties
sdk.dir=C:\\Users\\YourName\\AppData\\Local\\Android\\Sdk
```

4. The release build is signed with `android/release.keystore`. That file is not part of the git checkout. Create it once from the `android` folder with the JDK `keytool`:

```powershell
& "C:\Program Files\Java\jdk-17\bin\keytool.exe" -genkeypair -keystore release.keystore -alias insightaautility -keyalg RSA -keysize 2048 -validity 10000 -storepass insightaautility -keypass insightaautility -dname "CN=Insight AA Utility, OU=Local, O=Local, C=US"
```

The keystore uses the `insightaautility` alias and certificate name.

5. Build the release APK:

```powershell
cd android
.\gradlew.bat :app:assembleRelease
```

The APK is written to the following path. Run `build.bat` to build and copy it to the root `build` folder.

`android/app/build/outputs/apk/release/InsightAAUtility-1.0.0.apk`

This is the only build. It includes both parked-game and navigation profiles; navigation needs Shizuku or root on the phone.

Copy that file to the phone and install it. If a previous build was signed with a different key, uninstall that copy first. A debug build and this release build do not replace each other.

## Notice

Insight AA Utility is an independent project. It is not affiliated with, endorsed by, or sponsored by Google LLC. Android, Android Auto, and Google Play are trademarks of Google LLC.
