# Pulse automation package

**Status: draft. Multiple triggers, separate storage and permission checks are in the app; the package itself and settings are not implemented yet.**

An automation is shared as one `.pulse` file, which is a zip archive:

```
rain-alert.pulse
├── manifest.json    required: metadata, triggers, permissions, settings
├── main.js          required: the script
├── README.md        optional: longer description
├── icon.png         optional
└── LICENSE          optional
```

Authors keep these as normal files in a Git repository and zip them to release. The files must be at the top level of the archive, not inside a folder.

`manifest.json`:

```json
{
  "format": 1,
  "id": "io.github.example.rain-alert",
  "name": "Rain alert",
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
const { latitude, longitude, threshold } = context.settings;
const r = await fetch(
  `https://api.open-meteo.com/v1/forecast?latitude=${latitude}&longitude=${longitude}` +
  `&daily=precipitation_probability_max&forecast_days=1&timezone=auto`
);
const chance = JSON.parse(r.body).daily.precipitation_probability_max[0];
if (chance >= threshold) notify('Rain likely', `${chance}% chance of rain today`);
```

## Manifest

| Field | Required | Meaning |
|---|---|---|
| `format` | yes | Format version, currently `1` |
| `id` | yes | Stable unique ID in reverse-domain style. Identifies updates to the same automation |
| `name` | yes | Shown in the list |
| `version` | yes | Whole number, increased with each release |
| `triggers` | yes | One or more; the script runs when any of them fires |
| `main` | no | The script to run, `main.js` by default |
| `description`, `author`, `license`, `homepage` | no | Shown before installing |
| `permissions` | no | What the script may use. Missing means none |
| `settings` | no | Values the user fills in |

Unknown top-level fields are ignored with a warning. An unknown `format`, trigger type, permission or setting type blocks the import with a message naming it, because running the automation without it could behave wrongly or unsafely.

Only the `main` script runs. Other scripts in the archive can't be imported from it yet; authors with several source files should bundle them into one.

## Reading archives safely

A package can come from anyone, so Pulse:

- reads entries in memory and never extracts them to paths taken from the archive
- limits the package to 1 MB, both compressed and uncompressed, counting bytes as they are read
- rejects duplicate entry names, since tools disagree on which one counts
- ignores files it doesn't recognise, and lists them before installing

## Triggers

| `type` | Fields | `context.data` |
|---|---|---|
| `network` | none | `type`, `connected` |
| `dailyTime` | `hour`, `minute` | `hour`, `minute` |
| `battery` | `condition` (`"below"` or `"above"`), `threshold` | `level`, `threshold`, `condition` |

These are defaults: the user can change times and thresholds after installing. New trigger types are added to this table.

## Permissions

| Key | Value | Allows |
|---|---|---|
| `network` | list of hosts | `fetch` to those hosts |
| `notify` | `true` | `notify()` |
| `deviceInfo` | `true` | `getDeviceInfo()` |

`toast`, `vibrate`, `sleep` and `storage` need no permission.

- Hosts match exactly, on any port. `*.example.com` matches subdomains only, and `"*"` matches any host but is shown as a warning.
- Every redirect is checked against the list too.
- Calling something that wasn't declared fails with an error naming the missing permission, and marks the run as failed.
- `fetch` can't set the `Host` header or use URLs containing a user name or backslash.
- Permissions are enforced in the Kotlin bridge, which is the only way out of the sandbox.

Automations written in the app are not restricted. An imported automation stays restricted even after the user edits its script.

## Settings

Settings let people use an automation without editing code. Pulse shows them as a form, and the script reads them from `context.settings`.

| `type` | Input |
|---|---|
| `text` | Text field |
| `number` | Number field |
| `boolean` | Switch |
| `choice` | List, from `options` |
| `secret` | Hidden text, such as an API key. Stored encrypted and never exported |

Each has a `key`, a `label` and an optional `default`. A setting without a default must be filled in before the automation can be enabled.

## Installing, updating and exporting

- **Install:** from a file or a link. Pulse shows the description, triggers, permissions and script first, and adds the automation turned off.
- **Update:** a package with the same `id` and a higher `version` replaces the script and keeps the user's settings, trigger changes and storage. If it asks for new permissions, Pulse shows them and turns the automation off until they are accepted.
- **Impersonation:** an `id` proves nothing about who made a package, so Pulse always asks before replacing an installed automation and shows the script changes.
- **Export:** writes the same format, leaving out setting values.
