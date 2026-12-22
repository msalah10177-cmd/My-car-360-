const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-BbnEg8j_.js"), "utf8");
const hudCss = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/hud.css"), "utf8");
const start = source.indexOf("var DAYS = [");
const end = source.indexOf("\n// src/constants/wallpapers.ts", start);
assert(start >= 0 && end > start);
assert.match(hudCss, /\.hud-clock\s*\{[^}]*justify-content:\s*space-between/s);
assert.match(hudCss, /\.hud-clock-content\s*\{[^}]*justify-items:\s*start;[^}]*text-align:\s*left;/s);
assert.match(hudCss, /\.hud-theme-toggle\s*\{\s*width:\s*36px;\s*height:\s*36px;\s*flex:\s*0 0 36px;/);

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
  window: {},
  Box: "Box", Route: "Route", Settings: "Settings", Navigation: "Navigation", Moon: "Moon", Sun: "Sun"
};
vm.createContext(context);
vm.runInContext(source.slice(start, end), context);
const tintChannels = color => context.getHudGlassTint(color).match(/\d+/g).map(Number);
const redTint = tintChannels("#4c1112");
const blueTint = tintChannels("#102647");
assert(redTint[0] > redTint[2], "red wallpaper should produce red glass");
assert(blueTint[2] > blueTint[0], "blue wallpaper should produce blue glass");
const redHighlight = context.getHudGlassHighlight("#4c1112").split(", ").map(Number);
const blueHighlight = context.getHudGlassHighlight("#102647").split(", ").map(Number);
assert(redHighlight[0] > redHighlight[2], "red wallpaper should produce red highlights");
assert(blueHighlight[2] > blueHighlight[0], "blue wallpaper should produce blue highlights");
const redDay = context.getHudGlassDayTint("#4c1112").match(/\d+/g).map(Number);
const blueDay = context.getHudGlassDayTint("#102647").match(/\d+/g).map(Number);
assert(redDay[0] > redDay[2], "red wallpaper should tint day glass red");
assert(blueDay[2] > blueDay[0], "blue wallpaper should tint day glass blue");
assert.strictEqual(context.getHudGlassTint("invalid"), "rgba(20, 29, 42, 0.5)");
assert.strictEqual(context.getHudGlassTint("#ff0000").endsWith(", 0.5)"), true);
let modes = 0;
let settings = 0;
const quickViews = { type: "quickViews" };
const hud = context.ClockHUD({
  currentTheme: { accentTextColor: "#fff" },
  showSpeedometer: false,
  quickViews,
  onToggleAppMode: () => modes++,
  onToggleSettings: () => settings++
});
const dock = hud.props.children.find(child => child && child.props.className?.includes("hud-dock "));
assert(dock);
assert.strictEqual(dock.props.children.length, 5);
assert.strictEqual(dock.props.children[0], quickViews);
const nativeHud = context.ClockHUD({
  currentTheme: { accentTextColor: "#fff" },
  showSpeedometer: false,
  quickViews,
  volumeSound: { available: true, volume: 12, muted: false },
  onVolumeCommand() {},
  onToggleAppMode() {},
  onToggleSettings() {}
});
const nativeDock = nativeHud.props.children.find(child => child && child.props.className?.includes("hud-dock "));
assert.strictEqual(nativeDock.props.children[0].type, context.MuteButton);
assert.strictEqual(nativeDock.props.children[3], quickViews, "Quick Views should be between mode and settings");
const modeContainer = dock.props.children[2];
assert(modeContainer.props.className.includes("hud-mode-container"));
const mode = modeContainer.props.children[1];
const rangeElement = { type: "range" };
const hudWithRange = context.ClockHUD({
  currentTheme: { accentTextColor: "#fff" },
  showSpeedometer: false,
  onToggleAppMode() {},
  fuelHud: rangeElement
});
const rangeDock = hudWithRange.props.children.find(child => child && child.props.className?.includes("hud-dock "));
assert.strictEqual(rangeDock.props.children[2].props.children[0], rangeElement, "range should be anchored to the mode button");
const settingsButton = dock.props.children[4];
const event = { stopPropagation() {}, preventDefault() {}, button: 0 };
mode.props.onClick(event);
assert.strictEqual(modes, 1);
assert.strictEqual(mode.props.onPointerDown, undefined, "mode must not have a hold-to-leave action");
assert.strictEqual(mode.props.children.length, 2, "mode must not contain the launcher icon");
settingsButton.props.onClick(event);
assert.strictEqual(settings, 1);

