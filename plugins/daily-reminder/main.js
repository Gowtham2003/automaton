const { message } = atm.context.settings;

// Swiping the notification away isn't an answer either
let answer = null;
let problem;
try {
  answer = await atm.ask.choice(message, { buttons: ['Done'], text: 'An alarm rings if you don\'t answer' });
} catch (e) {
  // The alarm also rings when notifications are off
  problem = e;
}
if (answer === null) atm.alarm.ring('Reminder', { text: message });
console.log(answer === null ? 'No answer, so the alarm rang' : 'Done');
if (problem) throw problem;
