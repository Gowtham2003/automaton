# Changelog

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

### Added

- Routines can start when a text message arrives: from a sender, containing words, or any message. Plugins need permission to read it, and then see the whole text, one-time codes included.
- The home screen says so if Android didn't start Automaton after a restart. On Xiaomi phones, setup and Settings also lead to the Autostart switch.
- Scripts can list upcoming calendar events with `atm.calendar.events()` and add events with `atm.calendar.add()`.
- Routines can put back what they changed when their trigger ends: turn on **Put it back when it ends** to return sound, volume, Do Not Disturb, brightness, screen timeout and torch to how they were, for example when you leave a Wi-Fi network. Daily time and sunrise or sunset triggers can have an end time.

### Changed

- Try and Save are at the bottom of the routine editor.
- Saving a routine no longer offers to add a second one that undoes it. Use **Put it back when it ends** instead.

## [0.2.0] - 2026-12-31

### Breaking

- Script functions are now under `atm`, such as `atm.notify.show`, and `atm.context` replaces `context`. Rewrite routines written as code, including restored ones, and update plugins from Explore. Routines made from actions need nothing.

### Added

- Triggers: calendar events, sunrise and sunset, screen on, off or unlocked, VPN and USB devices. The charger trigger can require a type of power source.
- Conditions: internet connection, screen and calendar events.
- Actions: run JavaScript, run another routine, control media, set brightness, screen timeout or wallpaper.
- Scripts can ask for a typed reply, read what's playing, send JSON and retry requests, and keep any JSON value in storage.
- Code output and mistakes are shown before saving.
- Ideas to start from on the empty home screen, and help with background running after the first routine.
- A routine shows why it was last skipped.
- Settings screen with wallpaper colours and a debug log you can share.
- `{date}` placeholder, and real widget previews on Android 15+.

### Changed

- The home screen puts routines that need attention first and groups the rest by when they run.
- A routine's page is simpler and shows its status, problems and last result.
- Script errors can be caught, and requests answered with 400 or more are errors.
- A run waits for work the script didn't await, for up to 5 minutes.
- Scripts have limits on memory, storage, output, response size and how often they can notify, ask or make requests.
- Android's cloud backup no longer includes Automaton's data. Use Automaton's own backup.
- On Android 12+, answering a question from a routine requires unlocking the phone.

### Fixed

- Routines, restored backups, edits and alarms could be lost, and a damaged data file could crash the app.
- Triggers firing together could run a routine twice at once and lose stored data.
- A plugin update could point to a new server without asking.
- Failed runs didn't clearly show their error, and script mistakes now name the line.
- Large text and wide screens left little room for routines.
- A duplicated routine shared its export ID, and a backup could be too large to restore.
- Release Watch, Send to Server and Tally plugin problems.

## [0.1.0] - 2026-12-29

First release.

[0.2.0]: https://github.com/Gowtham2003/automaton/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/Gowtham2003/automaton/releases/tag/v0.1.0
