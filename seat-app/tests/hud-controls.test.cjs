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
  Box: "Box", Route: "Route", Settings: "Settings", Navigation: "Navigation", Moon: "Moon", Sun: "Sun"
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

const nativeStart = source.indexOf("var EMPTY_STATE = {", end);
const nativeEnd = source.indexOf("\nfunction useNativeCanbus()", nativeStart);
assert(nativeStart >= 0 && nativeEnd > nativeStart);
vm.runInContext(source.slice(nativeStart, nativeEnd), context);
assert.strictEqual(context.parseNativePayload({ syuBound: false, sound: { available: true, volume: -1, muted: 1 } }).sound.available, false);
assert.strictEqual(context.parseNativePayload({ syuBound: true, sound: { available: true, volume: -1, muted: 1 } }).sound.volume, null);
assert.strictEqual(context.parseNativePayload({ syuBound: true, sound: { available: true, volume: -1, muted: 1 } }).sound.muted, null);
let commands = [];
let toggles = 0;
const sound = context.parseNativePayload({ syuBound: true, sound: { available: true, volume: 12, muted: false } }).sound;
const controls = context.VolumeControl({ sound, open: true, onToggle: () => toggles++, onCommand: action => commands.push(action) });
const [popup, toggle] = controls.props.children;
assert.strictEqual(popup.props.children[0].props.children, "Volume 12");
assert.strictEqual(popup.props.children[1].props.children[0].length, 12);
for (const button of popup.props.children[2].props.children) button.props.onClick(event);
assert.deepStrictEqual(commands, ["down", "mute", "up"]);
assert.strictEqual(popup.props.children[0].props.children, "Volume 12", "commands must not optimistically change reported state");
toggle.props.onClick(event);
assert.strictEqual(toggles, 1);
const updated = context.parseNativePayload({ syuBound: true, sound: { available: true, volume: 27, muted: true } }).sound;
const mutedPopup = context.VolumeControl({ sound: updated, open: true }).props.children[0];
assert.strictEqual(mutedPopup.props.children[0].props.children, "Muted · 27");
assert.strictEqual(mutedPopup.props.children[1].props.children[0].length, 20);
assert.strictEqual(mutedPopup.props.children[1].props.children[1], "+");
assert.strictEqual(mutedPopup.props.children[2].props.children[1].props["aria-label"], "Unmute");
const unavailable = context.VolumeControl({ sound: { available: false, volume: null, muted: null }, open: true }).props.children[0];
assert.strictEqual(unavailable.props.children[0].props.children, "FYT unavailable");
assert(unavailable.props.children[2].props.children.every(button => button.props.disabled));
const waiting = context.VolumeControl({ sound: { available: true, volume: null, muted: null }, open: true }).props.children[0];
assert.strictEqual(waiting.props.children[0].props.children, "Waiting for FYT");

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
const [date, clock] = info.props.children;
assert.strictEqual(info.props.children.length, 2);
assert(date.props.className.includes("hud-date"));
assert(clock.props.className.includes("hud-clock"));
for (const widget of [date, clock]) assert(widget.props.className.includes("hud-surface-night"));
const clockParts = clock.props.children[0].props.children[0].props.children;
assert(clockParts.some(part => part && part.props?.className === "hud-clock-seconds"));
date.props.children[1].props.onClick(event);
clock.props.children[1].props.onClick(event);
assert.strictEqual(tempToggles, 1);
assert.strictEqual(themeToggles, 1);

const fuelStart = source.indexOf("function formatDriveTime(");
const fuelEnd = source.indexOf("\n// src/services/db.ts", fuelStart);
assert(fuelStart >= 0 && fuelEnd > fuelStart);
context.Fuel = "Fuel";
vm.runInContext(source.slice(fuelStart, fuelEnd), context);
const snapshot = {
    syuBound: true,
    fuelRangeKm: 95,
    trip: { distanceKm: null, avgConsumption: null, avgSpeedKmh: null, driveTimeMin: null },
    maintenance: { oilKm: null }
};
let fuelSettings = 0;
const fuelHud = context.NativeCanbusHud({
  snapshot,
  isDayMode: false
});
const range = fuelHud.props.children[0];
assert.strictEqual(range.props.style.transform, "translateX(-50%)");
assert(!range.props.className.includes("-translate-x-1/2"), "range must not translate twice");
for (const [km, low] of [[81, false], [80, true], [39, true], [0, true]]) {
  const hud = context.NativeCanbusHud({
    snapshot: { ...snapshot, fuelRangeKm: km },
    isDayMode: false,
    onOpenSettings: () => fuelSettings++
  });
  const button = hud.props.children[0].props.children[0];
  assert.strictEqual(button.props.disabled, !low);
  assert.strictEqual(button.props.children[0].props.className.includes("hud-low-fuel-icon"), low);
  if (low) button.props.onClick();
}
assert.strictEqual(fuelSettings, 3);
const fallbackHud = context.NativeCanbusHud({
  snapshot: { ...snapshot, syuBound: false, fuelRangeKm: null },
  fallbackFuelRangeKm: 65,
  isLowFuelAlert: true,
  onOpenSettings: () => fuelSettings++
});
assert.strictEqual(fallbackHud.props.children[0].props.children[0].props.title, "65 km remaining");
const missingNativeRange = context.NativeCanbusHud({
  snapshot: { ...snapshot, fuelRangeKm: null },
  fallbackFuelRangeKm: 30,
  isLowFuelAlert: true
});
assert.strictEqual(missingNativeRange.props.children[0].props.children[0].props.title, "30 km remaining");
assert(context.NativeCanbusHud({
  snapshot: { ...snapshot, syuBound: false, fuelRangeKm: null },
  fallbackFuelRangeKm: 100,
  isLowFuelAlert: false
}).props.children[0] === false);
assert(!source.includes('title: `Need to Re-Fuel ('), "low fuel must not create a separate popup");
console.log("HUD dock control checks passed");
