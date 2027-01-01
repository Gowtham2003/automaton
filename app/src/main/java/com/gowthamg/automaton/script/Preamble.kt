package com.gowthamg.automaton.script

// The JavaScript around every script. It defines `atm`, whose functions ask the app by name over the message
// port, and decides when the run is over: when nothing can happen any more, as in Node. A script can post to
// the port itself, so nothing here is a check: those are in Kotlin.

internal val PREAMBLE_PREFIX = """
(async () => {
    const __port = await android.getNamedPort("bridge");
    // Each of these can finish work after the run looks over, which nothing tells us about
    for (const name of ['WebAssembly', 'Atomics', 'FinalizationRegistry', 'android']) delete globalThis[name];
    const __pending = {};
    // Kept, as a script may put something else under the name. Missing unless the script names one of the web APIs.
    const __SearchParams = globalThis.URLSearchParams;
    let __nextId = 0;
    let __waiting = 0;
    let __settled = false;
    let __asking = false;
    let __over = false;
    const __failed = [];
    const __seen = new Set();
    let __end;
    const __ended = new Promise((resolve) => { __end = resolve; });

    __port.onmessage = (event) => {
        if (__over) return;
        const msg = JSON.parse(event.data);
        if (msg.idle) {
            __asking = false;
            if (__waiting === 0) __finish();
            return;
        }
        const call = __pending[msg.id];
        if (!call) return;
        delete __pending[msg.id];
        __waiting--;
        if (msg.error === undefined) {
            call.resolve(msg.result);
        } else {
            const error = new Error(msg.error);
            error.__call = msg.id;
            error.__recorded = msg.recorded;
            if (msg.response) {
                error.status = msg.response.status;
                error.response = __response(msg.response);
            }
            call.reject(error);
        }
        __check();
    };

    // With no call left, asks the app for one more message. Everything the last reply set off has run by the
    // time it arrives, so if there is still no call then, nothing can happen any more.
    function __check() {
        if (__over || __asking || __waiting > 0) return;
        __asking = true;
        __post(-1, '__idle', {});
    }

    // Some values have no text, such as an object without a prototype
    function __message(error) {
        try {
            return String((error && error.message) || error).slice(0, 500);
        } catch (e) {
            return 'The script failed with a value that has no text';
        }
    }

    // Failures that nothing ever followed, which only show once the run is over
    function __report() {
        let count = 0;
        for (const { node, error } of __failed) {
            if (node.followed || (error && error.__recorded) || __seen.has(error)) continue;
            __seen.add(error);
            if (++count > 100) {
                __post(-1, '__unhandled', { message: 'More calls failed than Automaton keeps track of' });
                break;
            }
            const call = error && error.__call !== undefined ? error.__call : -1;
            __post(call, '__unhandled', { message: __message(error) });
        }
    }

    function __done(unanswered) {
        __over = true;
        __post(-1, '__done', { unanswered });
        __end();
    }

    function __finish() {
        if (!__settled) {
            __post(-1, '__unhandled', { message: 'The script is waiting for something that can never happen' });
        }
        __report();
        __done([]);
    }

    function __run(body) {
        body.then(
            () => {
                __settled = true;
                __check();
            },
            (e) => {
                __seen.add(e);
                try {
                    if (e && e.__call !== undefined) __post(e.__call, '__uncaught', {});
                    // One the app has already recorded would be printed twice
                    if (!(e && e.__recorded)) console.error(__message(e));
                    __report();
                } finally {
                    // Failures of the calls still out that nothing follows can't be caught any more
                    const unanswered = Object.keys(__pending).filter((id) => !__pending[id].node.followed);
                    __done(unanswered.slice(0, 100).map(Number));
                }
            }
        );
        __check();
        // Stays unfinished until the run is over, so that the sandbox dying at any time is reported
        return __ended;
    }

    function __post(id, method, args) {
        let message;
        try {
            message = JSON.stringify({ id, method, args });
        } catch (e) {
            // Refused by the app, so that it fails like any other bad argument
            message = JSON.stringify({ id, method, args: { "arguments that JSON can't hold": true } });
        }
        __port.postMessage(message);
    }

    // Notes which failures something follows. A promise made by then() is followed like any other.
    function __track(promise, node = { followed: false }) {
        promise.catch((error) => { __failed.push({ node, error }); });
        return {
            then(onValue, onError) {
                node.followed = true;
                return __track(promise.then(onValue, onError));
            },
            catch(onError) { return this.then(undefined, onError); },
            finally(f) {
                node.followed = true;
                return __track(promise.finally(f));
            }
        };
    }

    function __call(method, args, map) {
        const id = __nextId++;
        let promise = new Promise((resolve, reject) => {
            __post(id, method, args);
            __pending[id] = { resolve, reject };
            __waiting++;
        });
        promise = promise.then(map || __value);
        const node = { followed: false };
        if (__pending[id]) __pending[id].node = node;
        return __track(promise, node);
    }

    // A function with nothing to give back gives undefined
    function __value(result) {
        return Object.keys(result).length ? result : undefined;
    }

    // For get and post, which have their method in their name. A "method" option is refused like any unknown one.
    function __verb(method, options) {
        const given = __options(options);
        return 'method' in given ? { "method (only for atm.http.request)": true } : { ...given, method };
    }

    // A URLSearchParams body is sent as a form, as fetch does: JSON would make "{}" of it
    function __form(options) {
        if (!__SearchParams || !(options.body instanceof __SearchParams)) return options;
        const headers = { ...options.headers };
        if (!Object.keys(headers).some((name) => name.toLowerCase() === 'content-type')) {
            headers['Content-Type'] = 'application/x-www-form-urlencoded;charset=UTF-8';
        }
        return { ...options, body: String(options.body), headers };
    }

    // What JSON can't hold becomes undefined, which the app refuses
    function __json(value) {
        try {
            return JSON.stringify(value);
        } catch (e) {
            return undefined;
        }
    }

    function __response(r) {
        return {
            status: r.status, ok: r.ok, headers: r.headers, text: r.body, json: () => JSON.parse(r.body)
        };
    }

    function __options(options) {
        if (options === undefined) return {};
        if (options !== null && typeof options === 'object' && !Array.isArray(options)) {
            // As if left out, so that the default applies
            return Object.fromEntries(Object.entries(options).filter(([, value]) => value !== undefined));
        }
        return { 'options (must be an object)': true };
    }

    function __freeze(value) {
        if (value && typeof value === 'object') Object.values(value).forEach(__freeze);
        return Object.freeze(value);
    }

    const atm = Object.freeze({
        context: __freeze(typeof __context === 'undefined' ? {} : __context),
        notify: Object.freeze({
            show: (title, options) => __call('notify.show', { text: '', ...__options(options), title }),
            remove: (id) => __call('notify.remove', { id }),
            toast: (text) => __call('notify.toast', { text })
        }),
        alarm: Object.freeze({
            ring: (title, options) => __call('alarm.ring', { text: '', ...__options(options), title })
        }),
        speech: Object.freeze({
            say: (text) => __call('speech.say', { text })
        }),
        ask: Object.freeze({
            choice: (question, options) => __call(
                'ask.choice', { buttons: ['Yes', 'No'], text: '', ...__options(options), question },
                (r) => r.answer ?? null
            ),
            text: (question, options) => __call(
                'ask.text', { text: '', ...__options(options), question }, (r) => r.answer ?? null
            )
        }),
        widget: Object.freeze({
            set: (text) => __call('widget.set', { text }),
            clear: () => __call('widget.set', { text: '' })
        }),
        sound: Object.freeze({
            setVolume: (percent, options) => __call('sound.setVolume', { stream: 'media', ...__options(options), percent }),
            setMode: (mode) => __call('sound.setMode', { mode }),
            setDoNotDisturb: (on) => __call('sound.setDoNotDisturb', { on }),
            getVolume: (options) => __call(
                'sound.getVolume', { stream: 'media', ...__options(options) }, (r) => r.value ?? null
            ),
            getMode: () => __call('sound.getMode', {}, (r) => r.value ?? null),
            getDoNotDisturb: () => __call('sound.getDoNotDisturb', {}, (r) => r.value ?? null)
        }),
        display: Object.freeze({
            setBrightness: (percent) => __call('display.setBrightness', { percent }),
            setTimeout: (seconds) => __call('display.setTimeout', { seconds }),
            setWallpaper: (url, options) => __call('display.setWallpaper', { screen: 'both', ...__options(options), url }),
            getBrightness: () => __call('display.getBrightness', {}, (r) => r.value ?? null),
            getTimeout: () => __call('display.getTimeout', {}, (r) => r.value ?? null)
        }),
        device: Object.freeze({
            info: () => __call('device.info', {}),
            setTorch: (on) => __call('device.setTorch', { on }),
            vibrate: (ms = 300) => __call('device.vibrate', { ms })
        }),
        calendar: Object.freeze({
            events: (options) => __call('calendar.events', { ...__options(options) }, (r) => r.events),
            add: (title, options) => __call('calendar.add', { ...__options(options), title })
        }),
        network: Object.freeze({
            wifiName: () => __call('network.wifiName', {}, (r) => r.value ?? null)
        }),
        media: Object.freeze({
            play: () => __call('media.play', {}),
            pause: () => __call('media.pause', {}),
            next: () => __call('media.next', {}),
            previous: () => __call('media.previous', {}),
            nowPlaying: () => __call('media.nowPlaying', {}, (r) => r.nowPlaying ?? null)
        }),
        apps: Object.freeze({
            open: (name) => __call('apps.open', { name }),
            openUrl: (url) => __call('apps.openUrl', { url })
        }),
        clipboard: Object.freeze({
            copy: (text) => __call('clipboard.copy', { text })
        }),
        routine: Object.freeze({
            run: (routine) => __call('routine.run', { routine })
        }),
        http: Object.freeze({
            request: (url, options) => __call('http.request', { url, opts: __form(__options(options)) }, __response),
            get: (url, options) =>
                __call('http.request', { url, opts: __form(__verb('GET', options)) }, __response),
            post: (url, options) =>
                __call('http.request', { url, opts: __form(__verb('POST', options)) }, __response)
        }),
        base64: Object.freeze({
            encode: (text, options) => __call(
                'base64.encode', { urlSafe: false, ...__options(options), text }, (r) => r.value
            ),
            decode: (data) => __call('base64.decode', { data }, (r) => r.value)
        }),
        crypto: Object.freeze({
            hash: (text, options) => __call(
                'crypto.hash', { algorithm: 'sha256', encoding: 'hex', ...__options(options), text }, (r) => r.value
            ),
            hmac: (message, options) => __call(
                'crypto.hmac',
                { keyEncoding: 'text', algorithm: 'sha256', encoding: 'hex', ...__options(options), message },
                (r) => r.value
            ),
            randomBytes: (count, options) => __call(
                'crypto.randomBytes', { encoding: 'hex', ...__options(options), count }, (r) => r.value
            ),
            randomUUID: () => __call('crypto.randomUUID', {}, (r) => r.value)
        }),
        storage: Object.freeze({
            get: (key, fallback = null) => __call('storage.get', { key }, (r) => {
                if (r.value === undefined) return fallback;
                try {
                    return JSON.parse(r.value);
                } catch (e) {
                    return r.value;
                }
            }),
            set: (key, value) => __call('storage.set', { key, value: __json(value) }),
            delete: (key) => __call('storage.delete', { key }),
            keys: () => __call('storage.keys', {}, (r) => r.keys)
        }),
        time: Object.freeze({
            sleep: (ms) => __call('time.sleep', { ms })
        })
    });

    const __body = (async () => {
""".trimIndent() + "\n"

internal val PREAMBLE_SUFFIX = "\n" + """
    })();
    return __run(__body);
})();""".trimIndent()
