const { above, below } = atm.context.settings;
const from = atm.context.settings.from.trim().toUpperCase();
const to = atm.context.settings.to.trim().toUpperCase();

async function getJson(url) {
  // The phone may still be connecting when the alarm wakes it
  const response = await atm.http.get(url, { attempts: 3, throwOnError: false });
  if (!response.ok) throw new Error(`The rate service answered ${response.status}`);
  return response.json();
}

// Always through dollars: the service's direct rates for rarely traded pairs can be far off
const { rates } = (await getJson('https://api.coinbase.com/v2/exchange-rates?currency=USD')).data;
for (const code of [from, to]) {
  if (!Object.hasOwn(rates, code)) throw new Error(`No currency called "${code}" was found`);
}
const price = Number(rates[to]) / Number(rates[from]);
if (!Number.isFinite(price)) throw new Error(`There is no price for ${from} in ${to}`);

// 4,583,120 but 92.88 and 0.00002026
const text = price.toLocaleString('en-US', price >= 1000 ? { maximumFractionDigits: 0 }
  : price >= 1 ? { minimumFractionDigits: 2, maximumFractionDigits: 2 }
  : { maximumSignificantDigits: 4 });

console.log(`1 ${from} = ${text} ${to}`);
atm.widget.set(`1 ${from} = ${text} ${to}`);
if (atm.context.trigger.type === 'manual') atm.notify.toast(`1 ${from} = ${text} ${to}`);

// Notify once when a limit is passed, and again only after the price has gone back
const zone = above > 0 && price > above ? 'above' : below > 0 && price < below ? 'below' : '';
const key = [from, to, above, below, zone].join('/');
if (key !== await atm.storage.get('zone')) {
  await atm.storage.set('zone', key);
  if (zone) {
    atm.notify.show(`${from} is ${zone} ${zone === 'above' ? above : below} ${to}`, { text: `1 ${from} = ${text} ${to}` });
  }
}
