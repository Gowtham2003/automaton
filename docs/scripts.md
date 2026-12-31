# Writing JavaScript for a routine

You can write a routine's whole script, or add a **Run JavaScript** action between its other actions. Both can use the same functions, which are listed in the app under **Help** in the Playground.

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

const info = await getDeviceInfo();
if (info.battery < 20) {
  toast('Battery low, skipping the check');    // the actions below still run
} else {
  const response = await fetch('https://example.com');
  if (response.error) throw new Error(response.error);    // the run fails
  toast(response.ok ? 'The site is up' : 'The site is down');
}
```

With several reasons to skip the rest, a block with a name is easier to read than an `if` inside another. `break` leaves only that block:

```js
check: {
  const info = await getDeviceInfo();
  if (info.battery < 20) break check;
  const response = await fetch('https://example.com');
  if (response.error || !response.ok) break check;
  toast('The site is up');
}
// The actions below still run
```

## Good to know

- Names made with `const` and `let` can only be used inside their own action.
- Placeholders such as `{battery}` only work in the texts of other actions. In code, use `getDeviceInfo()`, `new Date().toLocaleDateString('en-CA')` for `{date}`, or `context.data` for what the trigger provides.
- All actions of a routine run as one script, so Automaton doesn't save one while an action's code has a typing mistake such as a missing bracket. Other mistakes, such as a wrong name, only show when the code runs: tap **Try** to find them and to see what `console.log` prints.
