const { what } = atm.context.settings;
const date = atm.context.settings.date.trim();

const [, year, month, day] = (date.match(/^(\d{4})-(\d{1,2})-(\d{1,2})$/) || []).map(Number);
// Counted in UTC, where every day is as long as any other
const then = new Date(Date.UTC(year, month - 1, day));
if (then.getUTCMonth() !== month - 1) throw new Error(`"${date}" isn't a date like 2027-03-14`);

const now = new Date();
const days = Math.round((then - Date.UTC(now.getFullYear(), now.getMonth(), now.getDate())) / 86400000);
const count = n => `${n} ${n === 1 ? 'day' : 'days'}`;
const text = days > 0 ? `${count(days)} to ${what}` : days === 0 ? `${what} is today` : `${what} was ${count(-days)} ago`;

atm.widget.set(text);
console.log(text);
if (atm.context.trigger.type === 'manual') atm.notify.toast(text);
