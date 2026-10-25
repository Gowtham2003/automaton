const { units } = context.settings;
const city = context.settings.city.trim();

async function getJson(url) {
  let response;
  // The phone may still be connecting when the alarm wakes it
  for (let attempt = 0; attempt < 3; attempt++) {
    if (attempt > 0) await sleep(10000);
    response = await fetch(url);
    if (!response.error) break;
  }
  if (response.error) throw new Error(response.error);
  if (!response.ok) throw new Error(`The weather service answered ${response.status}`);
  return JSON.parse(response.body);
}

// The first code that is at least the day's weather code (WMO 4677)
const WEATHER = [
  [0, 'clear sky'], [2, 'some clouds'], [3, 'cloudy'], [48, 'fog'], [57, 'drizzle'], [67, 'rain'],
  [77, 'snow'], [82, 'rain showers'], [86, 'snow showers'], [99, 'thunderstorms']
];

async function getWeather() {
  // Look the city up only once
  let place = JSON.parse(await storage.get('place') || 'null');
  if (!place || place.city !== city) {
    const found = await getJson(
      `https://geocoding-api.open-meteo.com/v1/search?count=1&name=${encodeURIComponent(city)}`
    );
    if (!found.results) throw new Error(`No place called "${city}" was found`);
    const { name, latitude, longitude } = found.results[0];
    place = { city, name, latitude, longitude };
    await storage.set('place', JSON.stringify(place));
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
  showOnWidget(`${low} to ${high}°, ${sky}`);
  return `Today in ${place.name}: ${sky}, ${low} to ${high} degrees` +
    (rain === null ? '.' : `, with a ${rain}% chance of rain.`);
}

const { hour } = context.data;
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
const { battery } = await getDeviceInfo();
const text = `${weather} The battery is at ${battery}%.`;

console.log(text);
notify(greeting.replace('.', ''), text);
await speak(`${greeting} ${text}`);
if (problem) throw problem;
