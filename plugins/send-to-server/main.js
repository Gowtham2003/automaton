const { address, format } = atm.context.settings;
const { trigger } = atm.context;

// The phone may still be connecting, for example just after joining Wi-Fi
const options = format === 'JSON'
  ? { attempts: 3, json: trigger }
  : { attempts: 3, body: trigger.url || trigger.text || trigger.label };
await atm.http.post(address, options);

console.log('Sent');
if (trigger.type === 'share' || trigger.type === 'manual') atm.notify.toast('Sent');
