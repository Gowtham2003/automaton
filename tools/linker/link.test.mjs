import assert from 'node:assert/strict';
import { test } from 'node:test';
import * as acorn from 'acorn';
import { linkModules } from './link.mjs';

const AsyncFunction = (async () => {}).constructor;

const link = (files) => JSON.parse(linkModules(JSON.stringify({ main: 'main.js', files }), acorn));

const run = (files) => {
    const reply = link(files);
    assert.equal(reply.error, undefined);
    return new AsyncFunction(reply.script)();
};

const refuses = (files, error) => assert.match(link(files).error ?? 'no error', error);

test('named, default, namespace and renamed imports', async () => {
    assert.equal(await run({
        'main.js': "import d, {a as b} from './lib/x.js';\nimport * as ns from './lib/x.js';\nreturn [d, b, ns.a].join();",
        'lib/x.js': 'export const a = 2;\nexport default 1',
    }), '1,2,2');
});

test('re-exports and paths between helpers', async () => {
    assert.equal(await run({
        'main.js': "import {f, g, ns} from './lib/index.js';\nreturn f() + g + ns.v;",
        'lib/index.js': "export * from './f.js';\nexport {v as g} from '../top.js';\nexport * as ns from '../top.js';",
        'lib/f.js': "export function f() { return 'a' }\nexport default 'no'",
        'top.js': "export const v = 'b';",
    }), 'abb');
});

test('every kind of export', async () => {
    assert.equal(await run({
        'main.js': "import d, {a, b, c, K, q as r} from './a.js';\nreturn [d(), a, b, c, new K().n, r].join();",
        'a.js': 'export const [a, {b, ...c}] = [1, {b: 2, z: 3}];\nexport class K { n = 4 }\n' +
            "const p = 5;\nexport {p as q};\nexport default /* why */ function named() { return 'd' }",
    }), 'd,1,2,[object Object],4,5');
});

test('imports are hoisted and top-level await works', async () => {
    assert.equal(await run({
        'main.js': "const r = n + 1;\nimport {n} from './a.js';\nreturn r;",
        'a.js': 'export const n = await Promise.resolve(1)',
    }), 2);
});

test('anonymous default followed by a parenthesis', async () => {
    assert.equal(await run({
        'main.js': "import f from './a.js';\nreturn f();",
        'a.js': 'export default function () { return 3 }\n(1)',
    }), 3);
});

test('lists the imported files', () => {
    assert.deepEqual(link({ 'main.js': "import './a.js'", 'a.js': '', 'b.js': '' }).used, ['a.js']);
});

test('a main that only exports is rewritten', async () => {
    assert.equal(await run({ 'main.js': 'export const a = 1;\nreturn a;' }), 1);
});

test('no imports leaves the script alone', () => {
    for (const main of ['// export later\nwith (Math) console.log(PI)', "const __default = 'export'", 'const = 1']) {
        assert.deepEqual(link({ 'main.js': main }), { script: main, used: [] });
    }
});

test('BOM, CRLF and a hashbang', async () => {
    assert.equal(await run({
        'main.js': "\uFEFF#!/usr/bin/env node\r\nimport {a} from './a.js';\r\nreturn a;\r\n",
        'a.js': '\uFEFFexport const a = 1;\r\n',
    }), 1);
});

