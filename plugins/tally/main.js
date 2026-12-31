const { what } = atm.context.settings;
const today = new Date().toDateString();
const saved = await atm.storage.get('tally', {});
let count = saved.day === today ? saved.count : 0;

// The runs at midnight and at phone start only bring the widget up to date
const tapped = !['dailyTime', 'start'].includes(atm.context.trigger.type);
if (tapped) {
  count++;
  await atm.storage.set('tally', { day: today, count });
}

const text = `${what.trim() || 'Count'}: ${count}`;
atm.widget.set(text);
console.log(text);
if (tapped) atm.notify.toast(text);
