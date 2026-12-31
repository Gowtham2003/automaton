package com.gowthamg.automaton.script

// The JavaScript around every script. It defines `atm`, whose functions ask the app by name over the message
// port. A script can post to the port itself, so nothing here is a check: those are in Kotlin.

internal val PREAMBLE_PREFIX = """
(async () => {
    const __port = await android.getNamedPort("bridge");
    const __pending = {};
    let __nextId = 0;
    let __nextNode = 0;

    __port.onmessage = (event) => {
        const msg = JSON.parse(event.data);
        const call = __pending[msg.id];
        if (!call) return;
        delete __pending[msg.id];
        if (msg.error === undefined) return call.resolve(msg.result);
        const error = new Error(msg.error);
        error.__call = msg.id;
        error.__recorded = msg.recorded;
        if (msg.response) {
            error.status = msg.response.status;
            error.response = __response(msg.response);
        }
        call.reject(error);
    };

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

    // Tells the app when something is waiting for a failure, which it can't see by itself. A promise made by
    // then() that fails with nothing after it is reported too, as the app takes its call to be handled.
    function __track(id, promise, derived) {
        let followed = false;
        let dropped;
        if (derived) {
            promise.catch((error) => Promise.resolve().then(() => {
                if (followed || (error && error.__recorded)) return;
                dropped = __nextNode++;
                const message = String((error && error.message) || error).slice(0, 500);
                const call = error && error.__call !== undefined ? error.__call : -1;
                __post(call, '__dropped', { node: dropped, message });
            }));
        }
        function follow() {
            followed = true;
            // Caught late after all
            if (dropped !== undefined) __post(-1, '__followed', { node: dropped });
        }
        return {
            then(onValue, onError) {
                follow();
                if (onError) __post(id, '__handled', {});
                return __track(id, promise.then(onValue, onError), true);
            },
            catch(onError) { return this.then(undefined, onError); },
            finally(f) {
                follow();
                return __track(id, promise.finally(f), true);
            }
        };
    }

    function __call(method, args, map) {
        const id = __nextId++;
        let promise = new Promise((resolve, reject) => {
            __pending[id] = { resolve, reject };
            __post(id, method, args);
        });
        if (map) promise = promise.then(map);
        promise.catch(() => {});
        return __track(id, promise);
    }

    // For get and post, which have their method in their name. A "method" option is refused like any unknown one.
    function __verb(method, options) {
        const given = __options(options);
        return 'method' in given ? { "method (only for atm.http.request)": true } : { ...given, method };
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
            setDoNotDisturb: (on) => __call('sound.setDoNotDisturb', { on })
        }),
        display: Object.freeze({
            setBrightness: (percent) => __call('display.setBrightness', { percent }),
            setTimeout: (seconds) => __call('display.setTimeout', { seconds }),
            setWallpaper: (url, options) => __call('display.setWallpaper', { screen: 'both', ...__options(options), url })
        }),
        device: Object.freeze({
            info: () => __call('device.info', {}),
            setTorch: (on) => __call('device.setTorch', { on }),
            vibrate: (ms = 300) => __call('device.vibrate', { ms })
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
            request: (url, options) => __call('http.request', { url, opts: __options(options) }, __response),
            get: (url, options) =>
                __call('http.request', { url, opts: __verb('GET', options) }, __response),
            post: (url, options) =>
                __call('http.request', { url, opts: __verb('POST', options) }, __response)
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
            delete: (key) => __call('storage.delete', { key })
        }),
        time: Object.freeze({
            sleep: (ms) => __call('time.sleep', { ms })
        })
    });

    try {
        await (async () => {
""".trimIndent() + "\n"

internal val PREAMBLE_SUFFIX = """
        })();
    } catch (e) {
        if (e && e.__call !== undefined) __post(e.__call, '__uncaught', {});
        // One the app has already recorded would be printed twice
        if (!(e && e.__recorded)) console.error((e && e.message) || String(e));
    } finally {
        __port.postMessage(JSON.stringify({ id: -1, method: '__done', args: {} }));
    }
})();""".trimIndent()
