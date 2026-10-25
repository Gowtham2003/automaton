const { address } = context.settings;
const site = address.replace(/^https?:\/\//i, '').replace(/\/$/, '');

// Without a connection, every site would look down
async function isOffline() {
  return (await getDeviceInfo()).network === 'none';
}

// What is wrong with the site, or null
async function findProblem() {
  // A redirect counts as working, and may lead to a site this plugin can't use
  const response = await fetch(address, { redirect: 'manual' });
  if (response.error) return 'no answer';
  // A site that asks for a login, or refuses scripts, is still up
  if (response.status < 400 || response.status === 401 || response.status === 403) return null;
  return `error ${response.status}`;
}

let problem = null;
let offline = false;
// Try again before raising the alarm, in case of a short hiccup
for (let attempt = 0; attempt < 3; attempt++) {
  if (attempt > 0) await sleep(10000);
  offline = await isOffline();
  problem = offline ? null : await findProblem();
  if (!offline && !problem) break;
}

if (offline) {
  console.log('Not checked, because the phone is offline');
  if (context.event === 'manual') toast('The phone is offline');
} else {
  const saved = JSON.parse(await storage.get('down') || 'null');
  const before = saved && saved.address === address ? saved : null;

  if (problem && !before) {
    await storage.set('down', JSON.stringify({ address, since: Date.now() }));
    notify(`${site} is down`, `It gave ${problem}`);
  } else if (!problem && before) {
    await storage.set('down', 'null');
    const minutes = Math.max(1, Math.round((Date.now() - before.since) / 60000));
    const time = minutes < 120 ? `${minutes} min` : `${Math.round(minutes / 60)} hours`;
    notify(`${site} is back`, `It was down for about ${time}`);
  }

  const status = problem ? `Down: ${problem}` : 'Up';
  console.log(`${site}: ${status}`);
  showOnWidget(status);
  if (context.event === 'manual') toast(`${site}: ${status}`);
}
