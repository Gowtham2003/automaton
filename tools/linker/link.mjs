// Joins the files of a plugin into the one script a routine stores: each imported file becomes a function that
// returns its exports, and main, which may await and return, comes last. docs/automation-format.md has the rules.

const RESERVED = ['__modules', '__default'];

class Refusal extends Error {}

const refuse = (path, node, message) => {
    throw new Refusal(`${path}${node ? ` line ${node.loc.start.line}` : ''}: ${message}`);
};

const nameOf = (node) => (node.type === 'Literal' ? node.value : node.name);

const isModuleStatement = (node) => node.type === 'ImportDeclaration' || node.type.startsWith('Export');

/** The names a declaration's pattern binds. */
function bound(pattern) {
    switch (pattern.type) {
        case 'Identifier': return [pattern.name];
        case 'ObjectPattern': return pattern.properties.flatMap((p) => bound(p.value ?? p.argument));
        case 'ArrayPattern': return pattern.elements.flatMap((e) => (e ? bound(e) : []));
        case 'AssignmentPattern': return bound(pattern.left);
        default: return bound(pattern.argument);  // RestElement
    }
}

/** Refuses, anywhere in the file, what the joined script can't have. */
function check(path, node) {
    if (node.type === 'ImportExpression') refuse(path, node, "import() isn't supported");
    if (node.type === 'MetaProperty' && node.meta.name === 'import') refuse(path, node, "import.meta isn't supported");
    for (const value of Object.values(node)) {
        for (const child of Array.isArray(value) ? value : [value]) {
            if (typeof child?.type === 'string') check(path, child);
        }
    }
}

function checkNames(path, node) {
    if (node.type === 'Identifier' && RESERVED.includes(node.name)) {
        refuse(path, node, `the name ${node.name} is taken by Automaton; use another`);
    }
    for (const value of Object.values(node)) {
        for (const child of Array.isArray(value) ? value : [value]) {
            if (typeof child?.type === 'string') checkNames(path, child);
        }
    }
}

/** The file [specifier] names, seen from the file [from]. */
function resolve(files, from, node) {
    const specifier = node.value;
    const no = (why) => refuse(from, node, `"${specifier}" ${why}`);
    if (!specifier.startsWith('./') && !specifier.startsWith('../')) no('must start with ./ or ../');
    const path = from.split('/').slice(0, -1);
    for (const part of specifier.split('/')) {
        if (part === '..') {
            if (!path.length) no('is outside the package');
            path.pop();
        } else if (part !== '.') {
            path.push(part);
        }
    }
    const found = path.join('/');
    if (!found.endsWith('.js')) no('needs the .js extension');
    if (!Object.hasOwn(files, found)) no('is not in the package');
    if (files[found] === null) no("isn't UTF-8 text");
    return found;
}

export function linkModules(request, acorn) {
    try {
        return JSON.stringify(link(JSON.parse(request), acorn));
    } catch (e) {
        if (!(e instanceof Refusal)) throw e;
        return JSON.stringify({ error: e.message });
    }
}

