const { level, condition } = context.data;
const { alarmLow, alarmCharged } = context.settings;

// An alarm shows its own notification
if (condition === 'below') {
  (alarmLow ? alarm : notify)('Battery low', `${level}% left`);
} else if (condition === 'above') {
  (alarmCharged ? alarm : notify)(`Battery at ${level}%`, 'You can unplug the charger');
} else {
  // "Run now" has no battery data
  notify('Battery alert works', 'You will be told when the battery passes the levels you chose');
}
