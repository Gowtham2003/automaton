const { mode } = context.settings;

// The time that was set, since the phone may run it late. "Run now" has none, so it uses the clock
const { hour = new Date().getHours() } = context.data;
const night = hour >= 17 || hour < 5;

if (mode === 'Do Not Disturb') {
  setDoNotDisturb(night);
} else {
  setSoundMode(night ? mode.toLowerCase() : 'normal');
}

const status = night ? `Quiet for the night: ${mode}` : 'Sound is back on';
console.log(status);
if (context.event === 'manual') toast(status);