const homeStart = source.indexOf("\tconst handleReturnHome = ");
const homeEnd = source.indexOf("\n\tconst { isOnline", homeStart);
assert(homeStart >= 0 && homeEnd > homeStart);
let backgrounds = 0;
const fallbackCalls = [];
const homeContext = {
  import_react: { useCallback: fn => fn },
  window: { AeroDriveNative: { isNativeApk: () => true, moveAppToBackground: () => backgrounds++ } },
  setAppMode: value => fallbackCalls.push(["mode", value]),
  setControlsVisible: value => fallbackCalls.push(["controls", value]),
  setActiveView: value => fallbackCalls.push(["view", value]),
  setViewNonce: fn => fallbackCalls.push(["nonce", fn(1)]),
  localStorage: { setItem: (key, value) => fallbackCalls.push([key, value]) }
};
vm.createContext(homeContext);
vm.runInContext(source.slice(homeStart, homeEnd) + "\nthis.goHome = handleReturnHome;", homeContext);
homeContext.goHome();
assert.strictEqual(backgrounds, 1, "launcher shortcut should background the native activity");
assert.deepStrictEqual(fallbackCalls, [], "backgrounding must preserve the current view");
homeContext.window.AeroDriveNative = undefined;
homeContext.goHome();
assert(fallbackCalls.some(([key, value]) => key === "view" && value === "tilt"), "browser fallback should remain unchanged");

const nativeStart = source.indexOf("var EMPTY_STATE = {", end);
const nativeEnd = source.indexOf("\nfunction useNativeCanbus()", nativeStart);
assert(nativeStart >= 0 && nativeEnd > nativeStart);
vm.runInContext(source.slice(nativeStart, nativeEnd), context);
assert.strictEqual(context.parseNativePayload({ syuBound: false, sound: { available: true, volume: -1, muted: 1 } }).sound.available, false);
assert.strictEqual(context.parseNativePayload({ syuBound: true, sound: { available: true, volume: -1, muted: 1 } }).sound.volume, null);
assert.strictEqual(context.parseNativePayload({ syuBound: true, sound: { available: true, volume: -1, muted: 1 } }).sound.muted, null);
assert.strictEqual(context.parseNativePayload({ maintenance: { candidateOilRaw: (1 << 24) | 50 } }).maintenance.candidateOilKm, 5000);
const overdue = context.parseNativePayload({ maintenance: { candidateOilRaw: (2 << 24) | (1 << 16) | 10 } }).maintenance;
assert.strictEqual(overdue.candidateOilKm, 1609.344);
assert.strictEqual(overdue.candidateOilOverdue, true);
assert.strictEqual(context.parseNativePayload({ maintenance: { candidateOilRaw: 50 } }).maintenance.candidateOilKm, null);
assert.strictEqual(context.parseNativePayload({ maintenance: { candidateOilRaw: (1 << 24) | (2 << 16) } }).maintenance.candidateOilKm, null);
assert.strictEqual(context.parseNativePayload({ maintenance: { candidateOilRaw: Infinity } }).maintenance.candidateOilKm, null);
assert.strictEqual(context.serviceAlertState(null), null);
assert.strictEqual(context.serviceAlertState({ km: 5001, overdue: false }), false);
assert.strictEqual(context.serviceAlertState({ km: 5000, overdue: false }), true);
assert.strictEqual(context.serviceAlertState({ km: 10000, overdue: true }), true);

