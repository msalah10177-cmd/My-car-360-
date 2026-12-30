const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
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
    isValidElement: value => Boolean(value && value.props),
    cloneElement: (element, props) => ({ ...element, props: { ...element.props, ...props } }),
    useState: initial => [typeof initial === "function" ? initial() : initial, () => {}],
    useRef: initial => ({ current: initial }),
    useEffect: () => {}
  },
  import_jsx_runtime: {
    jsx: (type, props) => ({ type, props }),
    jsxs: (type, props) => ({ type, props })
  },
  window: {},
  useVehicleSpeed: (speed, available) => available ? speed : null,
  Box: "Box", Car: "Car", Route: "Route", Settings: "Settings", Navigation: "Navigation", Moon: "Moon", Sun: "Sun"
};
vm.createContext(context);
vm.runInContext(source.slice(start, end), context);
const clockTime = new Date("2026-01-01T10:20:00Z");
assert.strictEqual(context.nextHudClockTime(clockTime, new Date("2026-01-01T10:20:35Z"), false), clockTime, "hidden seconds do not rerender the dashboard");
assert.notStrictEqual(context.nextHudClockTime(clockTime, new Date("2026-01-01T10:21:00Z"), false), clockTime, "the minute display still updates");
assert.notStrictEqual(context.nextHudClockTime(clockTime, new Date("2026-01-01T10:20:01Z"), true), clockTime, "visible seconds still update");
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
assert.strictEqual(context.getHudGlassTint("invalid"), "rgba(20, 29, 42, 0.78)");
assert.strictEqual(context.getHudGlassTint("#ff0000").endsWith(", 0.78)"), true);
assert(context.getHudGlassDayTint("#ff0000").endsWith(", 0.86)"), "day glass should remain opaque enough for readability");
assert(!/backdrop-filter\s*:/.test(hudCss), "HUD glass should not require live blur");
const sensorCheck = snapshot => context.VehicleSensorDiagnostic({ snapshot, isDayMode: false }).props.children.map(child => child.props.children);
assert.strictEqual(sensorCheck({ syuBound: false })[1], "FYT disconnected");
assert.strictEqual(sensorCheck({ syuBound: true, canbusProfile: 51, factoryInfo: { 107: 40 } })[1], "Profile 51; select MQB ALL Low");
assert.strictEqual(sensorCheck({ syuBound: true, canbusProfile: 160, factoryInfo: { 107: 0 } })[1], "MQB Low · raw 107: 0");
assert.strictEqual(sensorCheck({ syuBound: true, canbusProfile: 160, factoryInfo: {} })[1], "MQB Low · raw 107: --");
assert.strictEqual(sensorCheck({ syuBound: true, canbusProfile: 160, factoryInfo: { 107: 0 } })[0], "Outside: --   RPM: --", "unmapped values must not be presented as readings");
let modes = 0;
let settings = 0;
let infoToggles = 0;
const quickViews = { type: "quickViews" };
const hud = context.ClockHUD({
  currentTheme: { accentTextColor: "#fff" },
  showSpeedometer: false,
  quickViews,
  onToggleAppMode: () => modes++,
  onToggleInfo: () => infoToggles++,
  onToggleSettings: () => settings++
});
assert.strictEqual(context.HudSpeedValue({ gpsSpeed: 43.6, gpsAvailable: true, speedUnit: "kmh" }), 44);
assert.strictEqual(context.HudSpeedValue({ gpsSpeed: null, gpsAvailable: false, speedUnit: "kmh" }), "--");
assert(!source.slice(source.indexOf("var ClockHUD ="), end).includes("useVehicleSpeed("), "speed updates should not rerender the whole dashboard");
const shell = hud.props.children.find(child => child && child.props.className?.includes("hud-controls-shell"));
const dock = shell.props.children[1];
assert(dock);
assert.strictEqual(dock.props.children.length, 6);
assert.strictEqual(dock.props.children[0], quickViews);
const nativeHud = context.ClockHUD({
  currentTheme: { accentTextColor: "#fff" },
  showSpeedometer: false,
  quickViews,
  volumeSound: { available: true, volume: 12, muted: false },
  onVolumeCommand() {},
  onToggleAppMode() {},
  onToggleInfo() {},
  onToggleSettings() {}
});
const nativeDock = nativeHud.props.children.find(child => child && child.props.className?.includes("hud-controls-shell")).props.children[1];
assert.strictEqual(nativeDock.props.children[0].type, context.MuteButton);
assert.strictEqual(nativeDock.props.children[4], quickViews, "Quick Views should be between info and settings");
const modeContainer = dock.props.children[2];
assert(modeContainer.props.className.includes("hud-mode-container"));
const mode = modeContainer.props.children;
const rangeElement = { type: "range" };
const hudWithRange = context.ClockHUD({
  currentTheme: { accentTextColor: "#fff" },
  showSpeedometer: false,
  onToggleAppMode() {},
  fuelHud: rangeElement
});
const rangeShell = hudWithRange.props.children.find(child => child && child.props.className?.includes("hud-controls-shell"));
assert(rangeShell.props.children[0].props.children.includes(rangeElement), "range is grouped with the split shortcuts and dock");
assert.match(hudCss, /html\[data-aero-full-screen="false"\] \.hud-shortcut-row\s*\{[^}]*grid-template-columns:/s);
assert.match(hudCss, /html\[data-aero-full-screen="false"\] \.hud-shortcut-row \.hud-range\s*\{[^}]*grid-column:\s*2;/s);
assert.match(hudCss, /html\[data-aero-full-screen="false"\] \.hud-controls-shell \.hud-dock\s*\{[^}]*background:\s*transparent;/s);
assert.match(hudCss, /\.hud-range\s*\{[^}]*left:\s*50%;[^}]*bottom:\s*calc\(72px/s);
const infoButton = dock.props.children[3];
const settingsButton = dock.props.children[5];
const event = { stopPropagation() {}, preventDefault() {}, button: 0 };
mode.props.onClick(event);
assert.strictEqual(modes, 1);
assert.strictEqual(mode.props.onPointerDown, undefined, "mode must not have a hold-to-leave action");
assert.strictEqual(mode.props.children.length, 2, "mode must not contain the launcher icon");
assert.strictEqual(infoButton.props["aria-label"], "Vehicle info");
assert.strictEqual(infoButton.props["aria-pressed"], false);
infoButton.props.onClick(event);
assert.strictEqual(infoToggles, 1);
const openInfo = context.ClockHUD({ currentTheme: { accentTextColor: "#fff" }, showSpeedometer: false, infoOpen: true, onToggleInfo() {} });
assert.strictEqual(openInfo.props.children.find(child => child && child.props.className?.includes("hud-controls-shell")).props.children[1].props.children[3].props["aria-pressed"], true);
settingsButton.props.onClick(event);
assert.strictEqual(settings, 1);

