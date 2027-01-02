<img src="docs/icon.svg" width="96" alt="">

# Automaton

Automaton runs routines on your Android phone: when something happens, it does what you chose. Make a routine from a list of actions, write it in JavaScript, or install one that someone else made.

**[Download the latest APK](https://github.com/Gowtham2003/automaton/releases/latest)** (Android 10 or newer)

<p>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="24%" alt="The list of routines, below a line showing today's runs">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="24%" alt="Editing a routine's actions">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="24%" alt="Plugins to install">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" width="24%" alt="Trying a script in the Playground">
</p>

## What it can do

- **Start routines by themselves:** at a time of day, at sunrise or sunset, repeatedly, when a calendar event starts or ends, when the phone starts, or when the network, Wi-Fi, battery, charger, VPN, headphones, a USB or a Bluetooth device changes. An NFC tag, a text message or another app's notification can start one too.
- **Start them yourself:** from the app, a Quick Settings tile, a home screen widget, the app icon, or by sharing text to Automaton.
- **Only when it makes sense:** add conditions such as the time, the day, the battery level, the Wi-Fi network, being online, or whether a calendar event is happening.
- **Without code:** show a notification, ring an alarm, speak, ask you first, silence the phone, set a volume or the screen's brightness, control media, turn on the torch, open an app or link, run another routine, and more.
- **With code:** scripts can also make web requests, remember things between runs and show text on a widget.
- **See what happened:** every run is listed with its result, its output and how long it took.

Automaton needs Android 10 or newer. Scripts, including those made from actions, run in the JavaScript sandbox of Android System WebView, so keep that up to date.

Automaton is tested on an emulator and used every day on my own phones.

## Scripts

A script is JavaScript with a few extra functions, all under `atm`. This one tells you when a website is down:

```js
try {
    await atm.http.get('https://example.com');
} catch (e) {
    atm.notify.show('Website down', { text: e.message });
}
```

[The script API](docs/script-api.md) describes every function. The app lists them under **Help** in the Playground, where you can also try scripts and start from examples. A routine made from actions can include some JavaScript too: [Writing JavaScript for a routine](docs/scripts.md) explains how it can stop the routine or skip only a part.

## Plugins

A plugin is a routine packed in one `.automaton` file. You see what it is allowed to do, and its script, before you install it. It can't do anything else. The official ones are in [`plugins/`](plugins), and [the package format](docs/automation-format.md) explains how to make your own.

## Privacy

Automaton has no accounts, ads or analytics. It connects to the internet only when a routine does or when you open a plugin from a link. It asks for a permission when one of your routines needs it: text messages are only received for routines that start from them, and a plugin you let read them gets the whole text, one-time codes included, and can send it on if it may use the internet or open links. Your calendar is only read or added to by routines that use it, and new events sync to whichever account the calendar belongs to, and location, for example, is only used to recognise a Wi-Fi network by its name, or once when you tap to set where sunrise and sunset are calculated.

## Building

You need the Android SDK and a JDK.

```bash
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest    # unit tests
```

## Licence

Copyright © 2026 Gowtham2003

Automaton is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version. It comes without any warranty. See [LICENSE](LICENSE).

The font Bricolage Grotesque has its own licence, the [SIL Open Font License](app/src/main/assets/licenses/BricolageGrotesque-OFL.txt).

Scripts get `URL`, `URLSearchParams`, `atob` and `btoa` from [core-js](https://github.com/zloirock/core-js), under the [MIT License](app/src/main/assets/licenses/core-js-MIT.txt).

Plugins made of several files are joined with [Acorn](https://github.com/acornjs/acorn), under the [MIT License](app/src/main/assets/licenses/acorn-MIT.txt).
