// Makes app/src/main/assets/web-apis.js, which gives scripts URL, URLSearchParams, atob and btoa:
//     npm ci --ignore-scripts && node build.mjs
// To update core-js, change both versions in package.json, run npm install --ignore-scripts and build.mjs, then the
// instrumented tests WebApisTest and WebPlatformUrlTest. A new global also goes in WEB_API_NAMES (script/WebApis.kt).
import { copyFile, readFile, writeFile } from 'node:fs/promises';
import builder from 'core-js-builder';

const modules = [
    'web.url',
    'web.url-search-params',
    'web.url.can-parse',
    'web.url.parse',
    'web.url.to-json',
    'web.atob',
    'web.btoa',
    'web.dom-exception.constructor'
];
const assets = new URL('../../app/src/main/assets/', import.meta.url);
const { version } = JSON.parse(await readFile(new URL('node_modules/core-js/package.json', import.meta.url)));

// No targets: a browser's list would leave out what it has and the sandbox doesn't
const bundle = await builder({ modules, format: 'bundle' });

await writeFile(new URL('web-apis.js', assets), `// Generated from core-js ${version} (MIT, see licenses/core-js-MIT.txt). Don't edit. To make it again:
// cd tools/web-apis && npm ci --ignore-scripts && node build.mjs
// core-js replaces this to make its functions look built in, so it is put back
{
const toString = Function.prototype.toString;
${bundle}
Function.prototype.toString = toString;
delete globalThis['__core-js_shared__'];
}
// The sandbox takes only text as the result
'';
`);
await copyFile(new URL('node_modules/core-js/LICENSE', import.meta.url), new URL('licenses/core-js-MIT.txt', assets));