const oilStored = new Map();
const oilListeners = new Map();
const oilHooks = [];
let oilHookIndex = 0;
let oilEffect;
const oilContext = {
  import_react: {
    useState(initial) {
      const index = oilHookIndex++;
      if (!(index in oilHooks)) oilHooks[index] = typeof initial === "function" ? initial() : initial;
      return [oilHooks[index], value => { oilHooks[index] = value; }];
    },
    useRef(initial) {
      const index = oilHookIndex++;
      if (!(index in oilHooks)) oilHooks[index] = { current: initial };
      return oilHooks[index];
    },
    useEffect(effect) { oilEffect = effect; }
  },
  window: {
    localStorage: {
      getItem: key => oilStored.get(key) ?? null,
      setItem: (key, value) => oilStored.set(key, value)
    },
    addEventListener: (name, listener) => oilListeners.set(name, listener),
    removeEventListener: name => oilListeners.delete(name)
  },
  console
};
vm.createContext(oilContext);
const nativeHookEnd = source.indexOf("\n// src/hooks/useWeather.ts", nativeStart);
assert(nativeHookEnd > nativeEnd);
vm.runInContext(source.slice(nativeStart, nativeHookEnd), oilContext);
const renderOilHook = () => {
  oilHookIndex = 0;
  return oilContext.useNativeCanbus();
};
assert.strictEqual(renderOilHook().lastKnownOil, null);
const cleanupOilHook = oilEffect();
const sendOil = detail => oilListeners.get("aerodrive:native-canbus")({ detail });
sendOil({ syuBound: true, maintenance: { candidateOilRaw: 0 } });
assert.strictEqual(renderOilHook().lastKnownOil, null, "uninitialized data must not become a saved reading");
sendOil({ syuBound: true, maintenance: { candidateOilRaw: (1 << 24) | 50 } });
assert.strictEqual(renderOilHook().lastKnownOil.km, 5000);
assert.strictEqual(oilStored.get("seat_last_vehicle_oil_raw"), String((1 << 24) | 50));
sendOil({ syuBound: true, maintenance: { candidateOilRaw: 0 } });
let oilResult = renderOilHook();
assert.strictEqual(oilResult.snapshot.maintenance.candidateOilKm, null, "invalid live data must remain unavailable");
assert.strictEqual(oilResult.lastKnownOil.km, 5000, "last reported value survives unavailable live data");
sendOil({ syuBound: false, maintenance: { candidateOilRaw: (1 << 24) | 42 } });
oilResult = renderOilHook();
assert.strictEqual(oilResult.lastKnownOil.km, 5000, "disconnected data must not replace the last reading");
cleanupOilHook();
oilHooks.length = 0;
assert.strictEqual(renderOilHook().lastKnownOil.km, 5000, "last reported value survives an app restart");
oilStored.set("seat_last_vehicle_oil_raw", "0");
oilHooks.length = 0;
assert.strictEqual(renderOilHook().lastKnownOil, null, "invalid stored values must not produce a reading");

const weatherStorage = new Map();
const weatherEffects = [];
const weatherContext = {
  import_react: {
    useState: initial => [typeof initial === "function" ? initial() : initial, () => {}],
    useRef: initial => ({ current: initial }),
    useCallback: fn => fn,
    useEffect: effect => weatherEffects.push(effect)
  },
  safeStorageGet: key => weatherStorage.get(key) ?? null,
  safeStorageSet: (key, value) => weatherStorage.set(key, value),
  navigator: { onLine: false },
  window: { setInterval: () => 1, clearInterval() {}, addEventListener() {}, removeEventListener() {} },
  console
};
vm.createContext(weatherContext);
const weatherStart = source.indexOf("// src/hooks/useWeather.ts", nativeHookEnd);
const weatherEnd = source.indexOf("// src/hooks/usePWA.ts", weatherStart);
assert(weatherStart >= 0 && weatherEnd > weatherStart);
vm.runInContext(source.slice(weatherStart, weatherEnd), weatherContext);
assert.strictEqual(weatherContext.useWeather("kmh", null).temperature, null, "without location or cached weather no temperature is invented");
weatherEffects.at(-1)();
assert.strictEqual(weatherStorage.has("aerodrive_last_coords"), false, "offline startup must not save a fabricated location");
weatherStorage.set("aerodrive_weather_v2", JSON.stringify({ temperatureC: 0, weatherCode: 0, isDay: true }));
assert.strictEqual(weatherContext.useWeather("kmh", null).temperature, 0, "a real 0°C forecast remains valid");
assert.strictEqual(weatherContext.useWeather("mph", null).temperature, 32, "forecast temperature converts to Fahrenheit");
weatherStorage.set("aerodrive_weather_v2", JSON.stringify({ temperatureC: null }));
assert.strictEqual(weatherContext.useWeather("kmh", null).temperature, null, "malformed cached weather stays unavailable");

