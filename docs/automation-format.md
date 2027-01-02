# Automaton plugin package

**Status: draft. Automaton can install, update and export these packages, but the format may still change.**

A *plugin* is one `.automaton` file; installing it creates a routine. Official plugins are the same kind of file, bundled with the app, and follow the same rules. The file is a zip archive:

```
rain-alert.automaton
├── manifest.json    required: metadata, triggers, permissions, settings
├── main.js          required: the script
├── lib/*.js         optional: scripts that main.js imports
├── README.md        optional: longer description
├── icon.png         optional
└── LICENSE          optional
```

Authors keep these as normal files in a Git repository and zip them to release. `manifest.json` and the other files listed here must be at the top level of the archive, not inside a folder. Only imported scripts can be in folders.

`manifest.json`:

```json
{
  "format": 1,
  "id": "io.github.example.rain-alert",
  "name": "Rain alert",
  "summary": "Tells you if rain is likely",
  "description": "Notifies you in the morning if rain is likely today.",
  "version": 1,
  "author": "Example",
  "license": "MIT",
  "homepage": "https://github.com/example/rain-alert",
  "main": "main.js",
  "triggers": [
    { "type": "dailyTime", "hour": 7, "minute": 30 }
  ],
  "permissions": {
    "network": ["api.open-meteo.com"],
    "notify": true
  },
  "settings": [
    { "key": "latitude", "type": "number", "label": "Latitude" },
    { "key": "longitude", "type": "number", "label": "Longitude" },
    { "key": "threshold", "type": "number", "label": "Minimum chance of rain (%)", "default": 50 }
  ]
}
```

`main.js`:

