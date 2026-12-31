const { units } = atm.context.settings;
const city = atm.context.settings.city.trim();

async function getJson(url) {
  // The phone may still be connecting when the alarm wakes it
  const response = await atm.http.get(url, { attempts: 3, throwOnError: false });
  if (!response.ok) throw new Error(`The weather service answered ${response.status}`);
  return response.json();
}

// The first code that is at least the day's weather code (WMO 4677)
const WEATHER = [
  [0, 'clear sky'], [2, 'some clouds'], [3, 'cloudy'], [48, 'fog'], [57, 'drizzle'], [67, 'rain'],
  [77, 'snow'], [82, 'rain showers'], [86, 'snow showers'], [99, 'thunderstorms']
];

async function getWeather() {
  // Look the city up only once
  let place = await atm.storage.get('place');
  if (!place || place.city !== city) {
    const found = await getJson(
      `https://geocoding-api.open-meteo.com/v1/search?count=1&name=${encodeURIComponent(city)}`
    );
    if (!found.results) throw new Error(`No place called "${city}" was found`);
    const { name, latitude, longitude } = found.results[0];
    place = { city, name, latitude, longitude };
    await atm.storage.set('place', place);
  }

  const { daily } = await getJson(
    `https://api.open-meteo.com/v1/forecast?latitude=${place.latitude}&longitude=${place.longitude}` +
    '&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max' +
    `&temperature_unit=${units.toLowerCase()}&forecast_days=1&timezone=auto`
  );
  const code = daily.weather_code[0];
  const [, sky] = WEATHER.find(([last]) => code <= last) || [0, 'mixed weather'];
  const low = Math.round(daily.temperature_2m_min[0]);
  const high = Math.round(daily.temperature_2m_max[0]);
  const rain = daily.precipitation_probability_max[0];
  atm.widget.set(`${low} to ${high}°, ${sky}`);
  return `Today in ${place.name}: ${sky}, ${low} to ${high} degrees` +
    (rain === null ? '.' : `, with a ${rain}% chance of rain.`);
}

const { hour } = atm.context.trigger;
const greeting = hour === undefined ? 'Hello.'
  : hour < 12 ? 'Good morning.' : hour < 18 ? 'Good afternoon.' : 'Good evening.';

// Without the weather, the rest is still worth hearing
let weather;
let problem;
try {
  weather = await getWeather();
} catch (e) {
  weather = 'The weather could not be loaded.';
  problem = e;
}
const { battery } = await atm.device.info();
const text = `${weather} The battery is at ${battery}%.`;

console.log(text);
atm.notify.show(greeting.replace('.', ''), { text });
await atm.speech.say(`${greeting} ${text}`);
if (problem) throw problem;
