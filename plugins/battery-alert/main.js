const { level, condition } = context.data;

if (condition === 'below') {
  notify('Battery low', `${level}% left`);
} else if (condition === 'above') {
  notify(`Battery at ${level}%`, 'You can unplug the charger');
} else {
  // "Run now" has no battery data
  notify('Battery alert works', 'You will be notified when the battery passes the levels you chose');
}
