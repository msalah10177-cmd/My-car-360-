const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
const css = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/hud.css"), "utf8");
assert.match(css, /\.vehicle-info\.vehicle-info-split\s*\{[^}]*top:\s*50%;[^}]*left:\s*2%;[^}]*width:\s*min\(230px,\s*70%\);[^}]*transform:\s*translateY\(-50%\)/s);
const speedStart = source.indexOf("function selectDisplaySpeed(");
const speedEnd = source.indexOf("\nfunction useNativeCanbus(", speedStart);
assert(speedStart >= 0 && speedEnd > speedStart, "vehicle speed selector should be defined");
const speedContext = { Number };
vm.createContext(speedContext);
vm.runInContext(source.slice(speedStart, speedEnd), speedContext);
const selectDisplaySpeed = speedContext.selectDisplaySpeed;
assert.strictEqual(selectDisplaySpeed(0, 42, true, "kmh"), 0, "live CANBus zero must take priority over GPS");
assert.strictEqual(selectDisplaySpeed(85, 42, true, "kmh"), 85, "live vehicle speed must take priority over GPS");
assert(Math.abs(selectDisplaySpeed(100, 42, true, "mph") - 62.1371) < 1e-9, "CANBus km/h must convert to the selected display unit");
assert.strictEqual(selectDisplaySpeed(null, 42, true, "kmh"), 42, "GPS remains the fallback without CANBus speed");
assert.strictEqual(selectDisplaySpeed(null, 42, false, "kmh"), null, "speed stays unavailable without either source");
assert.strictEqual(selectDisplaySpeed(351, 42, true, "kmh"), 42, "out-of-range CANBus values fall back to GPS");
const snap = { syuBound: true, doors: { fl: false }, vehicleSpeedKmh: 30 };
assert.strictEqual(speedContext.nonSpeedSnapshotSignature(snap), speedContext.nonSpeedSnapshotSignature({ ...snap, vehicleSpeedKmh: 45 }), "speed-only changes do not rerender the parent snapshot");
assert.notStrictEqual(speedContext.nonSpeedSnapshotSignature(snap), speedContext.nonSpeedSnapshotSignature({ ...snap, doors: { fl: true } }), "door changes still update the parent snapshot");
let vehicleSpeed = null;
let speedEffect;
let speedListener;
const hookContext = {
  Number, JSON,
  import_react: {
    useState: () => [vehicleSpeed, value => { vehicleSpeed = value; }],
    useEffect: effect => { speedEffect = effect; }
  },
  window: {
    addEventListener: (_name, listener) => { speedListener = listener; },
    removeEventListener: (_name, listener) => { if (speedListener === listener) speedListener = null; },
    AeroDriveNative: { getCanbusJson: () => JSON.stringify({ syuBound: true, vehicleSpeedKmh: 50 }) }
  },
  console
};
vm.createContext(hookContext);
vm.runInContext(source.slice(speedStart, speedEnd), hookContext);
hookContext.useVehicleSpeed(30, true, "kmh");
const cleanupSpeed = speedEffect();
assert.strictEqual(hookContext.useVehicleSpeed(30, true, "kmh"), 50, "initial CANBus reading is delivered to the isolated consumer");
speedListener({ detail: { syuBound: true, vehicleSpeedKmh: 75 } });
assert.strictEqual(hookContext.useVehicleSpeed(30, true, "kmh"), 75, "speed updates reach consumers");
speedListener({ detail: { syuBound: false, vehicleSpeedKmh: 75 } });
assert.strictEqual(hookContext.useVehicleSpeed(30, true, "kmh"), 30, "disconnect falls back to GPS");
speedListener({ detail: { syuBound: true, vehicleSpeedKmh: 351 } });
assert.strictEqual(hookContext.useVehicleSpeed(null, false, "kmh"), null, "invalid values are unavailable");
cleanupSpeed();
assert.strictEqual(speedListener, null, "speed listener is removed on unmount");
const sceneRefs = [];
let sceneHookIndex = 0;
const sceneEffects = [];
let sceneListener;
let sceneNow = 100;
let sceneWakes = 0;
const sceneContext = {
  Number, JSON,
  performance: { now: () => sceneNow },
  import_react: {
    useRef: value => sceneRefs[sceneHookIndex++] ?? (sceneRefs[sceneHookIndex - 1] = { current: value }),
    useEffect: effect => { sceneEffects.push(effect); }
  },
  window: {
    addEventListener: (_name, listener) => { sceneListener = listener; },
    removeEventListener: (_name, listener) => { if (sceneListener === listener) sceneListener = null; },
    AeroDriveNative: { getCanbusJson: () => JSON.stringify({ syuBound: true, vehicleSpeedKmh: 50 }) }
  },
  console
};
vm.createContext(sceneContext);
vm.runInContext(source.slice(speedStart, speedEnd), sceneContext);
const sceneSpeed = { current: 0 }, previousKmh = { current: 0 }, braking = { current: 0 };
const wakeScene = { current: () => { sceneWakes++; } };
sceneContext.useSceneVehicleSpeed(20, true, "kmh", sceneSpeed, previousKmh, braking, wakeScene);
const cleanupScene = sceneEffects[0]();
sceneEffects[1]();
assert.strictEqual(sceneSpeed.current, 50, "scene uses the initial CAN speed");
sceneListener({ detail: { syuBound: true, vehicleSpeedKmh: 80 } });
assert.strictEqual(sceneSpeed.current, 80);
sceneNow = 200;
sceneListener({ detail: { syuBound: true, vehicleSpeedKmh: 40 } });
assert.strictEqual(sceneSpeed.current, 40);
assert.strictEqual(braking.current, 1500, "deceleration still triggers brake lights");
const wakesBeforeDuplicate = sceneWakes;
sceneListener({ detail: { syuBound: true, vehicleSpeedKmh: 40 } });
assert.strictEqual(sceneWakes, wakesBeforeDuplicate, "unchanged speed does not request another frame");
sceneListener({ detail: { syuBound: false } });
assert.strictEqual(sceneSpeed.current, 20, "scene falls back to GPS on disconnect");
sceneHookIndex = 0;
sceneEffects.length = 0;
sceneContext.useSceneVehicleSpeed(30, true, "mph", sceneSpeed, previousKmh, braking, wakeScene);
sceneEffects[1]();
assert.strictEqual(sceneSpeed.current, 30, "changed GPS speed and units reach the scene");
assert(Math.abs(previousKmh.current - 48.2802) < .001);
sceneListener({ detail: { syuBound: true, vehicleSpeedKmh: 100 } });
assert(Math.abs(sceneSpeed.current - 62.1371) < .001, "CAN speed is converted to the display unit");
sceneListener({ detail: { syuBound: true, vehicleSpeedKmh: 400 } });
assert.strictEqual(sceneSpeed.current, 30, "invalid CAN speed falls back to GPS");
cleanupScene();
assert.strictEqual(sceneListener, null);
let period = "start";
let sportMode = false;
const context = {
  import_react: {
    memo: component => component,
    useState: initial => typeof initial === "function" ? [initial(), () => {}] : [period, next => { period = next; }],
    useEffect: () => {}
  },
  import_jsx_runtime: {
    jsx: (type, props) => ({ type, props }),
    jsxs: (type, props) => ({ type, props })
  },
  window: { __aeroFullScreen: true },
  useVehicleSpeed: gpsSpeed => gpsSpeed,
  Fuel: "fuel-icon", Wrench: "wrench-icon"
};
vm.createContext(context);
const serviceStart = source.indexOf("function decodeCandidateOil(");
const serviceEnd = source.indexOf("\nfunction serviceAlertState(", serviceStart);
const infoStart = source.indexOf("function formatDriveTime(");
const infoEnd = source.indexOf("\nvar NativeCanbusHud", infoStart);
const cameraStart = source.indexOf("function setInfoCameraOffset(");
const cameraEnd = source.indexOf("\nfunction captureSceneSnapshot(", cameraStart);
assert(serviceStart >= 0 && serviceEnd > serviceStart && infoStart >= 0 && infoEnd > infoStart && cameraStart >= 0 && cameraEnd > cameraStart);
vm.runInContext(source.slice(serviceStart, serviceEnd) + source.slice(infoStart, infoEnd) + source.slice(cameraStart, cameraEnd), context);

