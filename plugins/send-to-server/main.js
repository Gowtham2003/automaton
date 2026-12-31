const { address, format } = atm.context.settings;
const { trigger } = atm.context;

// The phone may still be connecting, for example just after joining Wi-Fi
const options = format === 'JSON'
  ? { json: trigger }
  : { body: trigger.url || trigger.text || trigger.label };
// A followed redirect could leave what is sent behind
const response = await atm.http.post(address, { ...options, attempts: 3, redirect: 'manual' });
if (!response.ok) throw new Error(`The server answered ${response.status}. Use the address it redirects to`);

console.log('Sent');
if (trigger.type === 'share' || trigger.type === 'manual') atm.notify.toast('Sent');
