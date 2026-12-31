const { mode } = atm.context.settings;
const { hour, minute } = atm.context.trigger;
const clock = new Date();

const isEvening = h => h >= 17 || h < 5;

// How this silenced the phone, or empty if it didn't
const silencedBy = await atm.storage.get('silencedBy', '');
// The two times, in minutes after midnight, as far as they are known from earlier runs
const times = await atm.storage.get('times', {});

let night;
if (atm.context.trigger.type === 'start') {
  // The phone may have been off at one of the times
  const now = clock.getHours() * 60 + clock.getMinutes();
  const { evening, morning } = times;
  if (evening === undefined || morning === undefined) {
    night = silencedBy !== '' && isEvening(clock.getHours());
  } else {
    night = evening < morning ? now >= evening && now < morning : now >= evening || now < morning;
  }
} else {
  // The time that was set, since the phone may run it late. "Run now" has none, so it uses the clock
  night = isEvening(hour === undefined ? clock.getHours() : hour);
  if (hour !== undefined) {
    times[night ? 'evening' : 'morning'] = hour * 60 + minute;
    await atm.storage.set('times', times);
  }
}

if (atm.context.trigger.type === 'start' && night === (silencedBy !== '')) {
  // Leave alone what you may have changed yourself
  console.log('Nothing was missed while the phone was off');
} else {
  // End the night the way it began, even if the setting has changed since
  const used = night ? mode : silencedBy || mode;
  if (used === 'Do Not Disturb') {
    await atm.sound.setDoNotDisturb(night);
  } else {
    await atm.sound.setMode(night ? used.toLowerCase() : 'normal');
  }
  await atm.storage.set('silencedBy', night ? mode : '');

  const status = night ? `Quiet for the night: ${mode}` : 'Sound is back on';
  console.log(status);
  if (atm.context.trigger.type === 'manual') atm.notify.toast(status);
}
