const { message } = atm.context.settings;

// Swiping the notification away isn't an answer either
const answer = await atm.ask.choice(message, { buttons: ['Done'], text: 'An alarm rings if you don\'t answer' });
if (answer === null) atm.alarm.ring('Reminder', { text: message });
console.log(answer === null ? 'No answer, so the alarm rang' : 'Done');
