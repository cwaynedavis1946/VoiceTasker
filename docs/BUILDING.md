# Building the app from source

You only need this if you want the optional token, want to change the code, or prefer not to
install a downloaded APK.

## Build and install

1. Install [Android Studio](https://developer.android.com/studio).
2. **File > Open** and choose this repository's folder. Let Gradle sync (first time takes a few
   minutes and downloads components).
3. On the phone: Settings > About phone > tap **Build number** 7 times, then Settings >
   System > Developer options > turn on **USB debugging**.
4. Connect the phone by USB and accept the prompt. Pick the phone in the device menu at the top
   of Android Studio and press the green **Run** button.

Or make an APK file: **Build > Build APK(s)**. Studio shows the output folder
(`app/build/outputs/apk/debug/app-debug.apk`). Copy it to the phone and open it.

If the Project pane hides files such as `README.md` or `LICENSE`, switch it from **Android** to
**Project** view.

## Gradle wrapper files (only for building without Android Studio)

`gradlew`, `gradlew.bat` and `gradle/wrapper/gradle-wrapper.jar` let someone run
`./gradlew assembleDebug` in a terminal. Android Studio users do not need them. Syncing does not
create them. To add them, either:

- create any new project with Android Studio's **New Project** wizard and copy those three files
  (plus `gradle-wrapper.properties`, which this repository already has) into this project; or
- with Gradle installed, run `gradle wrapper --gradle-version 8.7` in the project folder.

## Optional token

The token makes Tasker reject fake commands from other apps.

1. Open `local.properties` (in the project root; Android Studio created it) and add one line:

   ```
   voicetasker.token=a-long-random-string
   ```

2. Rebuild and reinstall. The app now sends the token with every command.
3. In Tasker, add the **Stop** check at the top of the task (see [TASKER.md](TASKER.md)) using
   the same string.

The token is compiled into the APK, so it only stops casual spoofing; anyone with your APK file
can read it. Do not publish an APK built with your own token.

## Settings you may need to change

- **Package name:** `io.github.cwaynedavis.voicetasker` (in `app/build.gradle.kts`, the source
  folder, and the Tasker profile action). If you fork the project, use your own and update all three.
- **Tasker package:** `net.dinglisch.android.taskerm` in `MainActivity.kt` and in the
  `<queries>` block of `AndroidManifest.xml`. Change both if your Tasker uses a different name.
- **App name and icon:** `app/src/main/res/values/strings.xml`; the icon is a stock Android
  microphone and can be replaced in the manifest.

## Releasing an APK

Build **without** a token line in `local.properties`. Debug-signed APKs install fine for
sideloading; for a properly signed release use **Build > Generate Signed App Bundle / APK**
and keep the keystore file (`*.jks`) private and backed up.