assert.strictEqual(context.formatFactoryTrip((1 << 29) | 177, "fuel"), "17.7 km/L");
assert.strictEqual(context.formatFactoryTrip(640, "range"), "640 km");
assert.strictEqual(context.formatFactoryTrip(31, "distance"), "31 km");
assert.strictEqual(context.formatFactoryTrip(43, "time"), "43m");
assert.strictEqual(context.formatFactoryTrip(44, "speed"), "44 km/h");
assert.strictEqual(context.formatFactoryTrip(65535, "fuel"), "--");
assert.strictEqual(context.formatFactoryTrip(null, "speed"), "--");
assert.strictEqual(context.formatFactoryTrip(-1, "time"), "--");
assert.strictEqual(context.formatFactoryService((1 << 24) | 50), "5,000 km remaining");
assert.strictEqual(context.formatFactoryService((2 << 24) | 10), "1,000 km overdue");
assert.strictEqual(context.formatFactoryService(0), "--");

const snapshot = { syuBound: true, factoryInfo: { 97: (1 << 29) | 177, 100: 43, 107: (1 << 29) | 123, 108: 300, 109: 99, 110: 61, 111: 55, 170: (1 << 24) | 50 } };
let alarmToggles = 0;
let panel = context.VehicleInfoPanel({ snapshot, isDayMode: false, onToggleServiceAlarm: () => alarmToggles++ });
let rows = panel.props.children[3].props.children;
assert.strictEqual(panel.props.children[0].props.children, "Car info");
assert.strictEqual(rows[0].props.children[1].props.children, "17.7 km/L");
assert.strictEqual(rows.length, 6);
assert.strictEqual(rows[5].props.children[0].props.children, "Oil service distance");
assert.strictEqual(rows[5].props.children[1].props.children, "5,000 km remaining");
assert.strictEqual(rows[5].type, "button");
assert.strictEqual(rows[5].props["aria-pressed"], false);
rows[5].props.onClick();
assert.strictEqual(alarmToggles, 1);
context.window.__aeroFullScreen = false;
panel = context.VehicleInfoPanel({ snapshot, isDayMode: false, viewsOpen: true, serviceAlarmCleared: true });
assert(panel.props.className.includes("vehicle-info-split"));
assert.strictEqual(panel.props.children[3].props.children[5].props["aria-pressed"], true);
context.window.__aeroFullScreen = true;
panel = context.VehicleInfoPanel({ snapshot, isDayMode: false });
assert(!panel.props.className.includes("vehicle-info-split"));
assert.strictEqual(panel.props.children[3].props.children[5].props.title, "Clear oil alarm (does not reset vehicle service)");
assert.strictEqual(panel.props.onTouchStart, undefined);
assert.strictEqual(panel.props.onTouchEnd, undefined);
assert.strictEqual(panel.props.children[2].props.children[0].props["aria-pressed"], true);
panel.props.children[2].props.children[1].props.onClick();
panel = context.VehicleInfoPanel({ snapshot, isDayMode: false });
rows = panel.props.children[3].props.children;
assert.strictEqual(panel.props.children[2].props.children[1].props["aria-pressed"], true);
assert.deepStrictEqual(Array.from(rows, row => row.props.children[1].props.children), ["12.3 km/L", "300 km", "99 km", "1h 01m", "55 km/h", "5,000 km remaining"]);
panel.props.children[2].props.children[0].props.onClick();
assert.strictEqual(period, "start");
panel = context.VehicleInfoPanel({ snapshot: { ...snapshot, syuBound: false }, isDayMode: false });
assert.strictEqual(panel.props.children[3].props.children[0].props.children[1].props.children, "--");
assert.strictEqual(panel.props.children[3].props.children[5].props.children[1].props.children, "--");
panel = context.VehicleInfoPanel({ snapshot: { ...snapshot, syuBound: false }, lastOilRaw: (1 << 24) | 50, isDayMode: false });
assert.strictEqual(panel.props.children[3].props.children[5].props.children[1].props.children, "5,000 km remaining (last saved; may be outdated)");
panel = context.VehicleInfoPanel({ snapshot, lastOilRaw: (1 << 24) | 60, isDayMode: false });
assert.strictEqual(panel.props.children[3].props.children[5].props.children[1].props.children, "5,000 km remaining");
panel = context.VehicleInfoPanel({ snapshot, isDayMode: false, onSportMode: value => { sportMode = value; } });
panel.props.children[1].props.children[1].props.onClick();
panel = context.VehicleInfoPanel({ snapshot, isDayMode: false, sportMode });
assert.strictEqual(panel.props.children[1].props.children[1].props["aria-pressed"], true);
assert(panel.props.className.includes("vehicle-info-sport"));
assert.strictEqual(panel.props.children[3], false);
const cluster = context.SportCluster({ gpsSpeed: 80, speedUnit: "kmh", rangeKm: 320, accent: "#2266ff", doorAlert: true, oilAlert: true });
assert.strictEqual(cluster.props.children.props.value, 80);
const gauge = context.SportGauge(cluster.props.children.props);
assert.strictEqual(gauge.props["aria-label"], "Speed 80 KM/H");
assert.strictEqual(gauge.props.children[3].props.children[0].props.children.type, "fuel-icon");
assert.strictEqual(gauge.props.children[3].props.children[1].props.children, "320 KM");
assert.strictEqual(gauge.props.children[3].props["aria-label"], "Range 320 kilometres");
assert.strictEqual(context.SportGauge({ value: 0, unit: "KM/H", rangeKm: null }).props.children[3].props.children[1].props.children, "--");
const artwork = gauge.props.children[0].props.children;
const face = context.SportGaugeFace(artwork[0].props).props.children;
assert.strictEqual(artwork[0].type, context.SportGaugeFace);
assert.strictEqual(face[1].props.fill, "#000000");
assert.strictEqual(face[2].props.href, "/assets/sport-gauge-face.png");
assert.strictEqual(face[3].props.fill, "#2266ff");
assert.strictEqual(face[3].props.mask, "url(#sport-gauge-face-accent)");
const logoRing = face.find(child => child?.props?.className === "sport-gauge-logo-ring");
assert.strictEqual(logoRing.type, "circle");
assert.strictEqual(logoRing.props.stroke, "#2266ff");
assert.strictEqual(logoRing.props.fill, "none");
const dayGauge = context.SportGauge({ value: 80, unit: "KM/H", isDayMode: true, rangeKm: 320, accent: "#2266ff" });
assert(dayGauge.props.className.includes("sport-gauge-day"));
const dayFace = context.SportGaugeFace(dayGauge.props.children[0].props.children[0].props).props.children;
assert.strictEqual(dayFace[1].props.fill, "#ffffff");
assert.strictEqual(dayFace[3].props.fill, "#2266ff");
assert.match(css, /\.sport-gauge-day \.sport-gauge-face-art\s*\{\s*filter:\s*invert\(1\)/);
const segments = face.filter(child => child?.props?.className === "sport-gauge-fuel-segment");
assert.deepStrictEqual(Array.from(segments, segment => segment.props.style.opacity), [1, 1, 1, 1, 0, 0, 0, 0]);
const daySegments = dayFace.filter(child => child?.props?.className === "sport-gauge-fuel-segment");
assert.deepStrictEqual(Array.from(daySegments, segment => segment.props.style.opacity), [1, 1, 1, 1, 0, 0, 0, 0]);
assert(daySegments.every(segment => segment.props.children.props.children[1].props.fill === "#111111"));
assert(daySegments.every(segment => segment.props.children.props.children[0].props.className === "sport-gauge-fuel-art"));
assert.match(css, /\.sport-gauge-day \.sport-gauge-fuel-art\s*\{\s*filter:\s*brightness\(0\)/);
const needle = gauge.props.children[1];
assert.strictEqual(needle.props.style.transform, "rotate(0deg)");
assert.strictEqual(needle.props.children[3].props.fill, "#2266ff");
const glowLayer = needle.props.children[1];
const glow = glowLayer.props.children;
assert.strictEqual(glowLayer.props.clipPath, "url(#sport-gauge-rim-clip)");
assert.strictEqual(glow.type, "path");
assert.strictEqual(glow.props.className, "sport-gauge-needle-glow");
assert.strictEqual(glow.props.stroke, "#2266ff");
assert.strictEqual(glow.props.filter, "url(#sport-gauge-rim-blur)");
assert.strictEqual(dayGauge.props.children[1].props.children[1].props.children.props.stroke, "#2266ff");
assert(!source.includes("sport-gauge-needle-dot"));
const midX = (237.6 + 311) / 2 - 619, midY = (210.7 + 150.4) / 2 - 600;
const needleDirection = Math.atan2(224 - 600, 310 - 619);
assert(Math.abs(Math.atan2(midY, midX) - needleDirection) < .001, "rim glow points in the needle's direction");
assert(Math.hypot(midX, midY) > 535 && Math.hypot(midX, midY) < 550, "glow is near the inner rim");
assert(Math.abs(parseFloat(context.SportGauge({ value: 20, unit: "KM/H" }).props.children[1].props.style.transform.slice(7)) + 72.6) < 1e-9);
assert.strictEqual(dayGauge.props.children[1].props.children[3].props.fill, "#2266ff");
assert.strictEqual(dayGauge.props.children[1].props.children[2].props.fill, "#2266ff");
assert.strictEqual(dayGauge.props.children[1].props.children[2].props.mask, "url(#sport-gauge-needle-day)");
assert.strictEqual(dayGauge.props.children[1].props.children[0].props.children[1].props.style.maskType, "alpha");
assert.strictEqual(needle.props.children[2].props.href, "/assets/sport-gauge-needle.png");
assert(!/\.sport-gauge-day \.sport-gauge-needle-art\s*\{[^}]*brightness\(0\)/.test(css));
assert.match(css, /\.sport-gauge-needle\s*\{[^}]*will-change:\s*transform/s);
assert(segments.every(segment => segment.props.children.props.children[1].props.fill === "#2266ff"));
const redFace = context.SportGaugeFace(context.SportGauge({ value: 0, unit: "KM/H", accent: "#ff0000" }).props.children[0].props.children[0].props).props.children;
assert.strictEqual(redFace[3].props.fill, "#ff0000");
const nextGauge = context.SportGauge({ ...cluster.props.children.props, value: 100 });
assert.notStrictEqual(nextGauge.props.children[1].props.style.transform, needle.props.style.transform);
assert.strictEqual(nextGauge.props.children[1].props.children[1].props.children.props.stroke, "#2266ff");
assert.deepStrictEqual(nextGauge.props.children[0].props.children[0].props, artwork[0].props, "speed changes leave the memoized face props unchanged");
assert.match(source, /accent: ambientWallpaper\?\.enabled \? ambientWallpaper\.color : customColorHex \|\| currentTheme\.accentTextColor/);
assert.strictEqual(context.sportGaugeAngleKmh(0), -135);
assert.strictEqual(context.sportGaugeAngleKmh(120), 0);
assert.strictEqual(context.sportGaugeAngleKmh(240), 96);
assert.strictEqual(context.sportGaugeAngleKmh(500), 96);
assert.strictEqual(context.sportRangeFraction(320), .5);
assert.strictEqual(context.sportRangeFraction(900), 1);
assert.strictEqual(context.sportRangeFraction(null), null);
assert.strictEqual(context.sportRangeFraction(-1), null);
const warnings = gauge.props.children[4].props.children;
assert.deepStrictEqual(Array.from(warnings).slice(1).map(slot => slot.props.children.props["aria-label"]),
  ["Clear oil service warning"]);
assert.strictEqual(warnings[0].props.children.type, context.SportDoorIcon);
assert.strictEqual(context.SportDoorIcon({}).props["aria-label"], "Door, hood, or trunk open");
const doorIcon = context.SportDoorIcon({ doors: { fr: true, rl: true, trunk: true, fl: false } });
assert.strictEqual(doorIcon.props["aria-label"], "Open: front right door, rear left door, trunk");
assert.deepStrictEqual(Array.from(doorIcon.props.children.props.children[1], path => path.props["data-door"]), ["fr", "rl", "trunk"]);
assert.strictEqual(context.SportGauge({ value: .4, unit: "KM/H" }).props.children[5].props.children, "P");
assert.strictEqual(context.SportGauge({ value: 12, unit: "KM/H" }).props.children[5].props.children, "D");
assert.match(css, /\.sport-gauge\s*\{[^}]*color:\s*#f8fafc/s);
assert.match(css, /\.sport-gauge-day\s*\{\s*color:\s*#141414/);
assert.doesNotMatch(css, /\.sport-gear-[dp]\s*\{/);
assert(context.SportGauge({ value: 12, unit: "KM/H", isDayMode: true }).props.className.includes("sport-gauge-day"));
assert(!context.SportGauge({ value: null, unit: "KM/H" }).props.children[5]);
assert.strictEqual(warnings[1].props.children.props.children.type, "wrench-icon");
let fuelToggles = 0;
for (const rangeKm of [81, 80, 79.9, 20, 19.9, 0]) {
  const lowGauge = context.SportGauge({ value: 0, unit: "KM/H", rangeKm, lowFuel: true, fuelAlert: true, onDismissFuel: () => fuelToggles++ });
  const fuelButton = lowGauge.props.children[3].props.children[0];
  const lowFace = context.SportGaugeFace(lowGauge.props.children[0].props.children[0].props).props.children;
  const lowSegments = lowFace.filter(child => child?.props?.className === "sport-gauge-fuel-segment");
  const pump = lowFace.find(child => child?.type === "svg" && child.props.x === 915);
  assert.strictEqual(fuelButton.props["aria-label"], "Clear fuel warning");
  assert.strictEqual(fuelButton.props.className, undefined, "range icon keeps its normal color");
  assert.strictEqual(lowSegments[0].props.style.opacity, Math.min(1, rangeKm / 640 * 8), "range segment keeps its normal display");
  assert.strictEqual(lowSegments[0].props.children.props.children[1].props.fill, "#ff3030", "segment uses the normal accent");
  assert.strictEqual(Boolean(pump), rangeKm < 80);
  if (pump) {
    const warning = pump.props.children[2];
    assert.strictEqual(warning.props.fill, rangeKm < 20 ? "#ff3030" : "#ff9f1c");
    assert.strictEqual(warning.props.className, "sport-fuel-flash");
  }
  assert.strictEqual(lowGauge.props.children[4].props.children.length, 2, "no separate fuel warning icon");
  fuelButton.props.onClick();
}
assert.strictEqual(fuelToggles, 6);
const dayWarning = context.SportGaugeFace({ rangeKm: 19, isDayMode: true, accent: "#2266ff", fuelAlert: true }).props.children.find(child => child?.type === "svg" && child.props.x === 915);
assert.strictEqual(dayWarning.props.children[1].props.fill, "#ffffff");
assert.strictEqual(dayWarning.props.children[2].props.fill, "#ff3030");
for (const props of [{ rangeKm: 19, fuelAlert: false }, { rangeKm: null, fuelAlert: true }]) {
  const children = context.SportGaugeFace({ ...props, isDayMode: false, accent: "#2266ff" }).props.children;
  assert(!children.some(child => child?.type === "svg" && child.props.x === 915), "no pump warning when dismissed or range is unavailable");
}
const clearedGauge = context.SportGauge({ value: 0, unit: "KM/H", rangeKm: 5, lowFuel: true, fuelAlert: false, onDismissFuel: () => fuelToggles++ });
assert.strictEqual(clearedGauge.props.children[3].props.children[0].props["aria-label"], "Restore fuel warning");
clearedGauge.props.children[3].props.children[0].props.onClick();
assert.strictEqual(fuelToggles, 7);
assert.strictEqual(context.SportGauge({ value: 0, unit: "KM/H", rangeKm: 81 }).props.children[3].props.children[0].props.disabled, true);
assert.match(css, /\.sport-fuel-flash\s*\{\s*animation:\s*sport-fuel-flash/);
assert.match(css, /@media \(prefers-reduced-motion: reduce\)\s*\{[^}]*\}[^}]*\.sport-fuel-flash\s*\{\s*animation:\s*none/s);
const mphGauge = context.SportGauge({ value: 80 / 1.609344, unit: "MPH", rangeKm: null });
assert.strictEqual(mphGauge.props.children[1].props.style.transform, "rotate(0deg)");
assert(context.SportGaugeFace(mphGauge.props.children[0].props.children[0].props).props.children.filter(child => child?.props?.className === "sport-gauge-fuel-segment").every(segment => segment.props.style.opacity === 0));
const unavailable = context.SportCluster({ gpsSpeed: null, speedUnit: "mph" });
assert.strictEqual(unavailable.props.children.props.value, null);
const unavailableGauge = context.SportGauge(unavailable.props.children.props);
assert.strictEqual(unavailableGauge.props["aria-label"], "Speed unavailable MPH");
assert.strictEqual(unavailableGauge.props.children[1], false);
assert(!source.includes("simulatedSportRpm"));
assert(source.includes("showSpeedometer: showSpeedometer && !sportActive"));
panel = context.VehicleInfoPanel({ snapshot, isDayMode: false, sportMode: true, sportEnabled: false });
assert.strictEqual(panel.props.children[1], false, "Classic hides the sport tab");
assert.strictEqual(panel.props.children[3].props.className, "vehicle-info-grid");
context.window.__aeroFullScreen = false;
panel = context.VehicleInfoPanel({ snapshot, isDayMode: false, sportMode: true });
assert.strictEqual(panel.props.children[1], false, "sport tab is hidden in split screen");
assert.strictEqual(panel.props.children[3].props.className, "vehicle-info-grid");
assert.match(source, /const sportActive = infoOpen && sportMode && sportEnabled && sportFullScreen/);
assert.match(source, /infoOpen: infoOpen && !sportActive/);
assert.match(source, /infoOpen && !sportActive && !loading && !controlsVisible && !showModelPickerModal.*VehicleInfoPanel/);
assert.match(source, /sportActive && !loading && !controlsVisible && !showModelPickerModal.*SportCluster/);
assert.match(source, /fuelHud: !sportActive && !controlsVisible && !quickMenuOpen && !showModelPickerModal.*NativeCanbusHud/, "the separate range widget is hidden in sport only");
assert.match(source, /rangeKm: knownFuelRange \?\? \(isLowFuelAlert && Number\.isFinite\(fuelRemainingKm\) \? fuelRemainingKm : null\)/, "the sport gauge retains the low-fuel fallback");
assert.match(css, /\.sport-cluster\s*\{[^}]*right:\s*21\.5%;[^}]*transform:\s*translate\(50%, -50%\)/s, "the gauge is centered on the Info panel");
const nativeSource = fs.readFileSync(path.join(__dirname, "../app/src/main/java/com/aerodrive/headunit/FytCanbusManager.kt"), "utf8");
const infoCodes = nativeSource.match(/INFO_CODES = listOf\(([^)]+)\)/)[1].split(",").map(Number);
assert([97, 98, 99, 100, 101, 107, 108, 109, 110, 111, 170].every(code => infoCodes.includes(code)));
assert(nativeSource.includes("cb.register(canbusCallback, CANBUS_PROFILE_CODE, 1)") &&
  nativeSource.includes("!OilServiceReading.supportsRefresh(profile)") &&
  nativeSource.includes("canbusData.containsKey(170)") &&
  nativeSource.includes("module.cmd(98, intArrayOf(3), null, null)") &&
  nativeSource.includes("mainHandler.postDelayed(this, 60_000L)"),
  "missing oil data is requested only for supported profiles, with a bounded retry rate");
assert.match(nativeSource, /for \(code in CANBUS_CODES\) \{[\s\S]*?\n\s{20}\}\n\s{20}try \{\n\s{24}cb\.register\(canbusCallback, CANBUS_PROFILE_CODE, 1\)/,
  "profile is subscribed once, outside the used-signal loop");
assert(/if \(prev != null\) \{\s*canbusData\.remove\(170\)\s*canbusData\.remove\(107\)/.test(nativeSource) &&
  nativeSource.includes("canbusModule?.unregister(canbusCallback, CANBUS_PROFILE_CODE)") &&
  nativeSource.includes("mainHandler.removeCallbacks(requestOilService)"),
  "profile changes clear the old reading and retries stop on disconnect");
assert(nativeSource.includes('root.put("canbusProfile", if (isSyuBound) profile ?: JSONObject.NULL else JSONObject.NULL)') &&
  nativeSource.includes("if (isSyuBound && profile != null && profile != VehicleSpeedReading.RAISE_VW_MQB_ALL_LOW_PROFILE)"),
  "MQB profile diagnostics expose their profile without converting unverified signal 107 to temperature");
assert(nativeSource.includes("VehicleSpeedReading.SPEED_SIGNAL_CODE") &&
  nativeSource.includes('root.put("vehicleSpeedKmh"') &&
  nativeSource.includes("canbusData.remove(VehicleSpeedReading.SPEED_SIGNAL_CODE)"),
  "profile-specific live CANBus speed is cleared and published to the UI");
const speedReading = fs.readFileSync(path.join(__dirname, "../app/src/main/java/com/aerodrive/headunit/VehicleSpeedReading.java"), "utf8");
assert(speedReading.includes("RAISE_VW_MQB_ALL_LOW_PROFILE = 160") &&
  speedReading.includes("SPEED_SIGNAL_CODE = 1031"), "speed mapping is restricted to Raise VW MQB ALL Low");

const calls = [];
const camera = {
  setViewOffset: (...args) => calls.push(args),
  clearViewOffset: () => calls.push("clear"),
  updateProjectionMatrix: () => {}
};
context.setInfoCameraOffset(camera, 1000, 500, true);
assert.deepStrictEqual(calls[0], [1000, 500, 240, 0, 1000, 500]);
context.setInfoCameraOffset(camera, 1000, 500, false);
context.setInfoCameraOffset(camera, 500, 1000, true);
assert.deepStrictEqual(calls.slice(1), ["clear", "clear"]);
context.setInfoCameraOffset(camera, 500, 1000, true, true);
assert.deepStrictEqual(calls[3], [500, 1000, 0, 60, 500, 1000]);
assert.strictEqual(camera.zoom, 1, "split uses the original zoom");
context.setInfoCameraOffset(camera, 2000, 1200, false);
const fullZoom = camera.zoom;
context.setInfoCameraOffset(camera, 600, 1200, false, true);
assert.strictEqual(fullZoom, 1.08, "full-screen is slightly closer than the original");
context.setInfoCameraOffset(camera, 1000, 500, false, false, true);
assert.deepStrictEqual(calls.at(-1), [1000, 500, 240, 0, 1000, 500], "sport uses the same car framing as Info");
context.setInfoCameraOffset(camera, 500, 1000, false, true, true);
assert.deepStrictEqual(calls.at(-1), [500, 1000, 0, 60, 500, 1000], "split framing is unchanged");
context.setInfoCameraOffset(camera, 1000, 500, false, false, false, "back");
assert.deepStrictEqual(calls.at(-1), [1000, 500, 0, 30, 1000, 500], "rear framing moves upward in full screen");
context.setInfoCameraOffset(camera, 500, 1000, false, true, false, "back");
assert.deepStrictEqual(calls.at(-1), [500, 1000, 0, 120, 500, 1000], "rear framing moves upward in split screen");
assert.match(source, /setInfoCameraOffset\(cameraRef\.current, newWidth, newHeight, infoOpenRef\.current, window\.__aeroFullScreen === false, sportActiveRef\.current, activeViewRef\.current\)/);
assert.match(source, /\}, \[infoOpen, sportActive, activeView\]\)/);

let menuOpen = true;
let selectedView;
let rotationToggles = 0;
const menuContext = {
  import_react: {
    memo: component => component,
    useState: () => [menuOpen, update => { menuOpen = typeof update === "function" ? update(menuOpen) : update; }],
    useRef: () => ({ current: null }),
    useEffect: () => {},
    useLayoutEffect: () => {}
  },
  import_jsx_runtime: context.import_jsx_runtime,
  useShortcutsReady: () => false,
  Eye: "eye", RotateCw: "rotate"
};
const menuStart = source.indexOf("function CarViewIcon(");
const menuEnd = source.indexOf("\n// src/", menuStart);
assert(menuStart >= 0 && menuEnd > menuStart);
vm.createContext(menuContext);
vm.runInContext(source.slice(menuStart, menuEnd), menuContext);
const menuProps = {
  currentTheme: { colorHex: "#000" }, activeView: "tilt", appMode: "showroom", autoRotate: false,
  onSelectView: view => { selectedView = view; }, onToggleAutoRotate: () => { rotationToggles++; }, onMenuStateChange() {}
};
const menu = menuContext.QuickViewBar(menuProps);
assert.strictEqual(menu.props.children[0].props.children.type, "eye", "view trigger should differ from the car info icon");
const [viewButtons, rotationButton] = menu.props.children[1].props.children;
assert.deepStrictEqual(Array.from(viewButtons, button => button.props["aria-label"]), ["Front view", "Back view", "Tilt view", "Side view"]);
assert.deepStrictEqual(Array.from(viewButtons, button => button.props.children.props.view), ["front", "back", "tilt", "side"]);
const iconPaths = Array.from(viewButtons, button => menuContext.CarViewIcon(button.props.children.props).props.children.map(path => path.props.d).join(" "));
assert.strictEqual(new Set(iconPaths).size, 4, "each view should have distinct car artwork");
assert.strictEqual(viewButtons[2].props["aria-pressed"], true);
viewButtons[3].props.onClick({ stopPropagation() {} });
assert.strictEqual(selectedView, "side");
assert.strictEqual(rotationButton.props["aria-pressed"], false);
assert.strictEqual(rotationButton.props.disabled, false);
rotationButton.props.onClick({ stopPropagation() {} });
assert.strictEqual(rotationToggles, 1);
const enabledMenu = menuContext.QuickViewBar({ ...menuProps, autoRotate: true });
assert.strictEqual(enabledMenu.props.children[1].props.children[1].props["aria-pressed"], true);
const roadMenu = menuContext.QuickViewBar({ ...menuProps, appMode: "road" });
assert.strictEqual(roadMenu.props.children[1].props.children[1].props.disabled, true);
menu.props.children[0].props.onClick({ stopPropagation() {} });
assert.strictEqual(menuOpen, false);

const stateStart = source.indexOf('\tconst [infoOpen, setInfoOpen]');
const stateEnd = source.indexOf("\n\tconst handleCarPlayShortcut", stateStart);
const toggleStart = source.indexOf("\tconst handleToggleInfo =");
const toggleEnd = source.indexOf("\n\tconst weather =", toggleStart);
assert(stateStart >= 0 && stateEnd > stateStart && toggleStart >= 0 && toggleEnd > toggleStart);
function createModeState(saved, sportActive = false) {
  const values = { ...saved };
  const states = [];
  let sportMode = sportActive;
  const stateContext = {
    sportActive,
    setSportMode: value => { sportMode = value; },
    localStorage: {
      getItem: key => values[key] ?? null,
      setItem: (key, value) => { values[key] = value; }
    },
    setControlsVisible() {},
    import_react: {
      useState: initial => {
        const cell = { value: initial() };
        states.push(cell);
        return [cell.value, update => { cell.value = typeof update === "function" ? update(cell.value) : update; }];
      },
      useCallback: fn => fn,
      useEffect: fn => fn()
    }
  };
  vm.createContext(stateContext);
  vm.runInContext(`(function () { ${source.slice(stateStart, stateEnd)} ${source.slice(toggleStart, toggleEnd)}; this.actions = { handleToggleInfo, handleToggleAppMode, handleSelectAppMode }; }).call(this);`, stateContext);
  return { values, states, actions: stateContext.actions, getSportMode: () => sportMode };
}
const sportState = createModeState({ seat_info_open: "true" }, true);
sportState.actions.handleToggleInfo();
assert.strictEqual(sportState.getSportMode(), false, "Info exits sport");
assert.strictEqual(sportState.states[0].value, true, "Info remains open in Trip");
assert.strictEqual(sportState.values.seat_info_open, "true");
for (const initialMode of ["road", "showroom"]) {
  const state = createModeState({ aerodrive_app_mode: initialMode });
  state.actions.handleToggleInfo();
  assert.strictEqual(state.states[0].value, true);
  assert.strictEqual(state.states[1].value, initialMode, "Info must preserve the current scene");
  state.actions.handleToggleInfo();
  assert.strictEqual(state.states[0].value, false);
  assert.strictEqual(state.states[1].value, initialMode);
  state.actions.handleToggleAppMode();
  assert.strictEqual(state.states[1].value, initialMode === "road" ? "showroom" : "road");
}
const legacy = createModeState({ aerodrive_app_mode: "info" });
assert.strictEqual(legacy.states[0].value, true);
assert.strictEqual(legacy.states[1].value, "showroom");
assert.strictEqual(legacy.values.aerodrive_app_mode, "showroom");
legacy.actions.handleToggleInfo();
assert.strictEqual(legacy.values.seat_info_open, "false");
console.log("Vehicle info checks passed");
