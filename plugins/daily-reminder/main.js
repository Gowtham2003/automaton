const { message } = context.settings;

// Swiping the notification away isn't an answer either
const answer = await ask(message, ['Done'], 'An alarm rings if you don\'t answer');
if (answer === null) alarm('Reminder', message);
console.log(answer === null ? 'No answer, so the alarm rang' : 'Done');
