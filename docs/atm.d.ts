/**
 * The script API of Automaton, for editors and tools. Scripts are JavaScript; these types only describe `atm`.
 * Version 1 (the manifest's "minApi").
 *
 * A call that fails rejects. An error that is caught only leaves a warning in the output, except for a missing
 * permission, a passed limit and an unknown function, which fail the run either way. Commands, which give nothing
 * back, don't need to be awaited: a failure nothing catches still fails the run. Do await your own async functions
 * and Promise.all: without it, a failure inside one is only a warning, or isn't reported.
 *
 * A run ends when nothing can happen any more, as in Node and Bun: calls, sleeps and questions nobody awaits are
 * waited for, and their callbacks run. It can take 5 minutes.
 */
declare namespace atm {
    /** What this run is about. It can't be changed. */
    const context: {
        readonly trigger: Trigger;
        /** The values of a plugin's settings. */
        readonly settings: Readonly<Record<string, string | number | boolean>>;
        /** Whether Automaton was open when the script started. */
        readonly appOpen: boolean;
    };

    /** Times are in milliseconds since 1970. What has no value is left out. */
    interface Started<T extends string> {
        readonly type: T;
        /** The trigger in words, as Activity shows it. */
        readonly label: string;
        readonly time: number;
        /** When a timed or calendar trigger was due. */
        readonly scheduledTime?: number;
    }

    interface Connection<T extends string> extends Started<T> {
        readonly connected: boolean;
    }

    type Trigger =
        | Started<"manual">
        | Started<"routine">
        | Started<"start">
        | Started<"share"> & { readonly text: string; readonly url?: string; readonly title?: string }
        | Connection<"network"> & { readonly network: "wifi" | "cellular" | "other" | "none" }
        | Connection<"wifi"> & { readonly name?: string }
        | Connection<"bluetooth"> & { readonly name?: string }
        | Connection<"headphones">
        | Connection<"vpn">
        | Connection<"usb"> & { readonly name?: string; readonly vendorId: number; readonly productId: number }
        | Connection<"charger"> & { readonly level: number; readonly source?: "ac" | "usb" | "wireless" | "dock" }
        | Started<"battery"> & { readonly level: number; readonly threshold: number; readonly direction: "below" | "above" }
        | Started<"screen"> & { readonly state: "on" | "off" | "unlocked" }
        | Started<"nfc"> & { readonly name?: string }
        | Started<"notification"> & {
              readonly appName?: string;
              readonly packageName?: string;
              readonly title?: string;
              readonly text?: string;
          }
        | Started<"sms"> & { readonly sender?: string; readonly text?: string }
        | Started<"dailyTime"> & { readonly hour: number; readonly minute: number }
        | Started<"interval"> & { readonly intervalMinutes: number }
        | Started<"sun"> & { readonly sunEvent: "sunrise" | "sunset"; readonly offsetMinutes: number; readonly sunTime?: number }
        | Started<"calendar"> & {
              readonly on: "start" | "end";
              /** Negative is early. */
              readonly offsetMinutes: number;
              readonly title?: string;
              readonly location?: string;
              readonly startTime?: number;
              readonly endTime?: number;
          };