const nativeActivity = fs.readFileSync(path.join(__dirname, "../app/src/main/java/com/aerodrive/headunit/MainActivity.kt"), "utf8");
const homeBridge = nativeActivity.slice(nativeActivity.indexOf("fun openHomeScreen()"), nativeActivity.indexOf("fun openAppPicker()"));
assert(homeBridge.includes("Intent.ACTION_MAIN") && homeBridge.includes("Intent.CATEGORY_HOME"), "native shortcut must launch the Android home intent");

const nativeStart = source.indexOf("var EMPTY_STATE = {", end);
const nativeEnd = source.indexOf("\nfunction useNativeCanbus()", nativeStart);
assert(nativeStart >= 0 && nativeEnd > nativeStart);
const thresholdStart = source.indexOf("var OIL_SERVICE_WARNING_KM =");
const thresholdEnd = source.indexOf("\n", thresholdStart);
assert(thresholdStart >= 0 && thresholdEnd > thresholdStart);
vm.runInContext(source.slice(thresholdStart, thresholdEnd), context);
vm.runInContext(source.slice(nativeStart, nativeEnd), context);
assert.strictEqual(context.parseNativePayload({ syuBound: false, sound: { available: true, volume: -1, muted: 1 } }).sound.available, false);
assert.strictEqual(context.parseNativePayload({ syuBound: true, sound: { available: true, volume: -1, muted: 1 } }).sound.volume, null);
assert.strictEqual(context.parseNativePayload({ syuBound: true, sound: { available: true, volume: -1, muted: 1 } }).sound.muted, null);
assert.strictEqual(context.parseNativePayload({ syuBound: true, canbusProfile: 160 }).canbusProfile, 160);
assert.strictEqual(context.parseNativePayload({ syuBound: false, canbusProfile: 160, outdoorTempC: 0 }).canbusProfile, null);
assert.strictEqual(context.parseNativePayload({ syuBound: false, outdoorTempC: 0 }).outdoorTempC, null);
assert.strictEqual(context.parseNativePayload({ maintenance: { candidateOilRaw: (1 << 24) | 50 } }).maintenance.candidateOilKm, 5000);
const overdue = context.parseNativePayload({ maintenance: { candidateOilRaw: (2 << 24) | (1 << 16) | 10 } }).maintenance;
assert.strictEqual(overdue.candidateOilKm, 1609.344);
assert.strictEqual(overdue.candidateOilOverdue, true);
assert.strictEqual(context.parseNativePayload({ maintenance: { candidateOilRaw: 50 } }).maintenance.candidateOilKm, null);
assert.strictEqual(context.parseNativePayload({ maintenance: { candidateOilRaw: (1 << 24) | (2 << 16) } }).maintenance.candidateOilKm, null);
assert.strictEqual(context.parseNativePayload({ maintenance: { candidateOilRaw: Infinity } }).maintenance.candidateOilKm, null);
assert.strictEqual(context.serviceAlertState(null), null);
assert.strictEqual(context.serviceAlertState({ km: 2001, overdue: false }), false);
assert.strictEqual(context.serviceAlertState({ km: 2000, overdue: false }), false);
assert.strictEqual(context.serviceAlertState({ km: 1999, overdue: false }), true);
assert.strictEqual(context.serviceAlertState({ km: 10000, overdue: true }), true);
for (const km of [1900, 0]) {
  const snapshot = context.parseNativePayload({ syuBound: true, maintenance: { candidateOilRaw: (1 << 24) | (km / 100) } });
  const reading = context.getServiceReading(true, snapshot, 12000);
  assert.strictEqual(reading.km, km);
  assert.strictEqual(reading.source, "vehicle", "a valid vehicle reading takes priority over manual input");
  assert.strictEqual(context.serviceAlertState(reading), true);
  assert.strictEqual(context.serviceStatusLabel(true, reading.km, reading.overdue), "KM remaining (last received)");
}
const nativeOverdue = context.getServiceReading(true, context.parseNativePayload({ syuBound: true, maintenance: { candidateOilRaw: (2 << 24) | 100 } }), 12000);
assert.strictEqual(context.serviceAlertState(nativeOverdue), true);
assert.strictEqual(context.serviceStatusLabel(true, nativeOverdue.km, nativeOverdue.overdue), "KM overdue (last received)");
for (const snapshot of [
  context.parseNativePayload({ syuBound: false, maintenance: { candidateOilRaw: (1 << 24) | 50 } }),
  context.parseNativePayload({ syuBound: true, maintenance: { candidateOilRaw: 50 } }),
  context.parseNativePayload({ syuBound: true })
]) {
  assert.strictEqual(context.getServiceReading(true, snapshot, 4900), null, "native must not fall back to manual entry");
}
assert.strictEqual(context.serviceStatusLabel(true, null, false), "unavailable");
assert.strictEqual(context.getServiceReading(false, context.parseNativePayload({}), 4900).km, 4900);
assert.strictEqual(context.serviceStatusLabel(false, 4900, false), "KM remaining (estimated)");
const sourceSwitch = context.parseNativePayload({ syuBound: true, maintenance: { candidateOilRaw: (1 << 24) | 60 } });
assert.strictEqual(context.serviceAlertState(context.getServiceReading(true, sourceSwitch, 4900)), false, "vehicle distance controls the warning when present");
assert.strictEqual(context.serviceAlertState(context.getServiceReading(true, context.parseNativePayload({ syuBound: false }), 4900)), null, "disconnect must not trigger the manual warning");
const vehicleZero = context.getServiceReading(true, context.parseNativePayload({ syuBound: true, maintenance: { candidateOilRaw: 1 << 24 } }), 12000);
assert.strictEqual(vehicleZero.km, 0, "zero is a valid vehicle service distance");
assert.strictEqual(vehicleZero.source, "vehicle");
assert.strictEqual(context.serviceAlertState(vehicleZero), true);
assert(source.includes('useDismissedAnimation("seat_cleared_oil_alarm_v1", false)'), "cleared oil alarm persists until explicitly restored");
assert.match(source, /if \(!nativeCanbus\.isNativeApk\) \{\s*manualService\.recordGpsSpeed\(speed, timestamp\);\s*return;/, "native oil distance must not use GPS");
assert(source.includes("serviceRemainingKm: serviceReading?.km ?? null") && source.includes("vehicleService: nativeCanbus.isNativeApk"), "settings must display the vehicle reading or unavailable");
const shortcutIcon = source.slice(source.indexOf('storageKey: "seat_return_widget_position"'), source.indexOf('// src/utils/storage.ts'));
assert(shortcutIcon.includes('fullScreen === false ?') && shortcutIcon.includes('src: "/assets/seat-logo.svg"'), "split shortcut retains the SEAT logo");
assert(shortcutIcon.includes('children: fullScreen === true ?') && shortcutIcon.includes('fill: "#34d399", stroke: "none"'), "full-screen shortcut uses the green play icon");
assert(!source.includes('seat_fullscreen_widget_size') && !source.includes('onSelectWidgetSize'), "previous widget size preference no longer changes the layout");
const fixedSizes = hudCss.match(/html\[data-aero-full-screen="true"\] \{([^}]*)\}/s)[1];
const sizeOf = (block, name) => Number(block.match(new RegExp(`--${name}: (\\d+)px`))[1]);
assert(sizeOf(fixedSizes, "hud-dock-size") === 65 && sizeOf(fixedSizes, "hud-widget-height") === 66, "full-screen uses the former large size");
assert(!hudCss.includes("data-aero-widget-size"), "there are no selectable size overrides");
assert.match(hudCss, /html\[data-aero-full-screen="true"\] \.hud-range > button > span \{ font-size: 16px; \}/, "remaining fuel range is larger only in full-screen");

