package com.gowthamg.automaton.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

class ScriptExample(val title: String, val description: String, val code: String)

/** The first one is what the Playground starts with. */
val SCRIPT_EXAMPLES = listOf(
    ScriptExample(
        "Battery and network",
        "Reads the phone's status and prints it.",
        """
        const info = await atm.device.info();
        console.log('Battery: ' + info.battery + '%');
        console.log('Network: ' + info.network);
        """.trimIndent()
    ),
    ScriptExample(
        "Get data from the internet",
        "Asks a web service where a city is.",
        """
        const url = 'https://geocoding-api.open-meteo.com/v1/search?count=1&name=';
        const response = await atm.http.get(url + encodeURIComponent('London'));

        const place = response.json().results[0];
        console.log(place.name + ', ' + place.country);
        console.log(place.latitude + ', ' + place.longitude);
        """.trimIndent()
    ),
    ScriptExample(
        "Remember something",
        "Counts its own runs with storage.",
        """
        const runs = await atm.storage.get('runs', 0) + 1;
        await atm.storage.set('runs', runs);
        console.log('Runs so far: ' + runs);
        """.trimIndent()
    ),
    ScriptExample(
        "Show a notification",
        "Waits three seconds, then notifies you.",
        """
        await atm.time.sleep(3000);
        atm.notify.show('Hello from Automaton', { text: 'This was sent by a script' });
        """.trimIndent()
    ),
    ScriptExample(
        "Ask before doing something",
        "Asks in a notification, and only turns the sound off if you say yes. Try it with a Time of day or Wi-Fi trigger.",
        """
        const answer = await atm.ask.choice('Turn the sound off?', { buttons: ['Yes', 'Only media', 'No'] });
        if (answer === 'Yes') atm.sound.setVolume(0, { stream: 'ring' });
        if (answer === 'Yes' || answer === 'Only media') atm.sound.setVolume(0, { stream: 'media' });
        console.log(answer || 'No answer');
        """.trimIndent()
    ),
    ScriptExample(
        "Show the weather on a widget",
        "Puts the temperature on the routine's widget. Save it as a routine with a Repeat trigger.",
        """
        const response = await atm.http.get('https://api.open-meteo.com/v1/forecast' +
            '?latitude=51.5&longitude=-0.13&current=temperature_2m');

        const temperature = response.json().current.temperature_2m;
        atm.widget.set(Math.round(temperature) + '°C');
        """.trimIndent()
    ),
    ScriptExample(
        "Collect shared links",
        "Keeps a list of what you share. Save it as a routine with the Shared to Automaton trigger.",
        """
        const { text, url } = atm.context.trigger;
        const list = await atm.storage.get('list', []);
        if (text) {
            list.push(url || text);
            await atm.storage.set('list', list);
            atm.notify.toast('Saved. ' + list.length + ' in the list');
        }
        console.log(list.join('\n') || 'Nothing shared yet');
        """.trimIndent()
    ),
    ScriptExample(
        "Send data to a web address",
        "Posts the battery level as JSON to a test service, which sends it back. Use your own address instead.",
        """
        const info = await atm.device.info();
        const response = await atm.http.post('https://httpbin.org/post', {
            json: { battery: info.battery }
        });
        console.log(response.status + ': ' + response.json().data);
        """.trimIndent()
    ),
    ScriptExample(
        "Turn the torch on and off",
        "Each run does the opposite of the last. Save it as a routine and add it to Quick Settings.",
        """
        const on = !await atm.storage.get('on', false);
        await atm.device.setTorch(on);
        await atm.storage.set('on', on);
        console.log(on ? 'Torch on' : 'Torch off');
        """.trimIndent()
    ),
    ScriptExample(
        "Shorten a shared link",
        "Copies a link without what follows its question mark. Save it as a routine with the Shared to Automaton trigger.",
        """
        const { url } = atm.context.trigger;
        if (url) {
            const short = url.split('?')[0];
            atm.clipboard.copy(short);
            atm.notify.toast('Copied ' + short);
        }
        console.log(url || 'Nothing shared yet');
        """.trimIndent()
    ),
    ScriptExample(
        "React to the trigger",
        "Does something different for each kind of trigger. Save it as a routine to see it work.",
        """
        const { trigger } = atm.context;
        switch (trigger.type) {
            case 'manual':
                console.log('Started by hand, so there is no trigger data');
                break;
            case 'share':
                atm.notify.show('Shared to Automaton', { text: trigger.url || trigger.text });
                break;
            case 'battery':
                atm.notify.show('Battery', { text: trigger.level + '% is ' + trigger.direction + ' ' + trigger.threshold + '%' });
                break;
            case 'notification':
                console.log(trigger.appName + ': ' + trigger.title);
                break;
            default:
                atm.notify.show(trigger.label, { text: 'Started by ' + trigger.type });
        }
        """.trimIndent()
    )
)

