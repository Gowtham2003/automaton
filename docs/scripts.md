# Writing JavaScript for a routine

You can write a routine's whole script, or add a **Run JavaScript** action between its other actions. Both can use the same functions, described in [the script API](script-api.md) and listed in the app under **Help** in the Playground.

## Stop the routine, or skip only a part

In a Run JavaScript action, you decide what happens to the actions below it:

| To | Use | Actions below | The run |
|---|---|---|---|
| Stop the routine | `return` | don't run | succeeds |
| Skip a part of this code | `if` and `else` | run | succeeds |
| Stop because something went wrong | `throw new Error('…')` | don't run | fails, with your message |

One action can do all of these:

```js
if (new Date().getDay() === 0) return;    // Sunday: stop the routine

const info = await atm.device.info();
if (info.battery < 20) {
  atm.notify.toast('Battery low, skipping the check');    // the actions below still run
} else {
  // Without an answer, this throws and the run fails
  const response = await atm.http.get('https://example.com', { throwOnError: false });
  atm.notify.toast(response.ok ? 'The site is up' : 'The site is down');
}
```

With several reasons to skip the rest, a block with a name is easier to read than an `if` inside another. `break` leaves only that block:

```js
check: {
  const info = await atm.device.info();
  if (info.battery < 20) break check;
  const response = await atm.http.get('https://example.com', { throwOnError: false });
  if (!response.ok) break check;
  atm.notify.toast('The site is up');
}
// The actions below still run
```

## When something fails

A function that can't do what you ask throws an error, which fails the run unless you catch it:

```js
try {
  await atm.http.post('https://example.com/log', { json: { level: 5 } });
} catch (e) {
  console.log(e.message);    // the run goes on, with a warning in its output
}
```

[`atm.d.ts`](atm.d.ts) lists every function, for an editor that reads TypeScript types.

## Good to know

- The run waits for calls and sleeps still open, even without `await` and after `return`. See [when a run ends](script-api.md#when-a-run-ends).
- Names made with `const` and `let` can only be used inside their own action.
- Placeholders such as `{battery}` only work in the texts of other actions. In code, use `atm.device.info()`, `new Date().toLocaleDateString('en-CA')` for `{date}`, or `atm.context.trigger` for what the trigger provides.
- All actions of a routine run as one script, so Automaton doesn't save one while an action's code has a typing mistake such as a missing bracket. Other mistakes, such as a wrong name, only show when the code runs: tap **Try** to find them and to see what `console.log` prints.