const overlayStart = source.indexOf("var ControlOverlay =");
const overlayEnd = source.indexOf("\n// src/components/QuickViewBar.tsx", overlayStart);
assert(overlayStart >= 0 && overlayEnd > overlayStart);
const overlaySource = source.slice(overlayStart, overlayEnd);
const overlayContext = {
  import_react: {
    memo: component => component,
    useState: initial => [initial === "wallpapers" ? "settings" : initial === "" ? "4900" : initial, () => {}],
    useRef: initial => ({ current: initial })
  },
  import_jsx_runtime: {
    jsx: (type, props) => ({ type, props }),
    jsxs: (type, props) => ({ type, props }),
    Fragment: "Fragment"
  },
  serviceStatusLabel: context.serviceStatusLabel,
  window: { AeroDriveNative: { openVirtualDisplayTest: () => displayTests++ } }
};
let displayTests = 0;
for (const match of overlaySource.matchAll(/import_jsx_runtime\.jsxs?\)\(([A-Z]\w*),/g)) overlayContext[match[1]] = match[1];
vm.createContext(overlayContext);
vm.runInContext(overlaySource, overlayContext);
const descendants = node => {
  if (!node || typeof node !== "object") return [];
  const children = node.props?.children;
  return [node, ...(Array.isArray(children) ? children : [children]).flatMap(descendants)];
};
for (const vehicleService of [false, true]) {
  let entered;
  let toggled = 0;
  const overlay = overlayContext.ControlOverlay({
    isVisible: true, vehicleService, serviceRemainingKm: 6000, speedUnit: "kmh",
    serviceAlarmCleared: vehicleService, onToggleServiceAlarm: () => toggled++,
    onSetServiceRemainingKm: km => { entered = km; return true; }
  });
  const nodes = descendants(overlay);
  const displayTest = nodes.find(node => node.type === "button" && node.props.children === "Virtual display compatibility test");
  assert.strictEqual(Boolean(displayTest), vehicleService, "virtual display test is available only in the native app");
  if (displayTest) {
    displayTest.props.onClick();
    assert.strictEqual(displayTests, 1, "the native compatibility test opens when selected");
  }
  assert.strictEqual(nodes.some(node => node.props?.["aria-label"] === "Oil service kilometres remaining"), !vehicleService, "manual entry is only available in standalone mode");
  const setButton = nodes.find(node => node.type === "button" && node.props.children === "Set KM");
  if (!vehicleService) {
    setButton.props.onClick();
    assert.strictEqual(entered, 4900, "standalone manual input submits the entered kilometres");
  } else assert.strictEqual(setButton, undefined);
  const alarmButton = nodes.find(node => node.type === "button" && node.props.children === (vehicleService ? "Restore oil alarm" : "Clear oil alarm"));
  if (vehicleService) {
    assert.strictEqual(alarmButton, undefined, "native oil controls are in vehicle info");
  } else {
    assert(alarmButton);
    alarmButton.props.onClick();
    assert.strictEqual(toggled, 1);
  }
}

