const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
const start = source.indexOf("function createRenderSuspensionController(");
const end = source.indexOf("\n// node_modules/react/", start);
assert(start >= 0 && end > start);
assert(!source.includes("sceneEnabled &&"));

const listeners = new Map();
let bodySuspended = false;
const context = {
  document: {
    hidden: false,
    visibilityState: "visible",
    hasFocus: () => true,
    body: { classList: { toggle: (_, value) => { bodySuspended = value; } } },
    addEventListener() {},
    removeEventListener() {}
  },
  window: {
    __aeroSceneActive: true,
    __aeroReverseActive: false,
    addEventListener: (name, fn) => listeners.set(name, fn),
    removeEventListener: (name) => listeners.delete(name),
    setInterval: () => 1,
    clearInterval() {},
    clearTimeout() {}
  }
};
vm.createContext(context);
vm.runInContext(source.slice(start, end), context);
const changes = [];
const controller = context.createRenderSuspensionController(
  { clientWidth: 800, clientHeight: 480 },
  (suspended, reason) => changes.push([suspended, reason])
);
const update = () => listeners.get("aerodrive:scene-activity")();
assert.strictEqual(controller.isSuspended(), false);
assert(listeners.has("aerodrive:screen-wake"));
context.window.__aeroReverseActive = true;
update();
listeners.get("aerodrive:screen-wake")();
assert.strictEqual(controller.getReason(), "reverse");
assert.strictEqual(bodySuspended, false);
context.window.__aeroSceneActive = false;
update();
context.window.__aeroReverseActive = false;
update();
assert.strictEqual(controller.getReason(), "background");
assert.strictEqual(bodySuspended, false);
context.window.__aeroSceneActive = true;
update();
assert.strictEqual(controller.isSuspended(), false);
assert.deepStrictEqual(changes, [[true, "reverse"], [true, "background"], [false, "active"]]);
controller.dispose();
assert.strictEqual(listeners.has("aerodrive:scene-activity"), false);
assert.strictEqual(listeners.has("aerodrive:screen-wake"), false);

context.window.__aeroReverseActive = true;
const initiallyReversing = context.createRenderSuspensionController(
  { clientWidth: 800, clientHeight: 480 }, () => {}
);
assert.strictEqual(initiallyReversing.getReason(), "reverse");
assert.strictEqual(bodySuspended, false);
initiallyReversing.dispose();

const callbackStart = source.indexOf("const suspensionController = createRenderSuspensionController(container,");
const callbackEnd = source.indexOf("\n\t\tsuspensionControllerRef = suspensionController;", callbackStart);
assert(callbackStart >= 0 && callbackEnd > callbackStart);
const canvas = { style: {} };
let rendererCallback;
let stops = 0;
let starts = 0;
let renders = 0;
const rendererContext = {
  container: {},
  isSuspendedRef: { current: false },
  renderer: {
    domElement: canvas,
    getContext: () => ({ flush() {} }),
    render: () => { renders++; }
  },
  scene: {},
  camera: {},
  performance: { now: () => 100 },
  stopRenderLoop: () => { stops++; },
  startRenderLoop: () => { starts++; },
  createRenderSuspensionController: (_, callback) => { rendererCallback = callback; }
};
vm.createContext(rendererContext);
vm.runInContext(source.slice(callbackStart, callbackEnd), rendererContext);
rendererCallback(true, "reverse");
assert.strictEqual(canvas.style.visibility, "hidden");
assert.strictEqual(rendererContext.isSuspendedRef.current, true);
assert.strictEqual(stops, 1);
assert.strictEqual(renders, 0);
rendererCallback(false, "active");
assert.strictEqual(canvas.style.visibility, "visible");
assert.strictEqual(rendererContext.isSuspendedRef.current, false);
assert.strictEqual(renders, 0, "resume schedules the next frame instead of drawing twice");
assert.strictEqual(starts, 1);
const wakeStart = source.indexOf("const handleScreenWake = () =>", callbackEnd);
const wakeEnd = source.indexOf('\n\t\twindow.addEventListener("aerodrive:screen-wake", handleScreenWake);', wakeStart);
assert(wakeStart > callbackEnd && wakeEnd > wakeStart);
rendererContext.isDisposed = false;
vm.runInContext(source.slice(wakeStart, wakeEnd) + "\nthis.wake = handleScreenWake;", rendererContext);
rendererContext.wake();
assert.strictEqual(stops, 2, "wake cancels a stale frame");
assert.strictEqual(starts, 2, "wake schedules a fresh frame");
rendererContext.isSuspendedRef.current = true;
rendererContext.wake();
assert.strictEqual(starts, 2, "wake must not bypass suspension");
const activity = fs.readFileSync(path.join(__dirname, "../app/src/main/java/com/aerodrive/headunit/MainActivity.kt"), "utf8");
assert(activity.includes("intent.action == Intent.ACTION_SCREEN_ON && activityStarted && sceneActive") &&
  activity.includes("registerReceiver(screenWakeReceiver, IntentFilter(Intent.ACTION_SCREEN_ON))") &&
  activity.includes("unregisterReceiver(screenWakeReceiver)") &&
  activity.includes("window.dispatchEvent(new Event('aerodrive:screen-wake'))"), "screen wake is handled only while the scene is active");
console.log("Renderer suspension checks passed");
