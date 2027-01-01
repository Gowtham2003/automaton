# Roadmap

## Not tested yet

Unit tests cover the decisions behind most of these, but nobody has seen them work on a phone. Remove a line once it has been checked.

- Triggers other than repeat after hours with the screen off. A repeat trigger ran all night on Android 13 (MIUI 14) without missing a run, usually 4 minutes late.
- "Exactly on time" for a daily time, on a phone that has been idle for hours. It ran to the second on Android 13 (MIUI 14) over one morning.
- Alarms that MIUI delivers early or holds back, which made a daily time run twice or not at all. The fix works on an Android 17 emulator with such alarms imitated.
- Wi-Fi: the "any network" option, and moving directly from one network to another.
- Wi-Fi names on Android 10 and 11, which are read in a different way (`WifiManager.connectionInfo`).
- Refusing a permission: battery, notifications or location.
- Charger: plugging in a real cable. Only a simulated battery state was used.
- Headphones: both a cable and Bluetooth. One real pair works on Android 13 (MIUI 14).
- Bluetooth: Android 10 and 11, which need no permission, and MIUI. Real earbuds chosen from the paired devices work on Android 17 (Samsung).
- NFC: a card with random IDs, a tag that already holds a link, NFC turned off, a card that another app also reads (Android may ask which to open), and Automaton being refused tags in Android's own NFC settings (Android 15+). Scanning a card and tapping it works on a Samsung with Android 17.
- Notification trigger: real messaging apps, such as WhatsApp (several messages in one chat, and replying from the notification), MIUI, and Android versions before 11. When Automaton is installed from a downloaded file, Android 13+ may refuse notification access until "Allow restricted settings" is chosen in its app info. On an Android 17 emulator, notifications posted from the command line ran the right routines, also after Automaton was killed.
- Quick Settings tiles: a tap while the phone is locked, and a tap after Automaton was stopped on a phone where it isn't exempt from battery optimisation. The rest works on Android 13 (MIUI 14), which doesn't show the subtitle ("Off", "Last run failed").
- The one-routine widgets (2x1 and 1x1): a failed run, making the 2x1 wider, a long name, and one whose routine was turned off or deleted. Adding and running them works on Android 13 (MIUI 14).
- The list widget: resizing, a restart of the phone, and a tap after Automaton was stopped on a phone where it isn't exempt from battery optimisation. The rest works on Android 13 (MIUI 14).
- "Share to Automaton": the sheet in light theme, and refusing text that is too long. The rest works on Android 13 (MIUI 14).
- `atm.alarm.ring()`, `atm.apps.openUrl()`, `atm.apps.open()`, `atm.clipboard.copy()`, `atm.sound.setVolume()`, `atm.device.setTorch()`, `atm.speech.say()` and `atm.widget.set()` on a real phone. They work on an Android 17 emulator. On Xiaomi, check opening apps from the background, which MIUI has its own permission for.
- `atm.alarm.ring()`: vibration, and stopping it from a locked screen.
- `atm.display.setWallpaper()` on a real phone, particularly the lock screen on MIUI, which older versions are reported to leave unchanged without an error. It works on an emulator.
- `atm.sound.setMode()` and `atm.sound.setDoNotDisturb()` on a real phone, particularly MIUI, which has its own silent mode. They work on an Android 17 emulator.
- `atm.sound.setVolume()` while Do Not Disturb is on.
- Phone start trigger on a real phone, particularly MIUI, which may need its "Autostart" permission for Automaton. It works on an Android 17 emulator, where Quiet nights also caught up with a time missed while the phone was off.
- The plugins Quiet nights, Urgent message alarm, Website check, Exchange rate, Quiet at work and Morning briefing on a real phone, the alarms of Battery alert, and Quiet at work with a chosen network. Their scripts work on an Android 17 emulator.
- The plugins Reminder that insists, Clean link, Tally, Send to my server, Reading list, Countdown and Release watch on a real phone. Their scripts ran in the sandbox of an Android 17 emulator, but none was installed and started by its own triggers, widgets or the share sheet. Sending to a server on a home network.
- The ideas Find my phone, Plug in before bed, In the car, Vibrate at work and Read shared text aloud, saved and fired by their triggers.
- `atm.ask.choice()` on a real phone, on a locked screen, and with notifications turned off. Answering, dismissing, no answer with the screen off, and a tap after Automaton was stopped work on an Android 17 emulator.
- Conditions on a real phone, and a Wi-Fi condition with a chosen network. Groups, battery, days, any Wi-Fi network and an alarm that restarts Automaton work on an Android 17 emulator.
- Routines made from actions on a real phone. Making, trying, reordering, saving and running them, and the offer to undo them, work on an Android 17 emulator.
- The Run JavaScript action on a real phone: writing code in its card with the keyboard open, dragging it, and its error after "Try".
- Backup: restoring on another phone, saving to a cloud folder such as Drive, and entering a plugin's keys again after a restore. Saving to and restoring from Downloads work on an Android 17 emulator, including over routines that are already there.
- Answering `atm.ask.choice()` from a locked phone, which should need an unlock on Android 12+. The buttons are marked for it, but nobody has tapped one on a locked screen.
- Moving to a new phone with Android's own transfer, which should bring routines and what they stored, but no run history. An Android 17 emulator includes the right files.
- Screen on, off and unlocked triggers on a real phone, particularly MIUI, and unlocked on a phone with no lock screen.
- `atm.ask.text()` on a real phone, and replying from a locked screen. Replying works on an Android 17 emulator.
- The routine page's "ran N min late" line, and a skip shown above an earlier run.
- `atm.media.play()` and its neighbours and `atm.media.nowPlaying()` with real music apps on a real phone. They work with a test player on an Android 17 emulator.
- `atm.display.setBrightness()` on a real phone: check that 50% puts the slider near the middle, because makers use different scales.
- Sunrise and sunset triggers over several days on a real phone, and "Use my location" there.
- A release build with the updated dependencies on a real phone.
- App icon shortcuts: one dragged to the home screen, after its routine is renamed, turned off ("… is turned off") or deleted. MIUI 14 doesn't let shortcuts be dragged out, so this needs another launcher. The rest works on Android 13 (MIUI 14).
- Power source on the Charger trigger: what real wall chargers, computers, wireless pads and docks report. Simulated power sources work on Android 15 and 17 emulators.
- VPN trigger with a real VPN app, an always-on VPN, a work profile, and Android 10 and 11. A test VPN, also one that leaves Automaton out, works on an Android 17 emulator.
- USB device trigger with real accessories on a real phone. A virtual drive works on an Android 15 emulator, but its data for scripts was never read there, because that image can't run scripts.
- Widget previews in the picker on a real phone with Android 15+, after a restart of it, and in dark theme. They work on an Android 17 emulator.
- HTTP to a server at home from a real phone. Plain HTTP to the computer works from an Android 17 emulator.
- Calendar trigger on a real phone: a synced calendar such as Google's, an event moved or added without opening Automaton, an alarm while the phone is asleep, and MIUI.
- Calendar event condition on a real phone: a synced calendar, a chosen calendar, and an all-day event such as a holiday. An all-day event works on an Android 17 emulator.
- Internet condition on a real phone: a Wi-Fi login page, and an alarm while the phone is asleep.
- The first run on a real phone: picking an idea, and the setup screen after saving it, particularly the battery request on MIUI.
- The state readers (`atm.device.info()`'s new values, `atm.network.wifiName()` and the sound and display getters): Bluetooth headphones, USB, wireless and dock power on a real phone, and Android 10 to 15. They read correctly on Android 13 (MIUI 14) with wired headphones and a VPN.
- Setting back what was read (volume, sound mode, brightness, timeout) on a real phone. It works on an Android 17 emulator. The volume fix for phones with more than 100 steps is covered only by a unit test.
- Notifications with an `id` or `url` on a real phone: tapping a link, from a locked screen too, and whether a replacement stays silent. Posting, replacing and removing work on Android 13 (MIUI 14).
- A widget updating in a release build with these changes. The release build starts and runs a script on an Android 17 emulator.

## Before publishing

Suggested, not decided:

- F-Droid: a release build. The store texts and screenshots are in `fastlane/metadata/android/en-US`.
- Google Play, if it is ever used: all-the-time location gets a strict review. A Play version could offer only "any network" and drop the location permissions.
- Keep `.idea/deploymentTargetSelector.xml` out of commits, because Android Studio writes the connected phone's serial number into it.