assert(source.includes("serviceAlert: isServiceAlert && !serviceAnimationDismissed"), "clearing hides the 3D service animation");
assert(source.includes("isServiceAlert && !serviceAnimationDismissed && !prevServiceAlertRef.current"), "cleared oil warnings must not chime");

const manualStored = new Map();
const manualListeners = new Map();
const manualHooks = [];
let manualHookIndex = 0;
let manualEffect;
let manualNow = 100000;
let storageFails = false;
const manualContext = {
  import_react: {
    useState(initial) {
      const index = manualHookIndex++;
      if (!(index in manualHooks)) manualHooks[index] = typeof initial === "function" ? initial() : initial;
      return [manualHooks[index], value => { manualHooks[index] = value; }];
    },
    useRef(initial) {
      const index = manualHookIndex++;
      if (!(index in manualHooks)) manualHooks[index] = { current: initial };
      return manualHooks[index];
    },
    useCallback: fn => fn,
    useEffect(effect) { manualEffect = effect; }
  },
  window: {
    localStorage: {
      getItem: key => manualStored.get(key) ?? null,
      setItem: (key, value) => {
        if (storageFails) throw new Error("storage unavailable");
        manualStored.set(key, value);
      }
    },
    addEventListener: (name, listener) => manualListeners.set(name, listener),
    removeEventListener: name => manualListeners.delete(name)
  },
  document: { hidden: false, addEventListener() {}, removeEventListener() {} },
  Date: { now: () => manualNow },
  console: { warn() {}, error() {} }
};
vm.createContext(manualContext);
const nativeHookEnd = source.indexOf("\n// src/hooks/useWeather.ts", nativeStart);
assert(nativeHookEnd > nativeEnd);
const manualStart = thresholdStart;
const manualEnd = source.indexOf("\nfunction useGpsSpeed(", manualStart);
assert(manualStart >= 0 && manualEnd > manualStart);
vm.runInContext(source.slice(manualStart, manualEnd), manualContext);
const renderManual = () => {
  manualHookIndex = 0;
  return manualContext.useManualService();
};
let manual = renderManual();
assert.strictEqual(manual.remainingKm, null, "a service interval must be entered rather than guessed");
const cleanupManual = manualEffect();
assert.strictEqual(manual.setManualRemaining(-1), false);
assert.strictEqual(manual.setManualRemaining(Infinity), false);
assert.strictEqual(manual.setManualRemaining(2000.05), true);
manual.recordGpsSpeed(10, 1000);
manual.recordGpsSpeed(10, 6000);
manual = renderManual();
assert(Math.abs(manual.remainingKm - 2000) < 1e-8, "GPS speed should reduce the service distance");
assert.strictEqual(context.serviceAlertState({ km: manual.remainingKm, overdue: false }), false);
manual.recordGpsSpeed(10, 11000);
manual = renderManual();
assert.strictEqual(context.serviceAlertState({ km: manual.remainingKm, overdue: false }), true);
assert.strictEqual(manualStored.get("seat_manual_service_remaining_km_v1"), "1999.95000", "threshold crossing is saved");
manual.recordGpsSpeed(null, 12000);
manual.recordGpsSpeed(10, 13000);
manual.recordGpsSpeed(10, 35000);
assert(Math.abs(renderManual().remainingKm - 1999.95) < 1e-8, "missing data and long gaps must not add distance");
manual.recordGpsSpeed(100, 36000);
manual.recordGpsSpeed(10, 37000);
assert(Math.abs(renderManual().remainingKm - 1999.95) < 1e-8, "invalid speed must reset the sample");
manual.recordGpsSpeed(10, 38000);
manualListeners.get("pagehide")();
manualHooks.length = 0;
manual = renderManual();
assert(Math.abs(manual.remainingKm - 1999.94) < 1e-8, "backgrounding saves the accumulated estimate");
storageFails = true;
assert.strictEqual(manual.setManualRemaining(4000), true);
assert.strictEqual(renderManual().storageError, true, "failed persistence must be visible");
storageFails = false;
cleanupManual();

