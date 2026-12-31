const { what } = atm.context.settings;
const today = new Date().toDateString();
const saved = await atm.storage.get('tally', {});
let count = saved.day === today ? saved.count : 0;

// The run at midnight only brings the widget up to date
const tapped = atm.context.trigger.type !== 'dailyTime';
if (tapped) {
  count++;
  await atm.storage.set('tally', { day: today, count });
}

const text = `${what}: ${count}`;
atm.widget.set(text);
console.log(text);
if (tapped) atm.notify.toast(text);