```js
const { latitude, longitude, threshold } = atm.context.settings;
const response = await atm.http.get(
  `https://api.open-meteo.com/v1/forecast?latitude=${latitude}&longitude=${longitude}` +
  `&daily=precipitation_probability_max&forecast_days=1&timezone=auto`
);
const chance = response.json().daily.precipitation_probability_max[0];
if (chance >= threshold) atm.notify.show('Rain likely', { text: `${chance}% chance of rain today` });
```

## The script

A script uses `console`, `atm`, and `URL`, `URLSearchParams`, `atob` and `btoa`, which work as in a browser. [`atm.d.ts`](atm.d.ts) lists every function with its arguments and results, and the app explains them under **Help** in the Playground. `atm.context` has `trigger` (what started the run), `settings` and `appOpen`, and can't be changed.

A run ends when nothing can happen any more, as in Node and Bun: calls, sleeps and questions nobody awaits are waited for, and their callbacks run. It can take 5 minutes. [When a run ends](script-api.md#when-a-run-ends) has the details. `WebAssembly`, `Atomics`, `FinalizationRegistry` and `android` don't exist.

A function that fails throws an error. A script that catches it goes on, and only a warning is kept in the output. One that nothing catches fails the run, also without `await` on the call. An `async` function of the script or a `Promise.all` has to be awaited, or a failure inside it is not an error. A missing permission, a passed limit and an unknown function fail the run even if caught. A request answered with 400 or more is an error too, unless `throwOnError` is `false`.

## Manifest

| Field | Required | Meaning |
|---|---|---|
| `format` | yes | Format version, currently `1` |
| `id` | yes | Stable unique ID in reverse-domain style, lowercase. Identifies updates to the same routine |
| `name` | yes | Shown in the list, at most 60 characters |
| `version` | yes | Whole number, increased with each release |
| `triggers` | yes | One or more; the script runs when any of them fires |
| `conditions` | no | What must also be true when a trigger fires. See below |
| `putBack` | no | `true` to put back, when a trigger ends, the sound, volume, Do Not Disturb, brightness, screen timeout and torch the script changed. The user can switch it off |
| `main` | no | The script to run, `main.js` by default |
| `minApi` | no | The version of the script API the script needs, 1 today. An older Automaton refuses the package |
| `summary` | no | What it does in a few words, at most 40 characters on one line. Shown in Explore instead of the start of `description` |
| `description`, `author`, `license`, `homepage` | no | Shown before installing |
| `permissions` | no | What the script may use. Missing means none |
| `settings` | no | Values the user fills in |

Unknown top-level fields are ignored with a warning. An unknown `format`, trigger type, condition type, permission or setting type blocks the import with a message naming it, because running the routine without it could behave wrongly or unsafely.

## Several scripts

The `main` script can import other `.js` files of the package, and they can import each other:

```js
import { rainSoon } from './lib/weather.js';
```

- Named and default imports and exports, `* as` and re-exports work.
- A path starts with `./` or `../`, ends in `.js` and stays inside the package. There is no `import()`, no `import.meta`, and no import of a package name or an address.
- `main` can still use `await` and `return` outside functions. Imported files can use `await`, not `return`.
- Imported values are copied once a file has run, so importers don't see a variable it changes later.
- A name that two `export *` lines give from different files can't be imported.
- The names `__modules` and `__default` are taken.

Automaton joins the files into one script when it reads the package, so that script is what is shown before installing and what runs, with the same permissions for all of it. The joined script has to be within the 1 MB limit too. "Duplicate and edit" and export give that one script. A missing file, an import cycle or a mistake in the code blocks the import, naming the file. Files that nothing imports are ignored.

Older versions of Automaton install such a package but fail to run it.

## Reading archives safely

A package can come from anyone, so Automaton:

- reads entries in memory and never extracts them to paths taken from the archive
- limits the package to 1 MB, both compressed and uncompressed, counting bytes as they are read
- rejects duplicate entry names, since tools disagree on which one counts
- ignores files it doesn't recognise, and lists them before installing

## Triggers

Every run has `type`, `label` (the trigger in words) and `time` in `atm.context.trigger`. Times are in milliseconds since 1970, and what has no value is left out. Each type adds:

| `type` | Fields | `atm.context.trigger` |
|---|---|---|
| `manual` | none. For routines that only run when the user starts them | nothing more |
| `share` | none. Runs when the user shares text or a link to Automaton from another app and chooses the routine | `text`, `url` (the first link in the text), `title` |
| `network` | none | `connected`, `network`: `"wifi"`, `"cellular"`, `"other"` or `"none"` |
| `wifi` | `connected` (`true` when joining, `false` when leaving), optional `ssid` (any network if missing) | `connected`, `name` (the network set in the trigger) |
| `dailyTime` | `hour`, `minute`, optional `exact` (`true` to run on time on phones that delay alarms; Android then shows it as the user's next alarm), optional `until` (`"07:00"`, when it ends, for `putBack`) | `hour`, `minute` (as set), `scheduledTime` |
| `sun` | `event` (`"sunrise"` or `"sunset"`), optional `offset` (minutes after it, negative for before, from -720 to 720). The location is not part of the package: the user adds theirs before turning it on. Optional `untilOffset` (as `offset`, from the other sun event, which ends it, for `putBack`) | `sunEvent`, `offsetMinutes`, `sunTime` (of the sunrise or sunset), `scheduledTime` |
| `interval` | `minutes`: 15, 30, 60, 120, 180, 240, 360, 480 or 720. Counted from midnight, so 30 runs at :00 and :30 | `intervalMinutes`, `scheduledTime` |
| `start` | none. Runs after the phone was turned on or restarted, once the user has unlocked it | nothing more |
| `battery` | `condition` (`"below"` or `"above"`), `threshold` | `level`, `threshold`, `direction`: `"below"` or `"above"` |
| `usb` | `connected` (`true` when a USB device is plugged into the phone, `false` when unplugged; not for plain keyboards and mice) | `connected`, `name`, `vendorId`, `productId` |
| `vpn` | `connected` (`true` when any VPN connects, `false` when the last one disconnects) | `connected` |
| `charger` | `connected` (`true` when plugged in, `false` when unplugged), optional `source`: `any` (default), `ac`, `usb`, `wireless` or `dock` (Android 13+). Versions of Automaton without it read any source | `connected`, `level`, `source` (the one connected or lost, if known) |
| `screen` | `state`: `"on"`, `"off"` or `"unlocked"`. Not started again while the routine is still running. A phone without a screen lock may not report `"unlocked"` | `state`: `"on"`, `"off"` or `"unlocked"` |
| `headphones` | `connected`. Wired, USB or Bluetooth, including Bluetooth speakers and cars | `connected` |
| `bluetooth` | `connected`. For any device until the user chooses one | `connected`, `name` (of the chosen device) |
| `nfc` | None. The user scans their own tag before turning it on | `name` (the one the user gave the tag) |
| `notification` | Optional `app` (a package name, such as `com.whatsapp`) and `words` (text the title or text must contain, ignoring case). Without either, the user has to choose before turning it on. Needs the `readNotifications` permission | `appName`, `packageName`, `title`, `text` |
| `sms` | Optional `from` (a number, or part of a sender's name) and `words` (text the message must contain, ignoring case), or `any: true` to run on every message. With none of these, the user has to choose before turning it on. Needs the `readSms` permission | `sender`, `text` |
| `calendar` | `on`: `"start"` or `"end"`. Optional `minutes` (0 to 30: early for a start, late for an end), `words` (text the title must contain, ignoring case), `calendar` and `account` (its name and account on the phone; any calendar if missing). All-day, declined, cancelled and free events are ignored. Needs the `readCalendar` permission | `on`, `offsetMinutes` (negative is early), `scheduledTime`, `title`, `location`, `startTime`, `endTime` |

The user can start any routine with "Run now", a Quick Settings tile or a widget, whatever its triggers. Those with the `manual` trigger can also appear when the user presses and holds the Automaton icon. Then the `type` is `"manual"` and there is nothing more, so scripts should check the `type`. It is `"routine"` when another routine ran this one.

With `putBack`, a trigger ends at its opposite: leaving the network, unplugging, the screen turning off (on, for `"off"`), the battery level no longer past the threshold, the calendar event ending, or `until`. A `dailyTime` or `sun` trigger needs its `until`. Others have no end, and their runs are not put back.

These are defaults: the user can change times, thresholds and network names after installing. Recognising a Wi-Fi network by name needs location access, so leave out `ssid` unless the plugin is for one well-known network, such as `eduroam`. New trigger types are added to this table.

## Conditions

`conditions` is a group: `{ "all": [...] }` if every condition must be met, or `{ "any": [...] }` if one is enough. A group can contain other groups, at most 3 deep.

```json
"conditions": {
  "all": [
    { "type": "time", "from": "09:00", "to": "18:00" },
    { "any": [
      { "type": "charger", "connected": true },
      { "type": "battery", "condition": "above", "threshold": 50 }
    ] }
  ]
}
```

| `type` | Fields | Met when |
|---|---|---|
| `time` | `from`, `to`: 24-hour times such as `"09:00"` | It is `from` or later, and earlier than `to`. `"22:00"` to `"06:00"` passes midnight |
| `days` | `days`: a list of `mon`, `tue`, `wed`, `thu`, `fri`, `sat`, `sun` | It is one of these days |
| `charger` | `connected` | The charger is connected, or with `false` disconnected |
| `screen` | `on` | The screen is on, or with `false` off |
| `battery` | `condition`, `threshold`, as in the trigger | The battery is below or above the level |
| `internet` | `connected` | The phone can reach the internet, over Wi-Fi, mobile data or a VPN, or with `false` can't. A network stuck at a login page doesn't count |
| `wifi` | `connected`, optional `ssid` | The phone is on this network (any if `ssid` is missing), or with `false` isn't. If Android doesn't let Automaton read the name, a condition with `ssid` isn't met either way |
| `calendar` | `during`, optional `words`, `calendar`, `account` (as in the trigger) and `allDay` | An event is going on, or with `false` none is. Declined, cancelled and free events are ignored. With `allDay` true, all-day events count too, even if marked free. Needs the `readCalendar` permission. Without calendar access it isn't met either way |

They are checked once, when a trigger fires; if they aren't met, nothing runs and nothing is logged. Runs the user starts ignore them. Like triggers, they are defaults that the user can change and that updates keep.

## Permissions

| Key | Value | Allows |
|---|---|---|
| `network` | list of hosts, or `"setting:<key>"` | `http` requests and `display.setWallpaper()` downloads from those hosts |
| `notify` | `true` | `notify.show()`, `notify.remove()`, `ask.choice()` and `ask.text()` |
| `deviceInfo` | `true` | `device.info()`, `sound.getVolume()`, `sound.getMode()`, `sound.getDoNotDisturb()`, `display.getBrightness()` and `display.getTimeout()` |
| `wifiName` | `true` | `network.wifiName()`: the name of the connected Wi-Fi network. Always shown as a warning. The user also has to allow location access |
| `sound` | `true` | `alarm.ring()`, `speech.say()`, `media.play()`, `media.pause()`, `media.next()`, `media.previous()`, `sound.setVolume()`, `sound.setMode()` and `sound.setDoNotDisturb()` |
| `open` | `true` | `apps.openUrl()`, `apps.open()` and the `url` of `notify.show()`. Shown as a warning, because a link can send data to any website, whatever `network` says. In the background they are only offered in a notification to tap, unless you started the run or switched on "Open apps and links without a tap" on the routine. With the switch on, a link still needs a tap unless it is a web address at a host in `network` |
| `clipboard` | `true` | `clipboard.copy()` |
| `display` | `true` | `display.setBrightness()` and `display.setTimeout()`. The user also has to let Automaton modify system settings |
| `wallpaper` | `true` | `display.setWallpaper()`. Every address it downloads the image from, redirects included, must also be in `network` |
| `readNotifications` | `true` | What the notification that started the script says, in `atm.context.trigger`. Always shown as a warning. If the user adds a notification trigger to a plugin without this, it has none of what the notification says |
| `readSms` | `true` | The sender and text of the message that started the script, in `atm.context.trigger`. Always shown as a warning. A package with the text message trigger must declare it. If the user adds this trigger to a plugin without it, it has neither. The user also has to allow SMS access |
| `readCalendar` | `true` | `calendar.events()`, calendar conditions, and the event that started the script, in `atm.context.trigger`. Always shown as a warning. A package with the calendar trigger or condition must declare it. If the user adds a calendar trigger to a plugin without this, it has none of what the event says |
| `addCalendarEvents` | `true` | `calendar.add()`: adds events to the user's calendar, without inviting anyone. Always shown as a warning. The user also has to allow calendar access |
| `nowPlaying` | `true` | `media.nowPlaying()`: which app is playing, and the title and artist. Always shown as a warning. The user also has to allow notification access |

`notify.toast`, `device.vibrate`, `device.setTorch`, `widget.set`, `time.sleep`, `storage` (`storage.get`, `storage.set`, `storage.delete` and `storage.keys`), `base64` (`base64.encode` and `base64.decode`) and `crypto` (`crypto.hash`, `crypto.hmac`, `crypto.randomBytes` and `crypto.randomUUID`) need no permission. These names, like those in the table, follow `atm.`.

- Hosts match exactly, on any port. `*.example.com` matches subdomains only, and `"*"` matches any host but is shown as a warning.
- Hosts are `https` only. `"http://192.168.1.5"` also allows plain `http`, which others on the network can read, and is shown as a warning.
- A wildcard under an ending that anyone can register under, such as `*.com` or `*.co.uk`, is shown as a warning.
- `"setting:server"` allows only the host of the address the user enters in the `url` setting `server`. Use it for a user's own server, such as Home Assistant. Plain `http` works if the user's address starts with `http://`, with a warning next to the field.
- Every redirect is checked against the list too. `atm.http.request(url, { redirect: 'manual' })` returns the redirect (status 301, for example) instead of following it.
- Calling something that wasn't declared fails with an error naming the missing permission, and marks the run as failed.
- A request can't set the `Host` header or use URLs containing a user name or backslash.
- Permissions are enforced in the Kotlin bridge, which is the only way out of the sandbox.

