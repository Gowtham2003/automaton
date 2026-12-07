const { address, format } = context.settings;
const { event, data } = context;

const options = format === 'JSON'
  ? { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ event, ...data }) }
  : { method: 'POST', body: data.url || data.text || event };

let response;
// The phone may still be connecting, for example just after joining Wi-Fi
for (let attempt = 0; attempt < 3; attempt++) {
  if (attempt > 0) await sleep(10000);
  response = await fetch(address, options);
  if (!response.error) break;
}
if (response.error) throw new Error(response.error);
if (!response.ok) throw new Error(`The server answered ${response.status}`);

console.log('Sent');
if (event === 'share' || event === 'manual') toast('Sent');
