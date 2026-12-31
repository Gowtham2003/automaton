const { joined, left, media } = atm.context.settings;
const { connected, name } = atm.context.trigger;

if (connected === undefined) {
  // "Run now" has no Wi-Fi data
  atm.notify.toast('This runs when you join or leave Wi-Fi');
} else {
  const volume = connected ? joined : left;
  atm.sound.setVolume(volume, { stream: 'ring' });
  atm.sound.setVolume(volume, { stream: 'notification' });
  if (media) atm.sound.setVolume(volume, { stream: 'media' });
  console.log(`${connected ? 'Joined' : 'Left'} ${name || 'Wi-Fi'}: volume ${volume}%`);
}
