const { joined, left, media } = context.settings;
const { connected, ssid } = context.data;

if (connected === undefined) {
  // "Run now" has no Wi-Fi data
  toast('This runs when you join or leave Wi-Fi');
} else {
  const volume = connected ? joined : left;
  setVolume(volume, 'ring');
  setVolume(volume, 'notification');
  if (media) setVolume(volume, 'media');
  console.log(`${connected ? 'Joined' : 'Left'} ${ssid || 'Wi-Fi'}: volume ${volume}%`);
}
