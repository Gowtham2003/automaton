# Script API

A routine's script is JavaScript with `console`, `atm` and the [web APIs listed below](#basics). Where a function takes an address, a `URL` works too. You can write it in the Playground, in a routine, or in a **Run JavaScript** action. This page describes version 1 of the API. For an editor that reads TypeScript types, use [`atm.d.ts`](atm.d.ts).

- [Basics](#basics)
- [When a run ends](#when-a-run-ends)
- [What started the run](#what-started-the-run)
- [Errors](#errors)
- [Functions](#functions)
- [Limits](#limits)
- [Recipes](#recipes)

## Basics

```js
const info = await atm.device.info();
if (info.battery < 20) {
    atm.notify.show('Battery low', { text: info.battery + '% left' });
}
console.log('Battery: ' + info.battery + '%');
```

- Every function is `atm.<area>.<verb>()`. The main value comes first, and the rest goes in an object: `atm.sound.setVolume(30, { stream: 'ring' })`. A misspelt option is an error.
- Use `await` when you need the result, or for it to have finished before the next line. Without it, the script carries on, and the run still waits for the call. Calls that change something, such as a toast or the volume, happen in the order you write them.
- `console.log` adds to the run's output. `console.error` adds an error line and marks the run as failed. About 10,000 characters are kept.
- A run can take 5 minutes. `return` leaves the rest of the script out.
- `WebAssembly`, `Atomics`, `FinalizationRegistry` and `android` don't exist in scripts.
- `URL`, `URLSearchParams`, `atob` and `btoa` work as in a browser, without `await`. They come from [core-js](https://github.com/zloirock/core-js), and are added when the script's text names one of them or `DOMException`, so a name built from pieces, such as `globalThis['U' + 'RL']`, isn't found. `atob` and `btoa` take one byte per character, so use `atm.base64` for other text. There is no `URL.createObjectURL`, and no `fetch`, `setTimeout` or `TextEncoder`: use `atm.http` and `atm.time.sleep`.

## When a run ends

As in Node and Bun, a run ends when nothing can happen any more, not at the last line of the script.

```js
atm.time.sleep(2000).then(() => atm.notify.toast('Two seconds later'));
console.log('This comes first');    // the run ends after the toast
```

- Calls, sleeps and questions that are still open are waited for, even without `await`, and their `then` and `catch` callbacks run. After `return`, too.
- That includes a sleep used as a timeout in `Promise.race`: the run stays open until the sleep is over, even when the other side won.

  ```js
  const response = await Promise.race([
      atm.http.get('https://example.com'),
      atm.time.sleep(60000),
  ]);
  console.log(response ? response.status : 'Too slow');    // printed at once if the site answers,
  // but the run ends only after the 60 seconds
  ```

- An error nobody catches in the script stops it: no more callbacks run and open questions are withdrawn. Calls already sent still finish.
- Waiting for a promise that can never settle, such as `await new Promise(() => {})`, fails the run with "The script is waiting for something that can never happen".
- After 5 minutes the run fails with "Script timed out after 5 minutes". The output so far is kept.

## What started the run

`atm.context` has three parts, and can't be changed:

| | |
|---|---|
| `atm.context.trigger` | What started the run |
| `atm.context.settings` | The values filled in for a plugin's settings |
| `atm.context.appOpen` | Whether Automaton was open when the script started |

Every trigger has `type`, `label` (in words, such as "Battery below 20%") and `time`. Times are in milliseconds since 1970. What has no value is left out.

| `type` | Also has |
|---|---|
| `manual` (Run now, tile, widget, shortcut, Playground), `routine`, `start` | nothing more |
| `share` | `text`, `url` (the first link in it), `title` |
| `network` | `connected`, `network`: `"wifi"`, `"cellular"`, `"other"` or `"none"` |
| `wifi`, `bluetooth` | `connected`, `name` (the one set in the trigger) |
| `headphones`, `vpn` | `connected` |
| `usb` | `connected`, `name`, `vendorId`, `productId` |
| `charger` | `connected`, `level`, `source`: `"ac"`, `"usb"`, `"wireless"` or `"dock"` |
| `battery` | `level`, `threshold`, `direction`: `"below"` or `"above"` |
| `screen` | `state`: `"on"`, `"off"` or `"unlocked"` |
| `nfc` | `name` (the one you gave the tag) |
| `notification` | `appName`, `packageName`, `title`, `text` |
| `sms` | `sender`, `text` |
| `dailyTime` | `hour`, `minute`, `scheduledTime` |
| `interval` | `intervalMinutes`, `scheduledTime` |
| `sun` | `sunEvent`: `"sunrise"` or `"sunset"`, `offsetMinutes`, `sunTime`, `scheduledTime` |
| `calendar` | `on`: `"start"` or `"end"`, `offsetMinutes` (negative is early), `scheduledTime`, `title`, `location`, `startTime`, `endTime` |

"Run now" has none of a trigger's own values, so check the type:

```js
const { trigger } = atm.context;
if (trigger.type !== 'battery') return;
atm.notify.toast(trigger.level + '%');
```

## Errors

A function that can't do what you ask throws an error, so `await` it inside `try` to catch it. An error nobody catches ends the script and fails the run.

```js
try {
    await atm.sound.setMode('silent');
} catch (e) {
    console.log(e.message);    // the script goes on
}
```

A call of a function without `await` also fails the run if it fails, unless a `catch` follows it by the time the run ends:

```js
atm.sound.setMode('silent').catch(e => console.log(e.message));
```

Errors are only reported this way if you `await` your own `async` functions, and `Promise.all` and its relatives. Without it, a call that fails inside one leaves only a warning, and any other error leaves nothing:

```js
async function mute() { await atm.sound.setMode('silent'); }
await mute();    // without await, a failure would not fail the run
```

A caught error leaves a warning in the output, such as `Warning: sound.setMode failed: …`, and the run succeeds. Three kinds fail the run even if caught: a missing permission, a passed limit and a function that doesn't exist.

## Functions

"Permission" is what a plugin has to declare in its manifest; see [the package format](automation-format.md). Routines you write yourself need none. Some also need access that Android asks you for, which Automaton prompts for in the list of routines.

### Telling and asking

| Function | Does | Permission |
|---|---|---|
| `notify.show(title, { text, id, url })` | Shows a notification. One with an `id` replaces the routine's earlier one with that `id`, without sounding again. Tapping it opens `url`, or Automaton without one | `notify`, and `open` for `url` |
| `notify.remove(id)` | Removes the routine's notification with this `id`, if there is one | `notify` |
| `notify.toast(text)` | Shows a short message, if you started the run or Automaton is open. Otherwise it appears in Automaton's own notification | |
| `alarm.ring(title, { text })` | Rings the alarm sound, even in silent mode, until you tap Stop or 5 minutes pass | `sound` |
| `speech.say(text)` | Says the text aloud. `await` waits until it has finished | `sound` |
| `ask.choice(question, { buttons, text })` | Asks in a notification and returns the button tapped, or `null` if you don't answer. Buttons are `["Yes", "No"]` if left out, at most 3 | `notify` |
| `ask.text(question, { text })` | Returns what you type as a reply, or `null` | `notify` |
| `widget.set(text)`, `widget.clear()` | Shows a text on this routine's widgets instead of its last run | |

### Changing the phone

| Function | Does | Permission |
|---|---|---|
| `sound.setVolume(percent, { stream })` | 0 to 100. The stream is `"media"` (default), `"ring"`, `"notification"` or `"alarm"` | `sound` |
| `sound.setMode(mode)` | `"silent"`, `"vibrate"` or `"normal"`. Needs Do Not Disturb access | `sound` |
| `sound.setDoNotDisturb(on)` | Needs the same access | `sound` |
| `sound.getVolume({ stream })` | 0 to 100, with the same streams. It can have a decimal, on a phone with more than 100 steps | `deviceInfo` |
| `sound.getMode()` | `"silent"`, `"vibrate"` or `"normal"` | `deviceInfo` |
| `sound.getDoNotDisturb()` | `true` while it is on, whoever turned it on | `deviceInfo` |
| `display.setBrightness(percent)` | 0 to 100, or `"auto"`. Needs "Modify system settings" | `display` |
| `display.setTimeout(seconds)` | How long the screen stays on. Same access | `display` |
| `display.getBrightness()` | 0 to 100, or `"auto"` | `deviceInfo` |
| `display.getTimeout()` | In seconds | `deviceInfo` |
| `display.setWallpaper(url, { screen })` | Downloads an image and uses it for `"both"` (default), `"home"` or `"lock"` | `wallpaper` and `network` |
| `device.setTorch(on)` | `true` or `false` | |
| `device.vibrate(ms)` | 300 ms if left out, at most 10 seconds | |
| `clipboard.copy(text)` | Copies text | `clipboard` |

Passing what a reader returned to its setter puts it back. One exception: on Android 15 and newer, `sound.setDoNotDisturb(await atm.sound.getDoNotDisturb())` can leave Do Not Disturb on. The reader also sees what you or another app turned on, while the setter turns on Automaton's own, which stays after the other is turned off.

`calendar.add()` makes a new event every time, and scripts can't delete events. In a routine that can run more than once, look for it first:

```js
const start = new Date();
start.setDate(start.getDate() + 1);
start.setHours(9, 0, 0, 0);

const events = await atm.calendar.events({ hours: 48 });
if (!events.some((e) => e.title === 'Water the plants' && e.startTime === start.getTime())) {
    await atm.calendar.add('Water the plants', { startTime: start.getTime() });
}
```

While Do Not Disturb is on, `sound.getMode()` returns `"silent"`. Setting `"normal"` or `"vibrate"` turns Do Not Disturb off, and setting the saved `"silent"` turns it on again, as priority only: "alarms only" and "total silence" aren't brought back.

### Apps, media and routines

| Function | Does | Permission |
|---|---|---|
| `apps.open(name)` | Opens an app by the name under its icon, or its package name | `open` |
| `apps.openUrl(url)` | Opens a link. In the background this needs "Display over other apps"; without it there is a notification to tap | `open` |
| `media.play()`, `media.pause()`, `media.next()`, `media.previous()` | Controls the app that played last | `sound` |
| `media.nowPlaying()` | `{ app, title, artist, playing }`, or `null`. Needs notification access | `nowPlaying` |
| `routine.run(name)` | Starts another routine by name or ID, without waiting. It has to be on | not for plugins |

### Device, web, storage and time

| Function | Does | Permission |
|---|---|---|
| `device.info()` | `{ battery, network, charging, powerSource, screenOn, headphones, vpn }`. `powerSource` is `"ac"`, `"usb"`, `"wireless"` or `"dock"`, and left out when unplugged | `deviceInfo` |
| `network.wifiName()` | The name of the connected Wi-Fi network, or `null`. Needs location access | `wifiName` |
| `calendar.events({ hours })` | The events going on now or starting in the next 24 hours, or `hours` (up to 744), as `{ title, startTime, endTime, location, allDay, calendar }`. Without cancelled and declined ones. Needs calendar access | `readCalendar` |
| `calendar.add(title, { startTime, endTime, location, text, calendar, allDay })` | Adds an event to your main calendar, or the named one. Only `startTime` is required among the options, and without `endTime` it lasts an hour. Times are milliseconds, as `date.getTime()` gives. Nobody is invited. Up to 5 a run | `addCalendarEvents` |
| `http.get(url, options)`, `http.post(url, options)`, `http.request(url, options)` | Sends a web request | `network` |
| `storage.get(key, fallback)` | The saved value, else the fallback, else `null` | |
| `storage.set(key, value)` | Saves text, a number, `true` or `false`, a list or an object | |
| `storage.delete(key)` | Forgets it | |
| `storage.keys()` | The saved keys, sorted | |
| `base64.encode(text, { urlSafe })` | The text, as UTF-8, in Base64. `urlSafe: true` uses `-` and `_` without padding | |
| `base64.decode(data)` | The text. Takes both alphabets, with or without padding, and ignores line breaks and spaces. What isn't UTF-8 text is an error | |
| `crypto.hash(text, { algorithm, encoding })` | The digest | |
| `crypto.hmac(message, { key, keyEncoding, algorithm, encoding })` | The HMAC signature. Only `key` is required | |
| `crypto.randomBytes(count, { encoding })` | 1 to 1024 secure random bytes. Use it rather than `Math.random()` for secrets | |
| `crypto.randomUUID()` | A random version 4 UUID | |
| `time.sleep(ms)` | Waits | |

#### Encoding and signing

| Option | |
|---|---|
| `algorithm` | `"sha256"` (default), `"sha1"` or `"sha512"`. `hash` also takes `"md5"`, for older services |
| `encoding` | Of the result: `"hex"` (default), `"base64"` or `"base64url"` |
| `keyEncoding` | How the key is written: `"text"` (default), `"hex"` or `"base64"`. `"base64"` also takes the `-` and `_` alphabet. With `"hex"`, one signature can be the next one's key |

Text, message, key and data have to be text, so write a number as `String(number)`. Each can be up to 1,000,000 characters.

#### Web requests

```js
const response = await atm.http.get('https://api.open-meteo.com/v1/forecast?latitude=51.5&longitude=-0.13&current=temperature_2m');
console.log(response.json().current.temperature_2m);
```

A response has `status`, `ok` (200 to 299), `headers` (names in lower case), `text` and `json()`. The body is read as UTF-8 text, so binary data, such as an image, is damaged.

| Option | |
|---|---|
| `method` | For `request` only, `GET` if left out. `get` and `post` refuse it |
| `headers` | An object of names and values |
| `body` | Text, a `URLSearchParams` sent as a form, or an object sent as JSON text |
| `json` | A value to send as JSON, with its `Content-Type`. Not together with `body` |
| `redirect` | `"manual"` returns a redirect instead of following it |
| `throwOnError` | `false` returns an answer of 400 or more instead of throwing. The error otherwise has `status` and `response` |
| `attempts` | Up to 5, 10 seconds apart, only while no server answers. A `POST` that timed out may have arrived, so this can send it twice |

#### Storage

Each routine has its own storage, of about 500,000 characters, kept until the routine is deleted. The Playground has its own.

## Limits

In one run:

| | |
|---|---|
| `notify.show` | 20, each text cut to 5,000 characters |
| `ask.choice` and `ask.text` | 20 between them |
| `alarm.ring`, `display.setWallpaper` | 3 each |
| `apps.open` and `apps.openUrl` | 3 between them |
| `routine.run` | 10, and at most 3 deep |
| `notify.toast` | 50, each cut to 500 characters |
| `http` requests | 500, counting each attempt, 6 at once |

## Recipes

**Count how often it ran**

```js
const runs = await atm.storage.get('runs', 0) + 1;
await atm.storage.set('runs', runs);
atm.widget.set(runs + ' runs');
```

**Ask before silencing**

```js
if (await atm.ask.choice('Turn the sound off?') !== 'Yes') return;
atm.sound.setMode('silent');
```

**Keep shared links**

```js
const { url, text } = atm.context.trigger;
if (!text) return;
const list = await atm.storage.get('links', []);
list.push(url || text);
await atm.storage.set('links', list);
atm.notify.toast(list.length + ' saved');
```

**Send what happened to your own server**

```js
await atm.http.post('https://example.com/events', { json: atm.context.trigger, attempts: 3 });
```

**Sign a request**

This is for a plugin with a setting called `secret`. In a routine of your own, put your key there instead.

```js
const time = String(Date.now());
const body = JSON.stringify(atm.context.trigger);
const signature = await atm.crypto.hmac(time + body, { key: atm.context.settings.secret });
await atm.http.post('https://example.com/events', {
    body,
    headers: { 'X-Time': time, 'X-Signature': signature },
});
```

**Tell you when a site is down**

```js
try {
    await atm.http.get('https://example.com');
} catch (e) {
    atm.notify.show('Website down', { text: e.message });
}
```