test('refuses what it cannot link', () => {
    refuses({ 'main.js': "import './no.js'" }, /^main\.js line 1: .*no\.js.*not in the package/);
    refuses({ 'main.js': "import '../x.js'" }, /outside the package/);
    refuses({ 'main.js': "import 'nanoid'" }, /must start with \.\/ or \.\.\//);
    refuses({ 'main.js': "import './a'", 'a.js': '' }, /\.js/);
    refuses({ 'main.js': "import './a.js'", 'a.js': "import './b.js'", 'b.js': "import './a.js'" },
        /cycle: a\.js → b\.js → a\.js/);
    refuses({ 'main.js': "import './a.js'", 'a.js': 'const = 1' }, /^a\.js line 1: /);
    refuses({ 'main.js': "import './a.js'\nconst = 1", 'a.js': '' }, /^main\.js line 2: /);
    refuses({ 'main.js': "import {nope} from './a.js'", 'a.js': '' }, /a\.js has no export named nope/);
    refuses({ 'main.js': "import d from './a.js'", 'a.js': '' }, /a\.js has no export named default/);
    refuses({ 'main.js': "export {nope} from './a.js'", 'a.js': '' }, /a\.js has no export named nope/);
    refuses({ 'main.js': "await import('./a.js')", 'a.js': '' }, /import\(\) isn't supported/);
    refuses({ 'main.js': 'console.log(import.meta.url)' }, /import\.meta isn't supported/);
    refuses({ 'main.js': "import './a.js'", 'a.js': 'return' }, /^a\.js line 1: /);
    refuses({ 'main.js': "import './a.js'\nconst __modules = 1", 'a.js': '' }, /__modules/);
    refuses({ 'main.js': "import './a.js'", 'a.js': 'let __default' }, /__default/);
});

test('a sloppy script with import or export at the start of a line stays as it is', () => {
    for (const main of [
        '/*\nexport your data first\n*/\nvar o = 010; return o',
        'const s = `\nimport this\n`;\nwith (Math) return PI',
        '// export\nvar o = 010; await o',
    ]) {
        assert.deepEqual(link({ 'main.js': main }), { script: main, used: [] });
    }
});

test('a mistake is reported in a file whose import is not at the start of a line', () => {
    refuses({ 'main.js': "'use strict'; import {a} from './a.js'; const = 1", 'a.js': 'export const a = 1' },
        /^main\.js line 1: /);
    refuses({ 'main.js': "/* x */ import {a} from './a.js'; var o = 010;", 'a.js': 'export const a = 1' },
        /^main\.js line 1: /);
});

test("main's names don't reach the imported files", async () => {
    assert.equal(await run({
        'main.js': "import {host, Map} from './a.js';\nconst URL = 'https://x.y/z';\nfunction parseInt() {}\n" +
            'return host(URL) + new Map + (await 1);',
        'a.js': 'const u = new URL("https://a.b");\nexport const host = (s) => parseInt("1") + new URL(s).host;\n' +
            'export class Map { toString() { return u.host } }',
    }), '1x.ya.b1');
});

test('a comment between export and default, with CRLF', async () => {
    assert.equal(await run({
        'main.js': "import d from './a.js';\r\nreturn d;",
        'a.js': 'export // why\r\ndefault 3\r\n',
    }), 3);
});

test('a file that exports then', async () => {
    assert.equal(await run({
        'main.js': "import * as ns from './a.js';\nreturn typeof ns.then;",
        'a.js': 'export function then() {}',
    }), 'function');
});

test('a name from two export * is ambiguous', async () => {
    const files = {
        'index.js': "export * from './a.js';\nexport * from './b.js';",
        'a.js': 'export const x = 1, y = 2',
        'b.js': 'export const x = 3',
    };
    refuses({ ...files, 'main.js': "import {x} from './index.js'" }, /more than one export \* in index\.js/);
    assert.equal(await run({ ...files, 'main.js': "import * as ns from './index.js';\nreturn Object.keys(ns).join();" }),
        'y');
});

test('the same export reached twice through export * is not ambiguous', async () => {
    assert.equal(await run({
        'main.js': "import {x} from './index.js';\nreturn x;",
        'index.js': "export * from './a.js';\nexport * from './b.js';",
        'a.js': "export * from './x.js'",
        'b.js': "export {x};\nimport {x} from './x.js';",
        'x.js': 'export const x = 1',
    }), 1);
});

test('a file that is not text', () => {
    refuses({ 'main.js': "import './a.js'", 'a.js': null }, /isn't UTF-8 text/);
    assert.deepEqual(link({ 'main.js': 'run()', 'a.js': null }).used, []);
});
