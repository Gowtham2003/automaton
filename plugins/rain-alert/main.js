const { threshold } = context.settings;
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

// Look the city up only once
let place = JSON.parse(await storage.get('place') || 'null');
if (!place || place.city !== city) {
  const found = await getJson(
    `https://geocoding-api.open-meteo.com/v1/search?count=1&name=${encodeURIComponent(city)}`
  );
  if (!found.results) throw new Error(`No place called "${city}" was found`);
  const { name, country, latitude, longitude } = found.results[0];
  place = { city, name: country ? `${name}, ${country}` : name, latitude, longitude };
  await storage.set('place', JSON.stringify(place));
}

const forecast = await getJson(
  `https://api.open-meteo.com/v1/forecast?latitude=${place.latitude}&longitude=${place.longitude}` +
  '&daily=precipitation_probability_max&forecast_days=1&timezone=auto'
);
const chance = forecast.daily.precipitation_probability_max[0];
if (chance === null) throw new Error(`There is no rain forecast for ${place.name}`);

console.log(`${place.name}: ${chance}% chance of rain today`);
showOnWidget(`Rain ${chance}%`);
if (chance >= threshold) notify('Rain likely today', `${chance}% chance in ${place.name}`);
