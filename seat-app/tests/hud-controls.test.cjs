const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-BbnEg8j_.js"), "utf8");
const start = source.indexOf("var DAYS = [");
const end = source.indexOf("\n// src/constants/wallpapers.ts", start);
assert(start >= 0 && end > start);

let timer;
const context = {
  import_react: {
    memo: component => component,
    useState: initial => [typeof initial === "function" ? initial() : initial, () => {}],
    useRef: initial => ({ current: initial }),
    useEffect: () => {}
  },
  import_jsx_runtime: {
    jsx: (type, props) => ({ type, props }),
    jsxs: (type, props) => ({ type, props })
  },
  window: {
    setTimeout: (callback, delay) => { assert.strictEqual(delay, 700); timer = callback; return 1; },
    clearTimeout: () => { timer = null; }
  },
  Box: "Box", Route: "Route", Settings: "Settings", Navigation: "Navigation", Moon: "Moon"
};
vm.createContext(context);
vm.runInContext(source.slice(start, end), context);
let modes = 0;
let exits = 0;
let settings = 0;
const quickViews = { type: "quickViews" };
const hud = context.ClockHUD({
  currentTheme: { accentTextColor: "#fff" },
  showSpeedometer: false,
  quickViews,
  onToggleAppMode: () => modes++,
  onLongPressBack: () => exits++,
  onToggleSettings: () => settings++
});
const dock = hud.props.children.find(child => child && child.props.className?.includes("hud-dock "));
assert(dock);
assert.strictEqual(dock.props.children.length, 3);
assert.strictEqual(dock.props.children[0], quickViews);
const mode = dock.props.children[1];
const settingsButton = dock.props.children[2];
const event = { stopPropagation() {}, preventDefault() {}, button: 0 };
mode.props.onClick(event);
assert.strictEqual(modes, 1);
mode.props.onPointerDown(event);
timer();
mode.props.onPointerUp();
mode.props.onClick(event);
assert.strictEqual(exits, 1);
assert.strictEqual(modes, 1, "long press must not also switch modes");
settingsButton.props.onClick(event);
assert.strictEqual(settings, 1);

let tempToggles = 0;
let themeToggles = 0;
const widgetHud = context.ClockHUD({
  currentTheme: { accentTextColor: "#fff" },
  showSpeedometer: false,
  is24Hour: false,
  showSeconds: true,
  weather: { weatherCode: 0, isDay: false, temperature: 17, tempUnit: "C" },
  onToggleTempUnit: () => tempToggles++,
  onToggleDayMode: () => themeToggles++
});
const info = widgetHud.props.children.find(child => child && child.props.className?.includes("hud-info"));
const [date, clock, weather] = info.props.children;
assert(date.props.className.includes("hud-date"));
assert(clock.props.className.includes("hud-clock"));
assert(weather.props.className.includes("hud-weather"));
for (const widget of [date, clock, weather]) assert(widget.props.className.includes("hud-surface-night"));
const clockParts = clock.props.children[0].props.children;
assert(clockParts.some(part => part && part.props?.className === "hud-clock-seconds"));
weather.props.children[0].props.onClick(event);
weather.props.children[1].props.onClick(event);
assert.strictEqual(tempToggles, 1);
assert.strictEqual(themeToggles, 1);

const fuelStart = source.indexOf("function formatDriveTime(");
const fuelEnd = source.indexOf("\n// src/services/db.ts", fuelStart);
assert(fuelStart >= 0 && fuelEnd > fuelStart);
context.Fuel = "Fuel";
vm.runInContext(source.slice(fuelStart, fuelEnd), context);
const fuelHud = context.NativeCanbusHud({
  snapshot: {
    syuBound: true,
    fuelRangeKm: 95,
    trip: { distanceKm: null, avgConsumption: null, avgSpeedKmh: null, driveTimeMin: null },
    maintenance: { oilKm: null }
  },
  isDayMode: false
});
const range = fuelHud.props.children[0];
assert.strictEqual(range.props.style.transform, "translateX(-50%)");
assert(!range.props.className.includes("-translate-x-1/2"), "range must not translate twice");
console.log("HUD dock control checks passed");