internal class HelpEntry(val code: String, val description: String)

internal val FUNCTIONS = listOf(
    HelpEntry("console.log(text)", "Adds a line to the output, of which about 10,000 characters are kept. Use JSON.stringify(value) to print an object."),
    HelpEntry("console.error(text)", "Adds an error line and marks the run as failed. An uncaught error does the same."),
    HelpEntry(
        "new URL(address), new URLSearchParams(text), atob(data), btoa(text)",
        "Work as in a browser, without await. atob() and btoa() take one byte per character, so use atm.base64 for " +
            "other text. atm.http takes a URLSearchParams as a body and sends it as a form."
    ),
    HelpEntry("atm.notify.toast(text)", "Shows a short message on screen if you started the script or Automaton is open. Otherwise it only appears in Automaton's own notification. Up to 50 a run, each cut to 500 characters."),
    HelpEntry(
        "atm.notify.show(title, {text, id, url})",
        "Shows a notification. All three options can be left out. One with an id replaces this routine's earlier " +
            "one with that id, without sounding again. Tapping it opens url, which in a plugin also needs the " +
            "\"open\" permission. Up to 20 a run, with each text cut to 5,000 characters."
    ),
    HelpEntry("atm.notify.remove(id)", "Removes this routine's notification with that id, if there is one."),
    HelpEntry(
        "await atm.ask.choice(question, {buttons, text})",
        "Asks you in a notification and returns the button you tapped, such as \"Yes\". " +
            "Returns null if you dismiss it, or just before the script's 5 minutes are over.\n" +
            "The buttons are [\"Yes\", \"No\"] if you leave them out, and there can be up to 3. The text below the question is optional. Up to 20 questions a run, counting atm.ask.text(), with each text cut to 5,000 characters."
    ),
    HelpEntry(
        "await atm.ask.text(question, {text})",
        "Asks you in a notification and returns what you type as a reply, up to 1,000 characters. " +
            "Returns null if you send nothing or dismiss it, or just before the script's 5 minutes are over. " +
            "On Android 12 and newer, replying needs the phone unlocked. The text below the question is optional. " +
            "Up to 20 questions a run, counting atm.ask.choice(), with each text cut to 5,000 characters."
    ),
    HelpEntry("atm.alarm.ring(title, {text})", "Rings the phone's alarm sound, even in silent mode, until you tap Stop in its notification or 5 minutes pass. If Automaton can't show notifications, it stops after 20 seconds. Up to 3 a run, with each text cut to 5,000 characters."),
    HelpEntry("atm.widget.set(text), atm.widget.clear()", "Shows a short text on this routine's widgets instead of its last run, until the script changes or clears it."),
    HelpEntry("atm.apps.openUrl(url)", "Opens a link in the browser or the app it belongs to. Android often blocks this in the background; Automaton then shows a notification to tap. atm.apps.openUrl() and atm.apps.open() work 3 times a run between them, and an address can be up to 100,000 characters."),
    HelpEntry("atm.apps.open(name)", "Opens an app by the name under its icon, or by its package name. Works in the background like atm.apps.openUrl()."),
    HelpEntry("atm.routine.run(name)", "Starts another routine, by its name or ID, and doesn't wait for it. It has to be on, and its conditions are checked. Routines can run each other 3 deep and can't loop. Up to 10 a run. Not for plugins."),
    HelpEntry("atm.clipboard.copy(text)", "Copies text of up to 100,000 characters, ready to paste in any app."),
    HelpEntry("atm.media.play(), atm.media.pause(), atm.media.next(), atm.media.previous()", "Controls the app that played last."),
    HelpEntry(
        "await atm.media.nowPlaying()",
        "Returns app (its name), title, artist and playing (true or false) of what is playing or paused, or null " +
            "if no app has either. Needs notification access, which Automaton asks for in the list of routines."
    ),
    HelpEntry("atm.sound.setVolume(percent, {stream})", "Sets a volume from 0 to 100. The stream is \"media\" if you leave it out, or \"ring\", \"notification\" or \"alarm\"."),
    HelpEntry("atm.sound.setMode(mode)", "Sets the phone to \"silent\", \"vibrate\" or \"normal\". Android turns Do Not Disturb on with \"silent\" and off with the others. Needs Do Not Disturb access, which Automaton asks for in the list of routines."),
    HelpEntry(
        "atm.sound.setDoNotDisturb(on)",
        "Turns Do Not Disturb on with true and off with false. Who can still reach you is up to your phone's settings. " +
            "On Android 15 and newer, it can't turn off what you turned on yourself. Needs the same access as atm.sound.setMode()."
    ),
    HelpEntry("await atm.sound.getVolume({stream})", "Returns the volume from 0 to 100, which can have a decimal, of \"media\" if you leave out the stream, or of \"ring\", \"notification\" or \"alarm\"."),
    HelpEntry("await atm.sound.getMode()", "Returns \"silent\", \"vibrate\" or \"normal\"."),
    HelpEntry(
        "await atm.sound.getDoNotDisturb()",
        "Returns true while Do Not Disturb is on, whoever turned it on. On Android 15 and newer, passing that true to " +
            "atm.sound.setDoNotDisturb() turns on Automaton's own, which can leave it on after yours is off."
    ),
    HelpEntry("await atm.display.getBrightness()", "Returns where the brightness slider is, from 0 to 100, or \"auto\"."),
    HelpEntry("await atm.display.getTimeout()", "Returns how many seconds the screen stays on when you don't touch it."),
    HelpEntry(
        "await atm.calendar.events({hours})",
        "Returns the events going on now or starting in the next 24 hours, or in the hours you give, up to 744. Each " +
            "is {title, startTime, endTime, location, allDay, calendar}, with times in milliseconds. Cancelled and " +
            "declined events are left out. Needs calendar access, which Automaton asks for in the list of routines."
    ),
    HelpEntry(
        "await atm.calendar.add(title, {startTime, endTime, location, text, calendar, allDay})",
        "Adds an event to your main calendar, or the one you name. Only title and startTime are required, and it " +
            "lasts an hour without endTime. Times are milliseconds, as date.getTime() gives. With allDay true it " +
            "covers the days from startTime to endTime. Nobody is invited. Needs access to change your calendar. " +
            "Up to 5 a run. Each call makes a new event, so a routine that runs more than once should first look for it " +
            "with atm.calendar.events()."
    ),
    HelpEntry(
        "await atm.network.wifiName()",
        "Returns the name of the connected Wi-Fi network, or null without Wi-Fi or when Android doesn't let " +
            "Automaton read it. Needs location access, which Automaton asks for in the list of routines."
    ),
    HelpEntry("atm.display.setBrightness(percent)", "Puts the screen's brightness slider at 0 to 100 and turns automatic brightness off, or turns it on with \"auto\". Needs permission to modify system settings, which Automaton asks for in the list of routines."),
    HelpEntry("atm.display.setTimeout(seconds)", "Sets how long the screen stays on when you don't touch it. Your phone may limit it. Needs the same permission as atm.display.setBrightness()."),
    HelpEntry(
        "await atm.display.setWallpaper(url, {screen})",
        "Downloads the image at the address and makes it the wallpaper of \"both\" screens, or of \"home\" or \"lock\". " +
            "The middle of the picture is used. The old wallpaper isn't kept. The image can be 20 MB at most, 3 times a run."
    ),
    HelpEntry("atm.device.setTorch(on)", "Turns the torch on with true and off with false."),
    HelpEntry("await atm.speech.say(text)", "Says the text aloud at the media volume, and waits until it is finished."),
    HelpEntry("atm.device.vibrate(ms)", "Vibrates the phone, for 300 ms if you leave out the time, and for 10 seconds at most."),
    HelpEntry("await atm.time.sleep(ms)", "Waits. The run stays open until every sleep is over, also one that lost a Promise.race. A run can take 5 minutes."),
    HelpEntry("await atm.device.info()", "Returns battery (0 to 100), network (\"wifi\", \"cellular\", \"other\" or \"none\"), charging (true while " +
        "plugged in), powerSource (\"ac\", \"usb\", \"wireless\" or \"dock\", left out when unplugged), and screenOn, " +
        "headphones and vpn (true or false)."),
    HelpEntry(
        "await atm.http.get(url, options), atm.http.post(url, options), atm.http.request(url, options)",
        "Sends a web request. Returns status, ok (true for 200 to 299), headers (names in lower case), text and " +
            "json(), which reads the text as JSON. An answer of 400 or more is an error with status and response, " +
            "unless throwOnError is false.\n" +
            "The options are method (request only), headers, body, json (sent as JSON), redirect, throwOnError and attempts " +
            "(up to 5, 10 seconds apart, only while nothing answers), and can be left out."
    ),
    HelpEntry("await atm.storage.get(key, fallback)", "Returns the saved value, or the fallback, which is null if you leave it out."),
    HelpEntry(
        "await atm.storage.set(key, value)",
        "Saves text, a number, true or false, a list or an object until the routine is deleted. Each routine has its own storage for about 500,000 characters, and so does the Playground."
    ),
    HelpEntry("await atm.storage.delete(key)", "Forgets the saved value."),
    HelpEntry("await atm.storage.keys()", "Returns the keys this routine has saved, sorted."),
    HelpEntry(
        "await atm.base64.encode(text, {urlSafe})",
        "Returns the text, as UTF-8, in Base64. With urlSafe true it uses - and _ and has no padding. Up to 1,000,000 characters."
    ),
    HelpEntry(
        "await atm.base64.decode(data)",
        "Returns the text that Base64 holds. Takes both alphabets, with or without padding, and ignores line breaks and spaces. " +
            "Data that isn't UTF-8 text is an error. Up to 1,000,000 characters."
    ),
    HelpEntry(
        "await atm.crypto.hash(text, {algorithm, encoding})",
        "Returns the digest of the text. The algorithm is \"sha256\" (if left out), \"sha1\", \"sha512\" or \"md5\", " +
            "and the encoding \"hex\" (if left out), \"base64\" or \"base64url\". Up to 1,000,000 characters."
    ),
    HelpEntry(
        "await atm.crypto.hmac(message, {key, keyEncoding, algorithm, encoding})",
        "Signs the message with HMAC, as many web services ask for. Only key is required. The keyEncoding says how " +
            "the key is written: \"text\" (if left out), \"hex\" or \"base64\". The algorithm is \"sha256\" (if left out), " +
            "\"sha1\" or \"sha512\", and the encoding as for atm.crypto.hash(). \"base64\" keys may use either alphabet. " +
            "The message and key can be up to 1,000,000 characters each."
    ),
    HelpEntry(
        "await atm.crypto.randomBytes(count, {encoding})",
        "Returns 1 to 1024 secure random bytes, as \"hex\" (if left out), \"base64\" or \"base64url\". " +
            "Use it rather than Math.random() for secrets."
    ),
    HelpEntry("await atm.crypto.randomUUID()", "Returns a random version 4 UUID.")
)

