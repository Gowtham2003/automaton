const { what } = context.settings;
const today = new Date().toDateString();
const saved = JSON.parse(await storage.get('tally') || '{}');
let count = saved.day === today ? saved.count : 0;

// The run at midnight only brings the widget up to date
const tapped = context.data.hour === undefined;
if (tapped) {
  count++;
  await storage.set('tally', JSON.stringify({ day: today, count }));
}

const text = `${what}: ${count}`;
showOnWidget(text);
console.log(text);
if (tapped) toast(text);
