# Using Voice Tasker with a locked phone, and in the car

**The problem.** If the screen is locked, Android does not let an assistant such as Gemini open an
ordinary app. "Hey Google, open Voice Tasker" ("OK Google" works too) makes it ask you to unlock first. Opening the Plex link in
Plexamp also needs an unlocked phone.

**The fix.** Google's **Extend Unlock** (called Smart Lock on older Android) keeps the phone unlocked in
situations you choose, such as when it is connected to your car's Bluetooth. You still unlock it yourself
once with your PIN, pattern or password; Extend Unlock then keeps it unlocked for up to 4 hours at a time
while the situation lasts. An unlock icon shows on the lock screen when it is active.

These steps are Google's for Pixel phones. Names can differ slightly on other phones or Android versions.

## Keep it unlocked while connected to your car

1. Pair your phone with the car's Bluetooth the usual way, and turn Bluetooth on.
2. Open **Settings > Security & privacy > More security & privacy > Extend Unlock**. (If you do not find
   "Security & privacy", look under "Security and location".) Enter your PIN, pattern or password.
3. Tap **Trusted devices**, then **Add trusted device**, and tap your car in the list.
4. Unlock the phone once. While it is connected to the car it now stays unlocked, so
   "Hey Google, open Voice Tasker" works without an unlock prompt.

To remove the car later: Extend Unlock > Trusted devices, tap the car, tap **Remove**.

## Use the steering wheel button

In some cars, holding the voice button on the steering wheel for 2 to 3 seconds starts the phone's assistant over Bluetooth, also
without Android Auto (it works in a 2018 BMW 230i with a Pixel 10). Then say "open Voice Tasker", without "Hey Google". In other
cars the button only starts the car's own voice control. Voice Tasker itself still listens through the phone's microphone.

## If Gemini searches the web instead of opening the app

Gemini can mishear the name ("voice caster", "voice task") and open a web page or say the app is not on your device. You can tell it not to. In the Gemini app, open **Settings > Personal
intelligence > Instructions for Gemini** (names can change) and add:

```
When I ask you to open an app, only open an app installed on my Android device. If no installed app matches, tell me it is not
installed. Never search the web or open a browser instead. "Voice Tasker" is an app on my phone; if you hear "voice caster",
"voice task" or something similar, open Voice Tasker.
```

This applies to every app you ask Gemini to open, not only this one.

## Other choices in the Extend Unlock menu

- **Trusted places:** keeps the phone unlocked at home or another place you choose (Extend Unlock >
  Trusted places). It works best with Wi-Fi, and the area can reach about 100 meters beyond the spot.
- **On-body detection:** keeps the phone unlocked while it is carried or on you.
- To lock the phone immediately at any time, press **Power and Volume up** together and tap **Lockdown**.

## Hearing aids and other devices that are always with you

Google advises against adding devices that are always with your phone, such as Bluetooth keyboards or
cases. Hearing aids are in the same category: they connect all day, so adding them as a trusted device
would keep your phone unlocked for most of the day, wherever you are, which largely defeats the lock. I
recommend adding only the car (which is connected only when you drive) and, if you like, your home as a
trusted place. Your hearing aids can stay connected for audio as usual; they just are not a trusted device.

## Security notes

- Someone could keep your phone unlocked by imitating your trusted Bluetooth device, and if the phone is taken
  while it is near the trusted device, that person could use it. Use only devices you control.
- Bluetooth reaches many meters, so the phone can stay unlocked a little way from the car.
- Location signals can be copied or manipulated, so trusted places are a convenience, not strong security.

## If it still asks you to unlock

- Check that the lock screen shows the unlock icon (Extend Unlock is active). After 4 hours, or after a
  restart, you must unlock manually once.
- Some phones hide "Trusted devices" in the Extend Unlock menu. If yours does, use a trusted place or
  on-body detection, or unlock manually.
- Check Gemini's own settings for lock-screen behavior. I could not test this on your exact phone, so
  settings and wording may differ.

Google's instructions: <https://support.google.com/pixelphone/answer/6093922>
