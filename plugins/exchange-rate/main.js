const { above, below } = context.settings;
const from = context.settings.from.trim().toUpperCase();
const to = context.settings.to.trim().toUpperCase();

async function getJson(url) {
  let response;
  // The phone may still be connecting when the alarm wakes it
  for (let attempt = 0; attempt < 3; attempt++) {
    if (attempt > 0) await sleep(10000);
    response = await fetch(url);
    if (!response.error) break;
  }
  if (response.error) throw new Error(response.error);
  if (!response.ok) throw new Error(`The rate service answered ${response.status}`);
  return JSON.parse(response.body);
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
showOnWidget(`1 ${from} = ${text} ${to}`);
if (context.event === 'manual') toast(`1 ${from} = ${text} ${to}`);

// Notify once when a limit is passed, and again only after the price has gone back
const zone = above > 0 && price > above ? 'above' : below > 0 && price < below ? 'below' : '';
const key = [from, to, above, below, zone].join('/');
if (key !== await storage.get('zone')) {
  await storage.set('zone', key);
  if (zone) notify(`${from} is ${zone} ${zone === 'above' ? above : below} ${to}`, `1 ${from} = ${text} ${to}`);
}