    namespace notify {
        /**
         * With an `id`, replaces the routine's notification that has the same one, without sounding again.
         * Tapping it opens `url`, or Automaton without one. In a plugin, `url` also needs the "open" permission.
         */
        function show(title: string, options?: { text?: string; id?: string; url?: string | URL }): Promise<void>;
        /** Removes the routine's notification with this `id`, if there is one. */
        function remove(id: string): Promise<void>;
        function toast(text: string): Promise<void>;
    }
    namespace alarm {
        function ring(title: string, options?: { text?: string }): Promise<void>;
    }
    namespace speech {
        function say(text: string): Promise<void>;
    }
    namespace ask {
        function choice(question: string, options?: { buttons?: string[]; text?: string }): Promise<string | null>;
        function text(question: string, options?: { text?: string }): Promise<string | null>;
    }
    namespace widget {
        function set(text: string): Promise<void>;
        function clear(): Promise<void>;
    }
    namespace sound {
        function setVolume(percent: number, options?: { stream?: "media" | "ring" | "notification" | "alarm" }): Promise<void>;
        function setMode(mode: "silent" | "vibrate" | "normal"): Promise<void>;
        function setDoNotDisturb(on: boolean): Promise<void>;
        /** From 0 to 100. */
        function getVolume(options?: { stream?: "media" | "ring" | "notification" | "alarm" }): Promise<number>;
        function getMode(): Promise<"silent" | "vibrate" | "normal">;
        /** On Android 15+, passing true back to setDoNotDisturb can leave it on after the user's own is off. */
        function getDoNotDisturb(): Promise<boolean>;
    }
    namespace display {
        function setBrightness(percent: number | "auto"): Promise<void>;
        function setTimeout(seconds: number): Promise<void>;
        function setWallpaper(url: string | URL, options?: { screen?: "both" | "home" | "lock" }): Promise<void>;
        /** From 0 to 100, or "auto". */
        function getBrightness(): Promise<number | "auto">;
        /** In seconds. */
        function getTimeout(): Promise<number>;
    }
    namespace device {
        function info(): Promise<{
            battery: number;
            network: "wifi" | "cellular" | "other" | "none";
            /** Plugged in, even if the battery is full. */
            charging: boolean;
            /** Left out when unplugged. */
            powerSource?: "ac" | "usb" | "wireless" | "dock";
            screenOn: boolean;
            headphones: boolean;
            vpn: boolean;
        }>;
        function setTorch(on: boolean): Promise<void>;
        function vibrate(ms?: number): Promise<void>;
    }
    namespace calendar {
        /** An event. Times are in milliseconds since 1970; an all-day one starts and ends at local midnight. */
        interface Event {
            title: string;
            startTime: number;
            endTime: number;
            location: string;
            allDay: boolean;
            /** The name of its calendar. */
            calendar: string;
        }
        /** Going on now or starting in the next 24 hours, or [hours], up to 744. Without cancelled and declined ones. */
        function events(options?: { hours?: number }): Promise<Event[]>;
        /** Adds to the main calendar, or the one named. One hour long without an endTime. Up to 5 a run. */
        function add(title: string, options: {
            startTime: number;
            endTime?: number;
            location?: string;
            /** The event's description. */
            text?: string;
            calendar?: string;
            allDay?: boolean;
        }): Promise<void>;
    }
    namespace network {
        /** Null without Wi-Fi, or when it can't be read. Needs location access. */
        function wifiName(): Promise<string | null>;
    }
    namespace media {
        function play(): Promise<void>;
        function pause(): Promise<void>;
        function next(): Promise<void>;
        function previous(): Promise<void>;
        function nowPlaying(): Promise<{ app: string; title: string; artist: string; playing: boolean } | null>;
    }
    namespace apps {
        function open(name: string): Promise<void>;
        function openUrl(url: string | URL): Promise<void>;
    }
    namespace clipboard {
        function copy(text: string): Promise<void>;
    }
    namespace routine {
        function run(routine: string): Promise<void>;
    }
    namespace http {
        interface Options {
            headers?: Record<string, string>;
            /** Text, a URLSearchParams sent as a form, or an object sent as JSON text. */
            body?: string | object;
            /** Sent as JSON, instead of body. */
            json?: unknown;
            /** "manual" returns a redirect instead of following it. */
            redirect?: "follow" | "manual";
            /** Up to 5, 10 seconds apart, only while nothing answers. */
            attempts?: number;
            /** Whether an answer of 400 or more is an error, which it is unless this is false. */
            throwOnError?: boolean;
        }
        interface Response {
            status: number;
            ok: boolean;
            /** Names in lower case. */
            headers: Record<string, string>;
            text: string;
            json(): any;
        }
        /** The error for an answer of 400 or more. */
        interface StatusError extends Error {
            status: number;
            response: Response;
        }
        function request(url: string | URL, options?: Options & { method?: string }): Promise<Response>;
        function get(url: string | URL, options?: Options): Promise<Response>;
        function post(url: string | URL, options?: Options): Promise<Response>;
    }
    /** Text, data and keys can be up to 1,000,000 characters. */
    namespace base64 {
        /** Of the text as UTF-8. With urlSafe, "-" and "_" are used, without padding. */
        function encode(text: string, options?: { urlSafe?: boolean }): Promise<string>;
        /** Takes both alphabets, with or without padding, and ignores line breaks and spaces. */
        function decode(data: string): Promise<string>;
    }
    /** Text, messages and keys can be up to 1,000,000 characters. */
    namespace crypto {
        type Encoding = "hex" | "base64" | "base64url";
        /** The digest of the text as UTF-8. "sha256" in "hex" if left out. */
        function hash(text: string, options?: { algorithm?: "sha256" | "sha1" | "sha512" | "md5"; encoding?: Encoding }): Promise<string>;
        /** The HMAC signature of the message as UTF-8. "sha256" in "hex" if left out. */
        function hmac(message: string, options: {
            key: string;
            /** How the key is written, "text" if left out. "base64" takes both alphabets. */
            keyEncoding?: "text" | "hex" | "base64";
            algorithm?: "sha256" | "sha1" | "sha512";
            encoding?: Encoding;
        }): Promise<string>;
        /** Secure random bytes, 1 to 1024 of them, in "hex" if left out. */
        function randomBytes(count: number, options?: { encoding?: Encoding }): Promise<string>;
        /** A random version 4 UUID. */
        function randomUUID(): Promise<string>;
    }
    namespace storage {
        /** The saved value, else the fallback, else null. */
        function get(key: string, fallback?: unknown): Promise<any>;
        function set(key: string, value: unknown): Promise<void>;
        // "delete" is a reserved word, so it is declared under another name
        function remove(key: string): Promise<void>;
        /** The saved keys, sorted. */
        function keys(): Promise<string[]>;
        export { get, set, remove as delete, keys };
    }
    namespace time {
        function sleep(ms: number): Promise<void>;
    }
}
