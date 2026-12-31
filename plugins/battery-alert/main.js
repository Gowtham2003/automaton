const { level, direction } = atm.context.trigger;
const { alarmLow, alarmCharged } = atm.context.settings;

// An alarm shows its own notification
if (direction === 'below') {
  (alarmLow ? atm.alarm.ring : atm.notify.show)('Battery low', { text: `${level}% left` });
} else if (direction === 'above') {
  (alarmCharged ? atm.alarm.ring : atm.notify.show)(`Battery at ${level}%`, { text: 'You can unplug the charger' });
} else {
  // "Run now" has no battery data
  atm.notify.show('Battery alert works', { text: 'You will be told when the battery passes the levels you chose' });
}
