const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
const start = source.indexOf("function installModelDoubleTap(");
const end = source.indexOf("\nvar ThreeCanvas", start);
assert(start >= 0 && end > start);
let now = 0, count = 0, hit = true;
const context = { performance: { now: () => now } };
vm.createContext(context);
vm.runInContext(source.slice(start, end), context);
const handlers = {};
const canvas = {
  addEventListener(name, fn) { handlers[name] = fn; },
  removeEventListener(name, fn) { assert.strictEqual(handlers[name], fn); delete handlers[name]; }
};
const cleanup = context.installModelDoubleTap(canvas, () => hit, () => count++);
const event = (x = 20, y = 20) => ({ isPrimary: true, button: 0, pointerId: 1, clientX: x, clientY: y });
const tap = () => { handlers.pointerdown(event()); now += 60; handlers.pointerup(event()); now += 100; };
tap(); tap();
assert.strictEqual(count, 1, "two model taps should invoke home");
hit = false; tap(); hit = true; tap();
assert.strictEqual(count, 1, "a tap outside the model must not count");
handlers.pointerdown(event()); handlers.pointermove(event(60, 20)); now += 60; handlers.pointerup(event(60, 20)); now += 100;
tap();
assert.strictEqual(count, 1, "dragging should not count as a tap");
now += 500; tap(); now += 500; tap();
assert.strictEqual(count, 1, "widely spaced taps should not trigger home");
handlers.pointercancel(); tap(); tap();
assert.strictEqual(count, 2, "subsequent valid taps should still work");
cleanup();
assert.deepStrictEqual(Object.keys(handlers), []);
const manifest = fs.readFileSync(path.join(__dirname, "../app/src/main/AndroidManifest.xml"), "utf8");
const activity = fs.readFileSync(path.join(__dirname, "../app/src/main/java/com/aerodrive/headunit/MainActivity.kt"), "utf8");
assert(manifest.includes('android.intent.category.HOME') && manifest.includes('android.intent.category.DEFAULT'));
assert(manifest.includes('com.aibox.launcher') && activity.includes('packageManager.getLaunchIntentForPackage(target)'));
assert(activity.includes('showCarPlayAppPicker()') && activity.includes('.putString("carplay_shortcut_package", packageName)'));
assert(source.includes('onModelDoubleTap: handleReturnHome') && source.includes('onReturnHome: handleCarPlayShortcut'));
console.log("Launcher gesture checks passed");