const gpsEffects = [];
const serviceSpeeds = [];
const warningSpeeds = [];
let gpsSuccess, gpsError;
const gpsContext = {
  import_react: {
    useState: initial => [typeof initial === "function" ? initial() : initial, () => {}],
    useRef: initial => ({ current: initial }),
    useCallback: fn => fn,
    useEffect: effect => gpsEffects.push(effect)
  },
  safeStorageGet: () => null,
  safeStorageSet() {},
  navigator: { geolocation: {
    watchPosition: (success, error) => { gpsSuccess = success; gpsError = error; return 1; },
    clearWatch() {}
  } },
  window: { addEventListener() {}, removeEventListener() {} },
  document: { hidden: false, body: { classList: { contains: () => false } } },
  Date: { now: () => 100000 },
  console
};
vm.createContext(gpsContext);
const gpsStart = source.indexOf("function getCardinalDirection(");
const gpsEnd = source.indexOf("// src/hooks/useNativeCanbus.ts", gpsStart);
assert(gpsStart >= 0 && gpsEnd > gpsStart);
vm.runInContext(source.slice(gpsStart, gpsEnd), gpsContext);
gpsContext.useGpsSpeed(true, (speed, timestamp, accuracy, displayed) => {
  serviceSpeeds.push([speed, timestamp]);
  warningSpeeds.push(displayed);
});
const stopGps = gpsEffects.at(-1)();
gpsSuccess({ timestamp: 1000, coords: { latitude: 30, longitude: 31, speed: 10, heading: null } });
assert.deepStrictEqual(serviceSpeeds.at(-1), [10, 1000], "GPS service distance must update even when CANBus is connected");
gpsSuccess({ timestamp: 2000, coords: { latitude: 30, longitude: 31, speed: null, heading: null } });
assert.strictEqual(warningSpeeds.at(-1), 0, "derived zero speed matches the displayed speed");
gpsSuccess({ timestamp: 3000, coords: { latitude: 30, longitude: 31, speed: 0.28, heading: null } });
assert.strictEqual(warningSpeeds.at(-1), 1, "nonzero displayed speed stops the warning");
gpsError({ code: 1, PERMISSION_DENIED: 1 });
assert.strictEqual(serviceSpeeds.at(-1)[0], null, "GPS errors reset the distance sample");
assert.strictEqual(warningSpeeds.at(-1), undefined, "GPS errors invalidate the warning speed");
stopGps();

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
  calculateDistanceMeters: gpsContext.calculateDistanceMeters,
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
weatherEffects.at(-2)();
assert.strictEqual(weatherStorage.has("aerodrive_last_coords"), false, "offline startup must not save a fabricated location");
weatherStorage.set("aerodrive_last_coords", JSON.stringify({ latitude: 30, longitude: 31 }));
weatherStorage.set("aerodrive_hourly_weather_v1", JSON.stringify({ latitude: 30, longitude: 31, hours: [{ time: Date.now(), temperatureC: 0, weatherCode: 0, isDay: true }] }));
assert.strictEqual(weatherContext.useWeather("kmh", null).temperature, 0, "a real 0°C forecast remains valid");
assert.strictEqual(weatherContext.useWeather("mph", null).temperature, 32, "forecast temperature converts to Fahrenheit");
weatherStorage.set("aerodrive_hourly_weather_v1", JSON.stringify({ latitude: 30, longitude: 31, hours: [{ time: Date.now(), temperatureC: null, weatherCode: 0, isDay: true }] }));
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
assert(speedTop.props.children.find(child => child?.props?.className?.includes("hud-speed")), "speed card should follow the top cards in the same layout");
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
  weather: { weatherCode: 0, isDay: true, temperature: 0, tempUnit: "C", source: "forecast" }
});
const estimatedWeatherTop = estimatedWeatherHud.props.children.find(child => child && child.props.className?.includes("hud-top"));
const estimatedWeatherButton = estimatedWeatherTop.props.children[0].props.children[0].props.children[1];
assert(!estimatedWeatherButton.props.children.includes("~"), "offline temperatures should not display a tilde");
assert(estimatedWeatherButton.props.title.includes("forecast"), "offline temperatures must remain identifiable as forecasts");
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
const clearedFuelButton = context.NativeCanbusHud({
  snapshot: { ...snapshot, fuelRangeKm: 39 },
  isDayMode: false,
  fuelAnimationDismissed: true,
  onToggleFuelAnimation: () => fuelDismissals++
}).props.children[0].props.children[0];
assert.strictEqual(clearedFuelButton.props.disabled, false, "remaining range stays tappable to restore the warning");
assert(!clearedFuelButton.props.children[0].props.className.includes("hud-low-fuel-icon"), "cleared fuel warning stops flashing");
assert(clearedFuelButton.props["aria-label"].includes("restore fuel warning"));
clearedFuelButton.props.onClick();
assert.strictEqual(fuelDismissals, 4);
assert(source.includes("const activeFuelWarning = isLowFuelAlert && !fuelAnimationDismissed") &&
  source.includes("nativeCanbus.anyDoorOpen, activeFuelWarning,") &&
  source.includes("lowFuelAlert: activeFuelWarning") &&
  source.includes("if (activeFuelWarning && !prevLowFuelAlertRef.current)"),
  "dismissal controls the ambient warning, 3D warning and sound");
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
