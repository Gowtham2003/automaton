const { type, appName, title, text } = atm.context.trigger;

if (type !== 'notification') {
  // "Run now" has no notification
  atm.notify.show('Urgent messages works', { text: 'An alarm will ring when a notification contains your word' });
} else {
  if (atm.context.settings.showMessage) {
    atm.alarm.ring(title ? `${title} (${appName})` : appName, { text });
  } else {
    atm.alarm.ring('Urgent message', { text: `Open ${appName} to read it` });
  }
  // Without the message, since the output is kept in Activity
  console.log(`From ${appName}`);
}
