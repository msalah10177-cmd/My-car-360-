const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
const distanceStart = source.indexOf("function calculateDistanceMeters(");
const distanceEnd = source.indexOf("\nfunction calculateBearing(", distanceStart);
const weatherStart = source.indexOf("function getWeatherCondition(");
const weatherEnd = source.indexOf("\n// src/hooks/usePWA.ts", weatherStart);
assert(distanceStart >= 0 && distanceEnd > distanceStart && weatherStart >= 0 && weatherEnd > weatherStart);

let now = Date.UTC(2026, 11, 26, 12, 30);
class FakeDate extends Date {
  static now() { return now; }
}
const storage = new Map();
let hooks = [];
let index = 0;
let calls = 0;
let failRequest = false;
let requestedUrl;
const context = {
  Date: FakeDate,
  console,
  navigator: { onLine: true },
  safeStorageGet: key => storage.get(key) ?? null,
  safeStorageSet: (key, value) => storage.set(key, value),
  import_react: {
    useState(initial) {
      const current = index++;
      if (!(current in hooks)) hooks[current] = typeof initial === "function" ? initial() : initial;
      return [hooks[current], value => { hooks[current] = typeof value === "function" ? value(hooks[current]) : value; }];
    },
    useRef(initial) {
      const current = index++;
      if (!(current in hooks)) hooks[current] = { current: initial };
      return hooks[current];
    },
    useCallback: callback => callback,
    useEffect() {}
  },
  fetch: async url => {
    calls++;
    requestedUrl = url;
    if (failRequest) throw new Error("offline");
    return {
      ok: true,
      json: async () => ({
        hourly: {
          time: [Date.UTC(2026, 11, 26, 12) / 1000, Date.UTC(2026, 11, 26, 13) / 1000],
          temperature_2m: [21.5, 23.2],
          weather_code: [0, 3],
          is_day: [1, 1]
        }
      })
    };
  }
};
vm.createContext(context);
vm.runInContext(source.slice(distanceStart, distanceEnd) + "\n" + source.slice(weatherStart, weatherEnd), context);
const coords = { latitude: 30, longitude: 31 };
const render = (location = coords, car = null) => {
  index = 0;
  return context.useWeather("kmh", location, car);
};
const restart = () => { hooks = []; };

(async () => {
  assert.strictEqual(render().temperature, null, "no estimate is invented without a forecast");
  await render().refreshWeather();
  assert.match(requestedUrl, /hourly=temperature_2m,weather_code,is_day/);
  assert.match(requestedUrl, /timeformat=unixtime/);
  assert.strictEqual(render().temperature, 21.5);
  assert.strictEqual(render(coords, 0).temperature, 21.5, "forecast takes priority over unverified vehicle signal");
  assert.strictEqual(render(coords, 0).source, "forecast");
  assert(storage.has("aerodrive_hourly_weather_v1"));

  context.navigator.onLine = false;
  restart();
  assert.strictEqual(render(null).temperature, 21.5, "forecast and location survive restart without GPS");
  const previousCalls = calls;
  now += 3600e3;
  await render(null).refreshWeather();
  assert.strictEqual(calls, previousCalls, "offline refresh does not request the network");
  assert.strictEqual(render(null).temperature, 23.2, "cached forecast advances to the next hour");
  assert.strictEqual(render({ latitude: 31, longitude: 31 }).temperature, null, "distant forecast is not shown");
  assert.strictEqual(render({ latitude: 31, longitude: 31 }, 7).temperature, 7, "vehicle fallback remains available");
  assert.strictEqual(render({ latitude: 31, longitude: 31 }, 7).source, "car");

  context.navigator.onLine = true;
  failRequest = true;
  await render().refreshWeather();
  assert.strictEqual(render().temperature, 23.2, "network failure retains the applicable forecast");
  now += 3600e3;
  context.navigator.onLine = false;
  await render().refreshWeather();
  assert.strictEqual(render().temperature, null, "expired forecast is not displayed");
  assert.strictEqual(context.parseHourlyForecast({ hourly: { time: [] } }, 30, 31), null);
  console.log("Offline weather checks passed");
})().catch(error => {
  console.error(error);
  process.exitCode = 1;
});