Routines written in the app are not restricted. An installed plugin's script can't be edited in place, because an update would overwrite the changes. "Duplicate and edit" makes a separate copy that no longer updates and stays restricted.

No permission allows `atm.routine.run()`: an imported script that calls it fails, since the other routine may not be restricted.

### Limits

These apply to every script, including ones written in the app. Using a function more often than one run may, or passing an address or text to copy that is too long, fails the run; the script itself goes on.

- `atm.notify.show()`: 20 a run.
- `atm.ask.choice()` and `atm.ask.text()`: 20 a run between them.
- `atm.alarm.ring()`: 3 a run.
- `atm.apps.openUrl()` and `atm.apps.open()`: 3 a run between them.
- `atm.routine.run()`: 10 a run.
- `atm.calendar.add()`: 5 a run.
- `atm.display.setWallpaper()`: 3 a run, each image at most 20 MB.
- `atm.notify.toast()`: 50 a run, each cut to 500 characters.
- `atm.http.request()`, `atm.http.get()` and `atm.http.post()`: 500 a run between them, each attempt counted, 6 at once. The others wait their turn.
- The `url` of `atm.notify.show()` takes the same links as `atm.apps.openUrl()` and can be as long. A notification `id` can be up to 5,000 characters.
- The texts of `atm.notify.show()`, `atm.alarm.ring()`, `atm.ask.choice()` and `atm.ask.text()` are cut to 5,000 characters.
- `atm.device.vibrate()` is cut to 10 seconds.
- The address for `atm.apps.openUrl()` and the text for `atm.clipboard.copy()` can be up to 100,000 characters.
- A function's arguments can be about 10 million characters in all.

