# Building the app from source

You only need this if you want the optional token, want to change the code, or prefer not to
install a downloaded APK.

## Build and install

1. Install Android Studio (https://developer.android.com/studio).
2. **File > Open** and choose this repository's folder. Let Gradle sync (first time takes a few
   minutes and downloads components).
3. Prepare the phone, once. Open Settings > About phone and tap **Build number** 7 times; this turns on Developer options. Then in
   Settings > System > Developer options turn on **USB debugging**.
4. Connect the phone to the PC with a USB cable that carries data (some only charge), and unlock it. When the phone asks "Allow USB
   debugging?", tick **Always allow from this computer** and tap **Allow**.
5. In Android Studio, pick your phone in the device list at the top, next to the green **Run** button. If it is not there, unplug the
   cable, plug it in again and check the phone for the question in step 4.
6. Press **Run** and leave the phone connected until the app opens on it. The first build can take a few minutes.
7. Allow the microphone when the app asks, then enter your settings (Part 3 of INSTALL.md).

**Updating:** press **Run** again. It installs over the old version and keeps your settings. Do not uninstall first, because that erases
the PC address and voice key.

**"Android Gradle plugin has an upgrade available":** only a suggestion. The project builds without it, so you can close the message.

If the Project pane hides files such as `README.md` or `LICENSE`, switch it from **Android** to
**Project** view.

## Gradle wrapper files (only for building without Android Studio)

`gradlew`, `gradlew.bat` and the `gradle/` folder are the Gradle wrapper: they fetch the right version of Gradle, the build tool.
They are included, so with the Android SDK installed you can run `gradlew.bat assembleDebug` in a terminal. Android Studio users
can ignore them. (`.gradle/`, `.idea/` and `build/` are working folders that Android Studio creates on your PC; git ignores them.)

## Optional token

The token makes Tasker reject fake commands from other apps.

1. Open `local.properties` (in the project root; Android Studio created it) and add one line:

   ```
   voicetasker.token=a-long-random-string
   ```

2. Rebuild and reinstall. The app now sends the token with every command.
3. In Tasker, add the **Stop** check at the top of the task (see TASKER.md) using
   the same string.

The token is compiled into the APK, so it only stops casual spoofing; anyone with your APK file
can read it. Do not publish an APK built with your own token.

The first time the app runs it asks for the microphone permission. If you declined, enable it in
Settings > Apps > Voice Tasker > Permissions.

## Settings you may need to change

- **Package name:** `io.github.cwaynedavis.voicetasker` (in `app/build.gradle.kts`, the source
  folder, and the Tasker profile action). If you fork the project, use your own and update all three.
- **Tasker package:** `net.dinglisch.android.taskerm` in `MainActivity.kt` and in the
  `<queries>` block of `AndroidManifest.xml`. Change both if your Tasker uses a different name.
- **App name and icon:** `app/src/main/res/values/strings.xml`; the icon is a stock Android
  microphone and can be replaced in the manifest.

## Making an APK file to install without a cable

Use this to install on another phone, or to give the app to someone else.

1. **Build > Build APK(s)**. Studio shows the output folder (`app/build/outputs/apk/debug/`).
2. Copy `app-debug.apk` to the phone and open it. Android asks you to allow installs from the app you opened it with.

If it is for someone else, build it **without** a token line in `local.properties`. An APK made this way is signed with a test key, which is
fine for installing by hand. To sign it with a key of your own, use **Build > Generate Signed App Bundle / APK** and keep the
keystore file (`*.jks`) private and backed up.
