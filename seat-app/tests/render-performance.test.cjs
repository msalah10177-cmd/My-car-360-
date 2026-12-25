const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
assert(!source.includes("aerodrive_limit_fps_30"));
assert(!source.includes("30 FPS Limit"));

const helperStart = source.indexOf("function hasOpenDoor(");
const helperEnd = source.indexOf("\n/**", helperStart);
assert(helperStart >= 0 && helperEnd > helperStart);
const helperContext = {};
vm.createContext(helperContext);
vm.runInContext(source.slice(helperStart, helperEnd), helperContext);
assert.strictEqual(helperContext.hasOpenDoor(null), false);
assert.strictEqual(helperContext.hasOpenDoor({ fl: false, trunk: false }), false);
assert.strictEqual(helperContext.hasOpenDoor({ fl: false, trunk: true }), true);
assert.strictEqual(helperContext.hasOpenDoor(Object.create({ fl: true })), false);
const hiddenDoor = {};
Object.defineProperty(hiddenDoor, "fl", { value: true });
assert.strictEqual(helperContext.hasOpenDoor(hiddenDoor), false);

const roadStart = source.indexOf("function createRoadEnvironment(");
const roadEnd = source.indexOf("\n// src/utils/renderSuspension.ts", roadStart);
assert(roadStart >= 0 && roadEnd > roadStart);
class Group {
  constructor() { this.children = []; }
  add(child) { this.children.push(child); }
}
class Mesh {
  constructor() {
    this.rotation = {};
    this.position = { set() {} };
  }
  updateMatrix() {}
}
const texture = { offset: { y: 0 }, dispose() {} };
const roadContext = {
  Group,
  Mesh,
  PlaneGeometry: class { dispose() {} },
  MeshBasicMaterial: class { dispose() {} },
  createRoadTexture: () => texture
};
vm.createContext(roadContext);
vm.runInContext(source.slice(roadStart, roadEnd), roadContext);
const road = roadContext.createRoadEnvironment(true);
const car = { position: {}, rotation: {} };
const moving = road.update(36, 0.1, 1, car);
assert.strictEqual(moving.isAnimating, true);
assert.notStrictEqual(texture.offset.y, 0);
assert.notStrictEqual(car.position.y, 0);
assert.strictEqual(road.update(36, 0.1, 2, car), moving);
const stationary = road.update(0, 0.1, 3, car);
assert.strictEqual(stationary.isAnimating, false);
assert.strictEqual(car.position.y, 0);
assert.strictEqual(car.rotation.x, 0);
assert.strictEqual(car.rotation.z, 0);
assert.strictEqual(road.update(0, 0.1, 4, car), stationary);

const start = source.indexOf("\t\tconst animate = (currentTime) => {");
const end = source.indexOf("\n\t\tlet suspensionControllerRef = null;", start);
assert(start >= 0 && end > start);
let renders = 0;
let scheduled = 0;
const ref = current => ({ current });
const context = {
  isDisposed: false,
  isSuspendedRef: ref(false),
  isLoopRunning: true,
  animationFrameId: 1,
  lastTime: 0,
  prevRafTime: 0,
  lastFpsUpdate: 0,
  frameCount: 0,
  isWelcomeIntroRef: ref(false),
  speedRef: ref(0),
  speedUnitRef: ref("kmh"),
  brakeHoldUntilRef: ref(0),
  carLightsControllerRef: ref(null),
  carMaintenanceControllerRef: ref(null),
  appModeRef: ref("showroom"),
  wheelControllerRef: ref(null),
  currentModelGroupRef: ref(null),
  isTransitioningRef: ref(false),
  isPointerOrbiting: true,
  controlsActiveUntil: 0,
  controls: { update() {} },
  cameraRef: ref(null),
  controlsRef: ref(null),
  renderer: { render() { renders++; } },
  scene: {},
  camera: {},
  performance: { now: () => 0 },
  showFpsRef: ref(false),
  onFpsUpdate: null,
  suspensionControllerRef: null,
  requestAnimationFrame: () => ++scheduled
};
vm.createContext(context);
vm.runInContext(source.slice(start, end) + "\nglobalThis.runFrame = animate;", context);
for (let frame = 1; frame <= 120; frame++) context.runFrame(frame * 1000 / 120);
assert.strictEqual(renders, 120, "active rendering must not cap a 120 Hz callback stream");
assert.strictEqual(scheduled, 120);
context.isPointerOrbiting = false;
context.runFrame(1010);
assert.strictEqual(renders, 121);
assert.strictEqual(scheduled, 120, "idle scene must stop scheduling frames");
assert.strictEqual(context.isLoopRunning, false);
context.isSuspendedRef.current = true;
context.runFrame(1020);
assert.strictEqual(renders, 121, "suspended scenes must not render");
assert.strictEqual(scheduled, 120);
const effectStart = source.indexOf("\t(0, import_react.useEffect)(() => {\n\t\tconst curSpeedKmh =");
const effectEnd = source.indexOf("\n\t(0, import_react.useEffect)(() => {", effectStart + 10);
assert(effectStart >= 0 && effectEnd > effectStart);
let wakes = 0;
const updateContext = {
  import_react: { useEffect: effect => effect() },
  speed: 30, speedUnit: "kmh", prevSpeedKmhRef: ref(30),
  performance: { now: () => 100 }, brakeHoldUntilRef: ref(0),
  carLightsControllerRef: ref(null), carMaintenanceControllerRef: ref(null),
  doorStatesRef: ref({}), lowFuelAlert: false, serviceAlert: false,
  autoRotate: false, appMode: "showroom", heading: 0, rotationSpeed: 0,
  rotationDirection: 1, isDayMode: false, doorStates: {},
  wakeRenderLoopRef: ref(() => { wakes++; }),
  rendererRef: ref({ render() { throw new Error("speed update rendered outside the frame loop"); } })
};
vm.createContext(updateContext);
vm.runInContext(source.slice(effectStart, effectEnd), updateContext);
assert.strictEqual(wakes, 1, "speed updates request a frame instead of rendering a duplicate");
console.log("Render performance checks passed");
