const { address } = atm.context.settings;
const site = address.replace(/^https?:\/\//i, '').replace(/\/$/, '');

// Without a connection, every site would look down
async function isOffline() {
  return (await atm.device.info()).network === 'none';
}

// What is wrong with the site, or null
async function findProblem() {
  // A redirect counts as working, and may lead to a site this plugin can't use
  let response;
  try {
    response = await atm.http.get(address, { redirect: 'manual', throwOnError: false });
  } catch (e) {
    // A page too big to read did answer
    return /larger than/.test(e.message) ? null : 'no answer';
  }
  // A site that asks for a login, or refuses scripts, is still up
  if (response.status < 400 || response.status === 401 || response.status === 403) return null;
  return `error ${response.status}`;
}

let problem = null;
let offline = false;
// Try again before raising the alarm, in case of a short hiccup
for (let attempt = 0; attempt < 3; attempt++) {
  if (attempt > 0) await atm.time.sleep(10000);
  offline = await isOffline();
  problem = offline ? null : await findProblem();
  if (!offline && !problem) break;
}

if (offline) {
  console.log('Not checked, because the phone is offline');
  if (atm.context.trigger.type === 'manual') atm.notify.toast('The phone is offline');
} else {
  const saved = await atm.storage.get('down');
  const before = saved && saved.address === address ? saved : null;

  if (problem && !before) {
    await atm.storage.set('down', { address, since: Date.now() });
    atm.notify.show(`${site} is down`, { text: `It gave ${problem}` });
  } else if (!problem && before) {
    await atm.storage.delete('down');
    const minutes = Math.max(1, Math.round((Date.now() - before.since) / 60000));
    const time = minutes < 120 ? `${minutes} min` : `${Math.round(minutes / 60)} hours`;
    atm.notify.show(`${site} is back`, { text: `It was down for about ${time}` });
  }

  const status = problem ? `Down: ${problem}` : 'Up';
  console.log(`${site}: ${status}`);
  atm.widget.set(status);
  if (atm.context.trigger.type === 'manual') atm.notify.toast(`${site}: ${status}`);
}
