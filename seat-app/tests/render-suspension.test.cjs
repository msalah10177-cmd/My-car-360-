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

context.window.__aeroReverseActive = false;
context.window.innerWidth = 800;
context.window.innerHeight = 480;
let observeIntersection;
context.IntersectionObserver = class {
  constructor(callback) { observeIntersection = callback; }
  observe() {}
  disconnect() {}
};
const rect = { left: 0, top: 0, right: 800, bottom: 480 };
const wakeChanges = [];
const wakeController = context.createRenderSuspensionController(
  { clientWidth: 800, clientHeight: 480, getBoundingClientRect: () => rect },
  (suspended, reason) => wakeChanges.push([suspended, reason])
);
observeIntersection([{ isIntersecting: false, intersectionRatio: 0, boundingClientRect: { width: 800, height: 480 } }]);
assert.strictEqual(wakeController.getReason(), "occluded");
listeners.get("aerodrive:screen-wake")();
assert.strictEqual(wakeController.getReason(), "active", "wake rechecks stale intersection state");
assert.deepStrictEqual(wakeChanges, [[true, "occluded"], [false, "active"]]);
context.window.__aeroReverseActive = true;
listeners.get("aerodrive:screen-wake")();
assert.strictEqual(wakeController.getReason(), "reverse", "wake must not bypass reverse suspension");
wakeController.dispose();
assert(!source.includes('reason: "gpu_contention"'), "slow frames must not suspend an otherwise visible scene");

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
assert(activity.includes("Intent.ACTION_SCREEN_ON, FYT_ACC_ON") &&
  activity.includes("if (screenWasOff) recoverFromWake() else recoverVisibleWebView()") &&
  activity.includes("unregisterReceiver(screenWakeReceiver)") &&
  activity.includes("window.dispatchEvent(new Event('aerodrive:screen-wake'))") &&
  activity.includes("if (activityStarted && sceneActive && isWebReady) recoverVisibleWebView()"), "visible activity and screen wake trigger recovery");
assert(activity.includes("if (wakeRecoveryStep++ == 0)") && activity.includes("window.AeroDriveNative.onRendererFrame()"),
  "a wake with no frame reloads once before recreating");
assert(activity.includes("window.decorView.visibility = View.INVISIBLE") &&
  activity.includes("window.decorView.visibility = View.VISIBLE"), "wake rebuilds the window surface");
assert(source.includes('renderer.domElement.addEventListener("webglcontextrestored", handleScreenWake)'));
console.log("Renderer suspension checks passed");
