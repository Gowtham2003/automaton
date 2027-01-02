// Makes app/src/main/assets/linker.js, which joins the files of a plugin that has several:
//     npm ci --ignore-scripts && npm test && node build.mjs
// Then run the instrumented test LinkerTest. To update Acorn, change its version in package.json first, with
// npm install --ignore-scripts.
import { copyFile, readFile, writeFile } from 'node:fs/promises';

const here = (path) => new URL(path, import.meta.url);
const read = (path) => readFile(here(path), 'utf8');
const assets = here('../../app/src/main/assets/');
const { version } = JSON.parse(await read('node_modules/acorn/package.json'));

const source = (await read('link.mjs')).replace('export function linkModules', 'function link$request');

await writeFile(new URL('linker.js', assets), `// Generated from tools/linker/link.mjs and Acorn ${version} (MIT, see licenses/acorn-MIT.txt).
// Don't edit. To make it again: cd tools/linker && npm ci --ignore-scripts && node build.mjs
${await read('node_modules/acorn/dist/acorn.js')}
(() => {
${source}
globalThis.linkModules = (request) => link$request(request, acorn.parse);
})();
// The sandbox takes only text as the result
'';
`);
await copyFile(here('node_modules/acorn/LICENSE'), new URL('licenses/acorn-MIT.txt', assets));
