const { threshold } = atm.context.settings;
const city = atm.context.settings.city.trim();

async function getJson(url) {
  // The phone may still be connecting when the alarm wakes it
  const response = await atm.http.get(url, { attempts: 3, throwOnError: false });
  if (!response.ok) throw new Error(`The weather service answered ${response.status}`);
  return response.json();
}

// Look the city up only once
let place = await atm.storage.get('place');
if (!place || place.city !== city) {
  const found = await getJson(
    `https://geocoding-api.open-meteo.com/v1/search?count=1&name=${encodeURIComponent(city)}`
  );
  if (!found.results) throw new Error(`No place called "${city}" was found`);
  const { name, country, latitude, longitude } = found.results[0];
  place = { city, name: country ? `${name}, ${country}` : name, latitude, longitude };
  await atm.storage.set('place', place);
}

const forecast = await getJson(
  `https://api.open-meteo.com/v1/forecast?latitude=${place.latitude}&longitude=${place.longitude}` +
  '&daily=precipitation_probability_max&forecast_days=1&timezone=auto'
);
const chance = forecast.daily.precipitation_probability_max[0];
if (chance === null) throw new Error(`There is no rain forecast for ${place.name}`);

console.log(`${place.name}: ${chance}% chance of rain today`);
atm.widget.set(`Rain ${chance}%`);
if (chance >= threshold) atm.notify.show('Rain likely today', { text: `${chance}% chance in ${place.name}` });
