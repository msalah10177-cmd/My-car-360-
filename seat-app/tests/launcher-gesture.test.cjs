const fs = require("fs");
const path = require("path");
const assert = require("assert");
const vm = require("vm");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
const manifest = fs.readFileSync(path.join(__dirname, "../app/src/main/AndroidManifest.xml"), "utf8");
const activity = fs.readFileSync(path.join(__dirname, "../app/src/main/java/com/aerodrive/headunit/MainActivity.kt"), "utf8");
const start = source.indexOf("function installModelDoubleTap(");
const end = source.indexOf("\nvar ThreeCanvas", start);
assert(start >= 0 && end > start);
const context = {};
vm.createContext(context);
vm.runInContext(source.slice(start, end), context);
const handlers = {};
const element = {
  addEventListener(type, handler) { handlers[type] = handler; },
  removeEventListener(type, handler) { assert.strictEqual(handlers[type], handler); delete handlers[type]; }
};
let actions = 0;
let hit = true;
const cleanup = context.installModelDoubleTap(element, () => hit, () => actions++);
const event = (time, x = 20, id = 1, primary = true) => ({ timeStamp: time, clientX: x, clientY: 20, pointerId: id, isPrimary: primary, button: 0 });
const tap = (time, x = 20) => { handlers.pointerdown(event(time, x)); handlers.pointerup(event(time + 30, x)); };
tap(0); tap(200);
assert.strictEqual(actions, 1, "two taps on the model invoke the preset once");
tap(1000); tap(1600);
assert.strictEqual(actions, 1, "slow taps must not trigger the preset");
handlers.pointerdown(event(2200));
handlers.pointermove(event(2250, 40));
handlers.pointerup(event(2300, 40));
tap(2400);
assert.strictEqual(actions, 1, "a drag must not count as a tap");
hit = false; tap(3000); tap(3200); hit = true;
assert.strictEqual(actions, 1, "taps away from the car must be ignored");
handlers.pointerdown(event(4000));
handlers.pointerdown(event(4010, 20, 2, false));
handlers.pointerup(event(4050));
tap(4200);
assert.strictEqual(actions, 1, "multi-touch must cancel the gesture");
cleanup();
assert.strictEqual(Object.keys(handlers).length, 0, "gesture listeners must be removed");
assert(activity.includes('Intent("com.aibox.launcher.action.APPLY_PRESET")') && activity.includes('.putExtra("preset_index", 1)'), "request AB preset 1 rather than opening Home");
assert(manifest.includes("android.intent.category.HOME") && manifest.includes("android.intent.category.DEFAULT"));
assert(manifest.includes("com.aibox.launcher") && activity.includes("packageManager.getLaunchIntentForPackage(target)"));
assert(activity.includes("showCarPlayAppPicker()") && activity.includes('.putString("carplay_shortcut_package", packageName)'));
assert(source.includes("onReturnHome: handleCarPlayShortcut"), "CarPlay shortcut remains available");
console.log("Launcher checks passed");