private val CONTEXT_VALUES = listOf(
    HelpEntry(
        "atm.context.trigger",
        "What started the script. Always has type, label and time. type is \"manual\" for Run now, a Quick " +
            "Settings tile, a widget, an app icon shortcut and the Playground, and \"routine\" when another " +
            "routine ran this one. Times are in milliseconds since 1970, and what has no value is left out.\n" +
            "The other keys, by type:\n" +
            "• share: text, url (the first link in the text), title\n" +
            "• network: connected, network (\"wifi\", \"cellular\", \"other\" or \"none\")\n" +
            "• wifi, bluetooth: connected, name (the one you chose)\n" +
            "• dailyTime: hour, minute, scheduledTime\n" +
            "• interval: intervalMinutes, scheduledTime\n" +
            "• sun: sunEvent (\"sunrise\" or \"sunset\"), offsetMinutes (negative is early), sunTime, scheduledTime\n" +
            "• calendar: on (\"start\" or \"end\"), offsetMinutes, scheduledTime, title, location, startTime, endTime\n" +
            "• battery: level, threshold, direction (\"below\" or \"above\")\n" +
            "• charger: connected, level, source (\"ac\", \"usb\", \"wireless\" or \"dock\")\n" +
            "• headphones, vpn: connected\n" +
            "• usb: connected, name, vendorId, productId\n" +
            "• screen: state (\"on\", \"off\" or \"unlocked\")\n" +
            "• nfc: name (the one you gave the tag)\n" +
            "• notification: appName, packageName, title, text"
    ),
    HelpEntry("atm.context.settings", "The values you filled in, for plugins and copies of them."),
    HelpEntry("atm.context.appOpen", "true if Automaton was open when the script started.")
)