function link({ main, files }, { parse, tokenizer }) {
    const modules = [];  // Wrapped files, each after what it imports
    // Path to the names it exports, each with the binding it comes from, or null if export * gives it two
    const exported = new Map();
    const chain = [];

    /** Whether [source] is a plain script, such as one with sloppy-mode code, that was never meant as a module. */
    function isScript(source) {
        const options = { ecmaVersion: 'latest', allowReturnOutsideFunction: true, allowAwaitOutsideFunction: true };
        try {
            parse(source, options);
            return true;
        } catch {
            // It may just have a mistake: then only an import or export in its code, not in text, makes it a module
            let before;
            try {
                for (const token of tokenizer(source, options)) {
                    const word = token.type.keyword;
                    if ((word === 'import' || word === 'export') && before !== '.') return false;
                    before = token.type.label;
                }
            } catch {
                // Nothing after what can't be read can tell
            }
            return true;
        }
    }

    function read(path) {
        const source = files[path].replace(/^\uFEFF/, '').replace(/^#!.*/, '');
        const options = {
            ecmaVersion: 'latest', sourceType: 'module', locations: true,
            allowReturnOutsideFunction: path === main
        };
        try {
            return { source, body: parse(source, options).body };
        } catch (e) {
            if (!e.loc) throw e;
            if (path === main && isScript(source)) return null;
            return refuse(path, { loc: { start: e.loc } }, e.message.replace(/ \(\d+:\d+\)$/, ''));
        }
    }

    function load(path) {
        if (chain.includes(path)) {
            refuse(path, null, `imports that form a cycle: ${[...chain.slice(chain.indexOf(path)), path].join(' → ')}`);
        }
        if (path !== main && exported.has(path)) return;
        chain.push(path);
        const parsed = read(path);
        if (parsed) {
            const code = rewrite(path, parsed);
            if (path !== main) modules.push(wrap(path, code));
            else if (!parsed.body.some(isModuleStatement)) code.unchanged = true;
            chain.pop();
            return code;
        }
        chain.pop();
        return { unchanged: true };
    }

    function wrap(path, { imports, body, exports }) {
        // Assigned rather than returned: an awaited object with an export named then is taken for a promise
        return `await (async () => { 'use strict'; ${imports}\n${body}\n` +
            `__modules[${JSON.stringify(path)}] = Object.freeze({ ${exports.join(', ')} }); })();\n`;
    }

    /** [path]'s code without its import and export syntax, loading what it imports. */
    function rewrite(path, { source, body }) {
        body.forEach((node) => check(path, node));
        const imports = [];
        const stars = [];
        const names = new Map();  // Exported name to the expression it has
        const origins = new Map();  // Exported name to its binding, or to the local name that has it
        const imported = new Map();  // Local name of an import to its binding
        const edits = [];  // [start, end, text]

        const from = (node) => {
            const target = resolve(files, path, node);
            load(target);
            return target;
        };
        const module = (target) => `__modules[${JSON.stringify(target)}]`;
        const need = (target, node, name) => {
            if (!exported.get(target).has(name)) refuse(path, node, `${target} has no export named ${name}`);
            if (exported.get(target).get(name) === null) {
                refuse(path, node, `${name} is exported by more than one export * in ${target}`);
            }
        };

        for (const node of body) {
            if (node.type === 'ImportDeclaration') {
                const target = from(node.source);
                const picked = [];
                for (const s of node.specifiers) {
                    if (s.type === 'ImportNamespaceSpecifier') {
                        imports.push(`const ${s.local.name} = ${module(target)};`);
                        imported.set(s.local.name, `namespace ${target}`);
                        continue;
                    }
                    const name = s.type === 'ImportDefaultSpecifier' ? 'default' : nameOf(s.imported);
                    need(target, s, name);
                    imported.set(s.local.name, exported.get(target).get(name));
                    picked.push(`${JSON.stringify(name)}: ${s.local.name}`);
                }
                if (picked.length) imports.push(`const {${picked.join(', ')}} = ${module(target)};`);
                edits.push([node.start, node.end, ';']);
            } else if (node.type === 'ExportAllDeclaration') {
                const target = from(node.source);
                if (node.exported) {
                    names.set(nameOf(node.exported), module(target));
                    origins.set(nameOf(node.exported), { binding: `namespace ${target}` });
                } else stars.push(target);
                edits.push([node.start, node.end, ';']);
            } else if (node.type === 'ExportDefaultDeclaration') {
                const named = node.declaration.id?.name;
                const declares = /Declaration$/.test(node.declaration.type);
                // The declaration's own range leaves out parentheses around it, so only the keywords are replaced
                const keywords = source.slice(node.start).match(/^export(?:\s|\/\*[\s\S]*?\*\/|\/\/.*[\r\n\u2028\u2029])+default/)[0];
                names.set('default', declares && named ? named : '__default');
                origins.set('default', { binding: `${path} default` });
                if (declares && named) {
                    edits.push([node.start, node.start + keywords.length, '']);
                } else {
                    edits.push([node.start, node.start + keywords.length, 'const __default =']);
                    edits.push([node.end, node.end, ';']);
                }
            } else if (node.type === 'ExportNamedDeclaration') {
                if (node.declaration) {
                    const declared = node.declaration.declarations?.flatMap((d) => bound(d.id)) ??
                        [node.declaration.id.name];
                    declared.forEach((name) => {
                        names.set(name, name);
                        origins.set(name, { local: name });
                    });
                    edits.push([node.start, node.declaration.start, '']);
                } else {
                    const target = node.source && from(node.source);
                    for (const s of node.specifiers) {
                        const local = nameOf(s.local);
                        if (target) need(target, s, local);
                        names.set(nameOf(s.exported),
                            target ? `${module(target)}[${JSON.stringify(local)}]` : local);
                        origins.set(nameOf(s.exported),
                            target ? { binding: exported.get(target).get(local) } : { local });
                    }
                    edits.push([node.start, node.end, ';']);
                }
            }
        }

        // A script without any of this keeps its text, and may use the names
        if (path !== main || edits.length) body.forEach((node) => checkNames(path, node));

        const all = new Map();
        const starred = new Map();  // Name to the file it can be read from, for those export * gives
        for (const target of stars) {
            for (const [name, binding] of exported.get(target)) {
                if (name === 'default' || names.has(name)) continue;
                if (all.has(name) && all.get(name) !== binding) all.set(name, null);
                else all.set(name, binding);
                starred.set(name, target);
            }
        }
        // Only now, as an import may follow the export of what it imports
        for (const [name, { local, binding }] of origins) {
            all.set(name, local === undefined ? binding : imported.get(local) ?? `${path} ${local}`);
        }
        exported.set(path, all);

        let code = source;
        for (const [start, end, text] of edits.sort((a, b) => b[0] - a[0] || b[1] - a[1])) {
            code = code.slice(0, start) + text + code.slice(end);
        }
        return {
            imports: imports.join(' '),
            body: code,
            exports: [
                ...[...starred].filter(([name]) => all.get(name) !== null)
                    .map(([name, target]) => [name, `${module(target)}[${JSON.stringify(name)}]`]),
                ...names
            ].map(([name, value]) => `${JSON.stringify(name)}: ${value}`)
        };
    }

    const code = load(main);
    const used = [...exported.keys()].filter((path) => path !== main);
    if (code.unchanged) return { script: files[main], used };
    const start = modules.length ? `const __modules = {};\n${modules.join('')}` : '';
    const imports = code.imports ? `${code.imports}\n` : '';
    // With files to keep apart, main gets a function of its own too, so that they don't see its names
    const script = modules.length ? `${start}return await (async () => {\n${imports}${code.body}\n})();` : imports + code.body;
    return { script, used };
}
