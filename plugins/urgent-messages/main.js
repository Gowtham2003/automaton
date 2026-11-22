const { app, title, text } = context.data;

if (app === undefined) {
  // "Run now" has no notification
  notify('Urgent messages works', 'An alarm will ring when a notification contains your word');
} else {
  if (context.settings.showMessage) {
    alarm(title ? `${title} (${app})` : app, text);
  } else {
    alarm('Urgent message', `Open ${app} to read it`);
  }
  // Without the message, since the output is kept in Activity
  console.log(`From ${app}`);
}