const commands = [];
const sound = context.parseNativePayload({ syuBound: true, sound: { available: true, volume: 12, muted: false } }).sound;
const volumeButtons = context.VolumeButtons({ sound, onCommand: action => commands.push(action) }).props.children;
assert.strictEqual(volumeButtons[0].props["aria-label"], "Volume down");
assert.strictEqual(volumeButtons[1].props.children, 12);
assert.strictEqual(volumeButtons[2].props["aria-label"], "Volume up");
volumeButtons[0].props.onClick(event);
volumeButtons[2].props.onClick(event);
volumeButtons[2].props.onClick(event);
assert.deepStrictEqual(commands, ["down", "up", "up"], "each tap should send a command without waiting for feedback");
const unavailableButtons = context.VolumeButtons({ sound: { available: false, volume: null }, onCommand() {} }).props.children;
assert(unavailableButtons[0].props.disabled && unavailableButtons[2].props.disabled);
assert.strictEqual(unavailableButtons[1].props.children, "--");
const waitingButtons = context.VolumeButtons({ sound: { available: true, volume: null }, onCommand() {} }).props.children;
assert(!waitingButtons[0].props.disabled && !waitingButtons[2].props.disabled, "volume feedback is not required to send a command");
assert.strictEqual(waitingButtons[1].props["aria-label"], "Volume unknown");
const mute = context.MuteButton({ sound, onCommand: action => commands.push(action) });
assert.strictEqual(mute.props["aria-label"], "Mute");
mute.props.onClick(event);
assert.strictEqual(commands.at(-1), "mute");
const updated = context.parseNativePayload({ syuBound: true, sound: { available: true, volume: 27, muted: true } }).sound;
const mutedButton = context.MuteButton({ sound: updated, onCommand() {} });
assert.strictEqual(mutedButton.props["aria-label"], "Unmute");
assert.strictEqual(mutedButton.props["aria-pressed"], true);
assert(context.MuteButton({ sound: { available: false, muted: null }, onCommand() {} }).props.disabled);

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
const top = widgetHud.props.children.find(child => child && child.props.className?.includes("hud-top"));
const info = top.props.children.find(child => child && child.props.className?.includes("hud-info"));
const speedHud = context.ClockHUD({ currentTheme: { accentTextColor: "#fff" }, showSpeedometer: true });
const speedTop = speedHud.props.children.find(child => child && child.props.className?.includes("hud-top"));
assert(speedTop.props.children[0].props.className.includes("hud-info"));
assert(speedTop.props.children[1].props.className.includes("hud-speed"), "speed card should follow the top cards in the same layout");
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
const emptyWeatherHud = context.ClockHUD({
  currentTheme: { accentTextColor: "#fff" }, showSpeedometer: false,
  weather: { weatherCode: null, isDay: false, temperature: null, tempUnit: "C" }
});
const emptyWeatherTop = emptyWeatherHud.props.children.find(child => child && child.props.className?.includes("hud-top"));
const emptyWeatherButton = emptyWeatherTop.props.children[0].props.children[0].props.children[1];
assert(emptyWeatherButton.props.children.includes("--"), "unavailable weather should show a placeholder");
const estimatedWeatherHud = context.ClockHUD({
  currentTheme: { accentTextColor: "#fff" }, showSpeedometer: false,
  weather: { weatherCode: 0, isDay: true, temperature: 0, tempUnit: "C", isOfflineGpsEstimate: true }
});
const estimatedWeatherTop = estimatedWeatherHud.props.children.find(child => child && child.props.className?.includes("hud-top"));
const estimatedWeatherButton = estimatedWeatherTop.props.children[0].props.children[0].props.children[1];
assert(estimatedWeatherButton.props.children.includes("~"), "offline temperatures should be marked as estimates");
assert(estimatedWeatherButton.props.children.includes(0), "0°C must not be hidden as unavailable");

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
let fuelDismissals = 0;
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
    onToggleFuelAnimation: () => fuelDismissals++
  });
  const button = hud.props.children[0].props.children[0];
  assert.strictEqual(button.props.disabled, !low);
  assert.strictEqual(button.props.children[0].props.className.includes("hud-low-fuel-icon"), low);
  if (low) button.props.onClick();
}
assert.strictEqual(fuelDismissals, 3);
const fallbackHud = context.NativeCanbusHud({
  snapshot: { ...snapshot, syuBound: false, fuelRangeKm: null },
  fallbackFuelRangeKm: 65,
  isLowFuelAlert: true,
  onToggleFuelAnimation: () => fuelDismissals++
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

const shortcutStart = source.indexOf("function FloatingShortcut(");
const shortcutEnd = source.indexOf("\nvar QuickViewBar", shortcutStart);
assert(shortcutStart >= 0 && shortcutEnd > shortcutStart);
const shortcutStorage = new Map();
let hookIndex = 0;
const hooks = [];
const shortcutContext = {
  import_react: {
    useState(initial) {
      const index = hookIndex++;
      if (!(index in hooks)) hooks[index] = initial();
      return [hooks[index], value => { hooks[index] = value; }];
    },
    useRef(initial) {
      const index = hookIndex++;
      if (!(index in hooks)) hooks[index] = { current: initial };
      return hooks[index];
    }
  },
  import_jsx_runtime: context.import_jsx_runtime,
  getHudGlassTint: context.getHudGlassTint,
  getHudGlassDayTint: context.getHudGlassDayTint,
  getHudGlassHighlight: context.getHudGlassHighlight,
  window: {
    innerWidth: 320, innerHeight: 720,
    localStorage: {
      getItem: key => shortcutStorage.get(key) ?? null,
      setItem: (key, value) => shortcutStorage.set(key, value)
    }
  },
  console
};
vm.createContext(shortcutContext);
vm.runInContext(source.slice(shortcutStart, shortcutEnd), shortcutContext);
let activations = 0;
const renderShortcut = () => {
  hookIndex = 0;
  return shortcutContext.FloatingShortcut({
    storageKey: "widget", label: "Return", name: "CarPlay", side: "left",
    glassColor: "#4c1112", onActivate: () => activations++, onStorageError: () => assert.fail()
  });
};
let shortcut = renderShortcut();
assert.strictEqual(shortcut.props.children[1].props.children, "CarPlay");
const pointer = (x, y) => ({
  button: 0, pointerId: 1, clientX: x, clientY: y, stopPropagation() {},
  currentTarget: { getBoundingClientRect: () => ({ left: 8, top: 614, width: 102, height: 38 }), setPointerCapture() {} }
});
shortcut.props.onPointerDown(pointer(50, 630));
shortcut.props.onPointerMove(pointer(100, 400));
shortcut.props.onPointerUp(pointer(100, 400));
shortcut = renderShortcut();
shortcut.props.onClick(event);
assert.strictEqual(activations, 0, "dragging must not activate the shortcut");
const savedPosition = JSON.parse(shortcutStorage.get("widget"));
assert(Math.abs(savedPosition.x - 58 / 218) < 1e-8);
assert(Math.abs(savedPosition.y - 384 / 682) < 1e-8);
hooks.length = 0;
shortcut = renderShortcut();
assert.strictEqual(shortcut.props.style.left, `${savedPosition.x * 100}vw`, "dragged position must survive reload");
shortcut.props.onClick(event);
assert.strictEqual(activations, 1, "a tap must still activate the shortcut");

let ready = false;
let effect;
let timer;
let cancelled = false;
const readyContext = {
  import_react: {
    useState: () => [ready, value => { ready = value; }],
    useEffect: fn => { effect = fn; }
  },
  window: {
    setTimeout: (fn, delay) => { assert.strictEqual(delay, 450); timer = fn; return 7; },
    clearTimeout: id => { assert.strictEqual(id, 7); cancelled = true; }
  }
};
vm.createContext(readyContext);
vm.runInContext(source.slice(source.indexOf("function useShortcutsReady("), source.indexOf("\nvar QuickViewBar")), readyContext);
assert.strictEqual(readyContext.useShortcutsReady(true), false);
effect();
assert.strictEqual(readyContext.useShortcutsReady(false), false);
const cancel = effect();
timer();
assert.strictEqual(readyContext.useShortcutsReady(false), true);
assert.strictEqual(readyContext.useShortcutsReady(true), false, "loading hides shortcuts immediately");
effect();
assert.strictEqual(ready, false);
cancel();
assert(cancelled, "pending reveal is cancelled on loading changes or unmount");

const dismissalStart = source.indexOf("function useDismissedAnimation(");
const dismissalEnd = source.indexOf("\nfunction App()", dismissalStart);
assert(dismissalStart >= 0 && dismissalEnd > dismissalStart);
const stored = new Map();
let hookState;
const dismissalContext = {
  import_react: {
    useState(initial) {
      if (hookState === undefined) hookState = initial();
      return [hookState, value => { hookState = value; }];
    },
    useEffect(effect) { effect(); }
  },
  safeStorageGet: key => stored.get(key) ?? null,
  window: { localStorage: { setItem: (key, value) => stored.set(key, value) } },
  console
};
vm.createContext(dismissalContext);
vm.runInContext(source.slice(dismissalStart, dismissalEnd), dismissalContext);
const [initialDismissed, dismiss] = dismissalContext.useDismissedAnimation("fuel", false);
assert.strictEqual(initialDismissed, false);
assert.strictEqual(dismiss(), true);
hookState = undefined;
assert.strictEqual(dismissalContext.useDismissedAnimation("fuel", false)[0], true, "dismissal must survive a reload while the condition is unknown");
const [, show] = dismissalContext.useDismissedAnimation("fuel", false);
assert.strictEqual(show(), true);
assert.strictEqual(stored.get("fuel"), "false", "a second tap restores the animation");
const [, hideAgain] = dismissalContext.useDismissedAnimation("fuel", false);
hideAgain();
dismissalContext.useDismissedAnimation("fuel", true);
assert.strictEqual(stored.get("fuel"), "false", "a confirmed clear re-arms the animation");
assert.strictEqual(dismissalContext.useDismissedAnimation("fuel", false)[0], false);
console.log("HUD dock control checks passed");