## Settings

Settings let people use a routine without editing code. Automaton shows them as a form, and the script reads them from `atm.context.settings`.

| `type` | Input |
|---|---|
| `text` | Text field |
| `number` | Number field |
| `boolean` | Switch, off by default |
| `choice` | List, from `options` |
| `url` | Address starting with `http://` or `https://` |
| `secret` | Hidden text, such as an API key. Stored encrypted and never exported |

Each has a `key`, a `label` and an optional `default`. A setting without a default must be filled in before the routine can run; give an optional text setting the default `""`. A `secret` can't have a default, and has to be entered again after moving to another phone.

## Installing, updating and exporting

- **Install:** from a file or an `https` link. Automaton shows the description, triggers, permissions and script first, and adds the routine turned off.
- **One copy:** a plugin can be installed once, since updates are matched by `id`.
- **Update:** a package with the same `id` and a higher `version` replaces the script and keeps the user's settings, trigger and condition changes, and storage. If it asks for new permissions, including a new default address for a setting that the network permission refers to, Automaton shows them and turns the routine off until they are accepted. It also turns it off if a new setting has to be filled in. A setting whose `type` changed loses its value.
- **Impersonation:** an `id` proves nothing about who made a package, so Automaton always asks before replacing an installed routine and shows the script changes. A package from a file or link can't use the `id` of an official plugin.
- **Export:** routines written in the app, and copies of plugins, can be saved as a package. Setting values, Wi-Fi network names, Bluetooth devices, NFC tags, sunrise and sunset locations and the words to look for in notifications, and who texts are from and their words are left out, as are the calendar and title words of calendar triggers and conditions. Automaton suggests permissions from the script and remembers the `id`, so the next export is a new version of the same plugin. `README.md`, `icon.png` and `LICENSE` aren't added; put them in the zip yourself if you want them.
