const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-BbnEg8j_.js"), "utf8");
const start = source.indexOf("var DAYS = [");
const end = source.indexOf("\n// src/constants/wallpapers.ts", start);
assert(start >= 0 && end > start);

let timer;
let volumeTimer;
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
  setTimeout: (callback, delay) => { assert.strictEqual(delay, 1200); volumeTimer = callback; return 2; },
  clearTimeout: () => { volumeTimer = null; },
  Box: "Box", Route: "Route", Settings: "Settings", Navigation: "Navigation", Moon: "Moon", Sun: "Sun"
};
vm.createContext(context);
vm.runInContext(source.slice(start, end) + "\nthis.FytVolumeStepper = FytVolumeStepper;", context);
const tintChannels = color => context.getHudGlassTint(color).match(/\d+/g).map(Number);
const redTint = tintChannels("#4c1112");
const blueTint = tintChannels("#102647");
assert(redTint[0] > redTint[2], "red wallpaper should produce red glass");
assert(blueTint[2] > blueTint[0], "blue wallpaper should produce blue glass");
const redHighlight = context.getHudGlassHighlight("#4c1112").split(", ").map(Number);
const blueHighlight = context.getHudGlassHighlight("#102647").split(", ").map(Number);
assert(redHighlight[0] > redHighlight[2], "red wallpaper should produce red highlights");
assert(blueHighlight[2] > blueHighlight[0], "blue wallpaper should produce blue highlights");
assert.strictEqual(context.getHudGlassTint("invalid"), "rgba(20, 29, 42, 0.5)");
assert.strictEqual(context.getHudGlassTint("#ff0000").endsWith(", 0.5)"), true);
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
assert.strictEqual(dock.props.children.length, 5);
assert.strictEqual(dock.props.children[0], quickViews);
const mode = dock.props.children[2];
const settingsButton = dock.props.children[4];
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
assert.strictEqual(backgrounds, 1, "long press should background the native activity");
assert.deepStrictEqual(fallbackCalls, [], "native long press must preserve the current view");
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
const commands = [];
const errors = [];
const sound = context.parseNativePayload({ syuBound: true, sound: { available: true, volume: 12, muted: false } }).sound;
const stepper = new context.FytVolumeStepper(action => { commands.push(action); return true; }, error => errors.push(error));
stepper.update(sound);
stepper.request(14);
assert.deepStrictEqual(commands, ["up"]);
stepper.update({ ...sound, volume: 12 });
assert.deepStrictEqual(commands, ["up"], "duplicate feedback must not send another command");
stepper.update({ ...sound, volume: 13 });
assert.deepStrictEqual(commands, ["up", "up"]);
stepper.update({ ...sound, volume: 14 });
assert.strictEqual(volumeTimer, null);
assert.strictEqual(stepper.target, null);
stepper.request(10);
assert.strictEqual(commands.at(-1), "down");
stepper.request(16);
stepper.update({ ...sound, volume: 13 });
assert.strictEqual(commands.at(-1), "up", "new target should reverse only after the previous step is confirmed");
stepper.update({ ...sound, volume: 12 });
assert.strictEqual(errors.pop(), "Volume changed externally; slider stopped");
stepper.request(15);
volumeTimer();
assert.strictEqual(errors.pop(), "No FYT volume feedback; slider stopped");
assert.strictEqual(stepper.target, null);
stepper.update({ ...sound, volume: 37 });
stepper.request(4);
assert.strictEqual(errors.pop(), "FYT volume unavailable");
stepper.update({ available: false, volume: null });
stepper.request(4);
assert.strictEqual(errors.pop(), "FYT volume unavailable");
const failed = new context.FytVolumeStepper(() => false, error => errors.push(error));
failed.update(sound);
failed.request(13);
assert.strictEqual(errors.pop(), "FYT volume command failed");
const stopped = new context.FytVolumeStepper(action => { commands.push(action); return true; }, error => errors.push(error));
stopped.update(sound);
stopped.request(14);
stopped.update({ ...sound, volume: 15 });
assert.strictEqual(errors.pop(), "FYT volume passed the requested level; slider stopped");
assert.strictEqual(stopped.target, null);
stopped.update(sound);
stopped.request(14);
stopped.update({ available: false, volume: null });
assert.strictEqual(errors.pop(), "FYT volume feedback unavailable");
assert.strictEqual(volumeTimer, null);

const targets = [];
const slider = context.VolumeSlider({ sound, onSetVolume: level => targets.push(level) }).props.children[0];
assert.strictEqual(slider.props.max, 36);
assert.strictEqual(slider.props.value, 12);
slider.props.onPointerDown();
slider.props.onChange({ currentTarget: { value: "16" } });
assert.deepStrictEqual(targets, [], "drag should not issue a command before release");
slider.props.onPointerUp();
assert.deepStrictEqual(targets, [16]);
slider.props.onPointerDown();
slider.props.onChange({ currentTarget: { value: "30" } });
slider.props.onPointerCancel();
slider.props.onPointerUp();
assert.deepStrictEqual(targets, [16], "cancelled drag must not change the volume");
slider.props.onChange({ currentTarget: { value: "15" } });
assert.deepStrictEqual(targets, [16, 15], "keyboard changes should be sent");
assert(context.VolumeSlider({ sound: { available: false, volume: null }, onSetVolume() {} }).props.children[0].props.disabled);
assert(context.VolumeSlider({ sound: { available: true, volume: 37 }, onSetVolume() {} }).props.children[0].props.disabled);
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