/** Describes the script API. Keep it in step with script/Preamble.kt. */
@Composable
fun ScriptHelpSheet(onDismiss: () -> Unit) {
    ScriptSheet("Script help", onDismiss) {
        SecondaryText(
            "Scripts are written in JavaScript. Functions shown with await take time; without it, the script carries " +
                "on before they finish, but the run still waits for them, for up to 5 minutes in all. A function that " +
                "fails throws an error, which try and catch can handle with await."
        )
        SelectionContainer {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("Functions")
                FUNCTIONS.forEach { HelpEntryText(it) }
                SectionTitle("About this run")
                CONTEXT_VALUES.forEach { HelpEntryText(it) }
            }
        }
    }
}

@Composable
fun ScriptExamplesSheet(onSelect: (ScriptExample) -> Unit, onDismiss: () -> Unit) {
    ScriptSheet("Examples", onDismiss) {
        SCRIPT_EXAMPLES.forEach { example ->
            Card(onClick = { onSelect(example) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(example.title, style = MaterialTheme.typography.titleMedium)
                    Text(example.description, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScriptSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    // With a half-open state, Back would shrink the sheet before closing it
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            content()
        }
    }
}

@Composable
private fun HelpEntryText(entry: HelpEntry) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(entry.code, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
        SecondaryText(entry.description)
    }
}
