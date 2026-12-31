const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
assert(!source.includes("aerodrive_limit_fps_30"));
assert(!source.includes("30 FPS Limit"));
assert(source.includes('const handleModelError = (0, import_react.useCallback)((message) => showToast(message, "error"), [showToast])'));
assert(source.includes("onModelError: handleModelError"));
assert(!source.includes("FPS HUD"));
assert(!source.includes("Demo Sim"));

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

const triangleStart = source.indexOf("function isIbizaRearTriangleMaterial(");
const triangleEnd = source.indexOf("\nvar GENERIC_LIGHT_PART_RE =", triangleStart);
assert(triangleStart >= 0 && triangleEnd > triangleStart);
const triangleContext = {};
vm.createContext(triangleContext);
vm.runInContext(source.slice(triangleStart, triangleEnd), triangleContext);
assert.strictEqual(triangleContext.isIbizaRearTriangleMaterial({ name: "M_IBIZAFR_INT_FAROS_ROJOINTESO_TRAS" }), true);
assert.strictEqual(triangleContext.isIbizaRearTriangleMaterial({ name: "M_IBIZAFR_INT_FAROSROJO_ACC" }), true);
assert.strictEqual(triangleContext.isIbizaRearTriangleMaterial({ name: "M_IBIZAFR_EXT_FAROS_TRAS" }), false);

const lightsStart = source.indexOf("\tlet currentFrontLevel = 0;");
const lightsEnd = source.indexOf("\n\t\tdispose() {", lightsStart);
assert(lightsStart >= 0 && lightsEnd > lightsStart);
class TestColor {
  constructor(r, g, b) {
    if (g === undefined) {
      this.r = ((r >> 16) & 255) / 255;
      this.g = ((r >> 8) & 255) / 255;
      this.b = (r & 255) / 255;
    } else Object.assign(this, { r, g, b });
  }
  copy(other) { Object.assign(this, { r: other.r, g: other.g, b: other.b }); return this; }
  lerpColors(a, b, t) {
    this.r = a.r + (b.r - a.r) * t;
    this.g = a.g + (b.g - a.g) * t;
    this.b = a.b + (b.b - a.b) * t;
    return this;
  }
}
const makeLight = () => ({
  material: { color: new TestColor(0), emissive: new TestColor(0), opacity: 1, emissiveIntensity: 1, toneMapped: true },
  isStandard: true, origColor: new TestColor(0), origEmissive: new TestColor(0),
  origEmissiveIntensity: 1, origOpacity: 1, origMetalness: .2, origRoughness: .3, origToneMapped: true
});
const frontLight = makeLight();
const rearLight = makeLight();
const rearGlow = { mesh: {}, material: { color: new TestColor(0) } };
const rearLens = { mesh: {}, material: { color: new TestColor(0) }, brakeOnly: true };
const overlay = { mesh: {}, material: { color: new TestColor(0xffffff) }, originalColor: new TestColor(0xffffff), maxOpacity: 1 };
const fill = { mesh: {}, material: { color: new TestColor(0xffffff) }, originalColor: new TestColor(0xffffff), maxOpacity: .24 };
const lightsContext = {
  Color: TestColor, MathUtils: { lerp: (a, b, t) => a + (b - a) * t },
  frontControlledMats: [frontLight], rearControlledMats: [rearLight], frontDrlOverlayLayers: [overlay, fill],
  rearTriangleOverlays: [rearGlow, rearLens]
};
vm.createContext(lightsContext);
vm.runInContext(`globalThis.lights = (() => { ${source.slice(lightsStart, lightsEnd)}\n}; })();`, lightsContext);
const lights = lightsContext.lights;
lights.update(50, false, false, 1);
assert.strictEqual(overlay.material.color.g, 1, "normal moving DRLs remain white");
assert.strictEqual(overlay.material.opacity, 1, "moving front LEDs use full brightness");
assert.strictEqual(fill.material.opacity, .24, "the interior stays dimmer than the outline");
assert.strictEqual(rearGlow.mesh.visible, true, "rear triangle is lit without braking");
assert.strictEqual(rearGlow.material.opacity, .35, "rear running light is dimmer than braking");
assert.strictEqual(rearLens.mesh.visible, false, "rear circles are off without braking");
assert(!source.includes("IbizaFrontMovingLenses"), "front projector lens overlays are absent at all speeds");
assert.strictEqual(lights.update(50, false, false, 1, true, 0), true);
assert.strictEqual(overlay.material.color.b, 0, "warning changes the front DRL to orange");
assert.strictEqual(rearLight.material.emissive.b, 0, "warning changes the rear light to orange");
assert(rearLight.material.emissive.g > 0);
assert.strictEqual(rearGlow.mesh.visible, true);
assert.strictEqual(rearGlow.material.color.g, 154 / 255, "alarm lights the rear triangle amber-orange");
assert.strictEqual(rearLens.mesh.visible, false, "alarm leaves the inner lenses off");
assert.strictEqual(lights.update(50, false, false, 1, true, .6), true);
assert.strictEqual(overlay.mesh.visible, false, "both warning lights switch off between flashes");
assert.strictEqual(rearLight.material.emissive.g, 0);
lights.update(50, false, true, 1, false, .6);
assert.strictEqual(overlay.material.color.g, 1, "clearing the warning restores white DRLs");
assert(rearLight.material.emissive.r > rearLight.material.emissive.g, "braking restores the red rear light");
assert.strictEqual(rearLens.mesh.visible, true, "braking lights the inner lenses");
assert.strictEqual(rearGlow.material.opacity, 1, "braking brightens the rear triangle");
lights.update(0, true, false, 1, false, 1);
assert.strictEqual(overlay.mesh.visible, true, "front LEDs stay on while parked during the day");
assert.strictEqual(overlay.material.opacity, .45, "parked front LEDs remain visible but dimmer");
assert.strictEqual(fill.material.opacity, .108, "parked interior dims with the outline");
assert.strictEqual(rearLight.material.emissive.r, 0);
assert.strictEqual(rearGlow.material.opacity, .35, "releasing the brake restores the running light");
assert.strictEqual(rearLens.mesh.visible, false, "releasing the brake turns the circles off");

const fuelStart = source.indexOf("\tconst ensureFuelInitialized = () => {");
const fuelEnd = source.indexOf("\n\tconst ensureServiceInitialized", fuelStart);
assert(fuelStart >= 0 && fuelEnd > fuelStart);
class FuelVector {
  constructor(x = 0, y = 0, z = 0) { this.set(x, y, z); }
  set(x, y, z) { Object.assign(this, { x, y, z }); return this; }
  clone() { return new FuelVector(this.x, this.y, this.z); }
  copy(other) { return this.set(other.x, other.y, other.z); }
  identity() { return this.set(0, 0, 0); }
}
class FuelMesh {
  constructor(geometry, material) { this.geometry = geometry; this.material = material; this.visible = true; }
  raycast(raycaster, hits) {
    assert.strictEqual(raycaster.ray.direction.x, 1, "cast inward from the right side");
    hits.push({ distance: 4, point: { x: -.6 } }, { distance: 3, point: { x: -.8 } });
  }
}
const originalMesh = new FuelMesh({}, {});
const fuelWrapper = {
  position: new FuelVector(1, 2, 3), quaternion: new FuelVector(4, 5, 6), scale: new FuelVector(2, 2, 2),
  updateMatrixWorld() {},
  traverse(callback) { callback(originalMesh); },
  add(group) { this.alert = group; }
};
const fuelContext = {
  wrapper: fuelWrapper, isFuelInitialized: false, fuelCoverGroup: null, clonedMaterials: [], fuelAlertMaterials: [], helperGeometries: [], helperMeshes: [],
  Vector3: FuelVector, Mesh: FuelMesh,
  Box3: class {
    constructor() { this.min = { x: -1, y: 0 }; this.max = { x: 1 }; }
    setFromObject() { return this; }
    getSize(v) { v.set(2, 2, 4); }
    getCenter(v) { v.set(0, 1, 0); }
  },
  Group: class { constructor() { this.children = []; this.position = new FuelVector(); } add(item) { this.children.push(item); } },
  BufferGeometry: class {
    setAttribute(name, value) { this[name] = value; }
    setIndex(value) { this.index = value; }
    computeVertexNormals() {}
  },
  Float32BufferAttribute: class { constructor(array) { this.array = array; } },
  MeshStandardMaterial: class { constructor(options) { Object.assign(this, options); } },
  Color: class { constructor(value) { this.value = value; } },
  Ray: class { constructor(origin, direction) { this.origin = origin; this.direction = direction; } }
};
vm.createContext(fuelContext);
vm.runInContext(source.slice(fuelStart, fuelEnd) + "\nensureFuelInitialized();", fuelContext);
assert.strictEqual(fuelWrapper.alert.name, "MaintenanceRightFuelCover");
const cover = fuelWrapper.alert.children[0].geometry;
assert.strictEqual(cover.position.array.length, 243);
assert.strictEqual(cover.index.length, 384);
assert(Math.abs(cover.position.array[0] + .804) < 1e-9, "marker follows the nearest body surface");
assert(Math.abs(cover.position.array[121] - 1.336) < 1e-9, "marker is raised over the cover");
assert(Math.abs(cover.position.array[122] + 1.284) < 1e-9, "marker is at the right rear cover");
assert(cover.position.array[2] > cover.position.array[29], "cover corners are rounded inward");
assert.deepStrictEqual(Array.from(cover.index.slice(0, 3)), [0, 1, 9], "cover faces outward");
assert.strictEqual(fuelWrapper.alert.visible, false);
assert.deepStrictEqual([fuelWrapper.position.x, fuelWrapper.position.y, fuelWrapper.position.z], [1, 2, 3], "model transform is restored");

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
  lastFpsUpdate: 0,
  frameCount: 0,
  isWelcomeIntroRef: ref(false),
  speedRef: ref(0),
  speedUnitRef: ref("kmh"),
  brakeHoldUntilRef: ref(0),
  carLightsControllerRef: ref(null),
  carMaintenanceControllerRef: ref(null),
  appModeRef: ref("showroom"),
  parkingSavedView: null,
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
  frameSplitModel() {},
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
context.isSuspendedRef.current = false;
context.appModeRef.current = "road";
context.parkingSavedView = {};
context.roadEnvRef = ref({ update() { throw new Error("road animation must not run while parking"); } });
context.runFrame(1030);
assert.strictEqual(scheduled, 120, "an idle parking view does not schedule another frame");

const parkingStart = source.indexOf("\t\tcaptureParkingSnapshot = () => {");
const parkingEnd = source.indexOf('\n\t\twindow.addEventListener("aerodrive:parking", handleParking);', parkingStart);
assert(parkingStart >= 0 && parkingEnd > parkingStart);
let snapshotRenders = 0;
let snapshotCopies = 0;
let sensorUpdates = 0;
let stopped = 0;
const point = () => ({ copy() { return this; }, clone() { return point(); } });
const parkingContext = {
  parkingSavedView: null, parkingSnapshotReady: false, parkingSnapshotModel: null, parkingOverlayCamera: null,
  captureParkingSnapshot: null, isDisposed: false, isSuspendedRef: ref(false),
  currentModelGroupRef: ref({ position: {}, rotation: {} }),
  isTransitioningRef: ref(false),
  targetModelPosXRef: ref(0), targetModelRotationYRef: ref(0),
  targetCameraPosRef: ref(point()), targetLookAtRef: ref(point()),
  camera: { position: point(), lookAt() {}, updateMatrixWorld() {}, clone() { return {}; } },
  controls: { target: point(), enabled: true },
  parkingGuide: { group: { position: {} }, update() {}, updateOverlay() { sensorUpdates++; } },
  parkingSnapshot: { style: {}, getContext: () => ({ drawImage() { snapshotCopies++; } }) },
  parkingOverlay: { style: {} },
  renderer: { domElement: { width: 300, height: 600, style: {} }, render() { snapshotRenders++; } },
  scene: {}, window: { __aeroParking: { active: true, sensors: [1, 2, 3, 4] } },
  applyParkingView() {}, frameSplitModel() {}, stopRenderLoop() { stopped++; }, startRenderLoop() {}, console
};
vm.createContext(parkingContext);
vm.runInContext(source.slice(parkingStart, parkingEnd) + "\nglobalThis.handle = handleParking;", parkingContext);
parkingContext.handle();
assert.strictEqual(snapshotRenders, 1, "reverse captures one 3D frame");
assert.strictEqual(snapshotCopies, 1);
assert.strictEqual(stopped, 1);
assert.strictEqual(parkingContext.controls.enabled, false);
parkingContext.window.__aeroParking.sensors = [4, 3, 2, 1];
parkingContext.handle();
assert.strictEqual(snapshotRenders, 1, "sensor changes update the overlay without redrawing the 3D scene");
assert(sensorUpdates >= 2);
parkingContext.window.__aeroParking.active = false;
parkingContext.handle();
assert.strictEqual(parkingContext.controls.enabled, true);
assert.strictEqual(parkingContext.parkingSnapshot.style.display, "none");
assert.strictEqual(parkingContext.renderer.domElement.style.visibility, "visible");

const effectStart = source.indexOf("\t(0, import_react.useEffect)(() => {\n\t\tconst curSpeedKmh =");
const effectEnd = source.indexOf("\n\t(0, import_react.useEffect)(() => {", effectStart + 10);
assert(effectStart >= 0 && effectEnd > effectStart);
let wakes = 0;
const maintenanceUpdates = [];
const updateContext = {
  import_react: { useEffect: effect => effect() },
  speedRef: ref(30), speedUnit: "kmh", prevSpeedKmhRef: ref(30),
  performance: { now: () => 100 }, brakeHoldUntilRef: ref(0),
  carLightsControllerRef: ref(null), carMaintenanceControllerRef: ref({ update(...args) { maintenanceUpdates.push(args); } }),
  doorStatesRef: ref({}), lowFuelAlert: false, serviceAlert: false,
  autoRotate: false, appMode: "showroom", heading: 0, rotationSpeed: 0,
  rotationDirection: 1, isDayMode: true, currentTheme: {}, customColorHex: "#2266ff", doorStates: {},
  wakeRenderLoopRef: ref(() => { wakes++; }),
  rendererRef: ref({ render() { throw new Error("speed update rendered outside the frame loop"); } })
};
vm.createContext(updateContext);
vm.runInContext(source.slice(effectStart, effectEnd), updateContext);
assert.strictEqual(wakes, 1, "speed updates request a frame instead of rendering a duplicate");
assert.strictEqual(maintenanceUpdates[0].length, 4, "car model alerts keep their orange colors, not the wallpaper's");

const effectsStart = source.indexOf('\t(0, import_react.useEffect)(() => {\n\t\tif (rendererRef.current) {\n\t\t\tconst targetPR');
const effectsEnd = source.indexOf('\n\t(0, import_react.useEffect)(() => {\n\t\tif (!cameraRef.current || !controlsRef.current)', effectsStart);
assert(effectsStart >= 0 && effectsEnd > effectsStart);
let queued = false;
let queuedFrames = 0;
const effectContext = {
  import_react: { useEffect: effect => effect() },
  rendererRef: ref({ setPixelRatio() {}, setClearColor() {}, render() { throw new Error("effect rendered synchronously"); } }),
  sceneRef: ref({}),
  cameraRef: ref({}),
  roadEnvRef: ref({ setGraphicsQuality() {}, setDayMode() {} }),
  gridHelperRef: ref({}),
  hemiLightRef: ref(null),
  dirLightRef: ref(null),
  currentModelGroupRef: ref(null),
  wakeRenderLoopRef: ref(() => { if (!queued) { queued = true; queuedFrames++; } }),
  window: { devicePixelRatio: 1 },
  graphicsQuality: "quality",
  effectiveBgColor: "#000",
  activeWallpaperUrl: null,
  isDayMode: false,
  currentTheme: { ambientLightHex: "#000" },
  customColorHex: null,
  showGrid: true,
  Color: class { constructor(value) { this.value = value; } },
  applyModelQualitySettings() { throw new Error("no model is loaded"); }
};
vm.createContext(effectContext);
vm.runInContext(source.slice(effectsStart, effectsEnd), effectContext);
assert.strictEqual(queuedFrames, 1, "simultaneous graphics, background, grid and day changes share one frame");
assert.strictEqual(effectContext.gridHelperRef.current.visible, true);
assert.match(source, /rendererRef\.current\.setSize\(newWidth, newHeight\);\s*startRenderLoop\(\)/, "resize schedules a frame");
assert.match(source, /lastTime = resumeNow;[\s\S]*?else startRenderLoop\(\)/, "resume schedules a frame outside snapshot mode");

const wheelStart = source.indexOf("\tlet wheelAngle = 0;", source.indexOf("function createWheelSpinController("));
const wheelEnd = source.indexOf("\n}\nvar FRONT_DRL_ONLY_RE", wheelStart);
assert(wheelStart >= 0 && wheelEnd > wheelStart);
class Matrix {
  constructor(name = "new") { this.name = name; this.calls = []; }
  makeRotationX(value) { this.calls.push(["x", value]); return this; }
  makeRotationY(value) { this.calls.push(["y", value]); return this; }
  copy(value) { this.calls.push(["copy", value.name]); return this; }
  multiply(value) { this.calls.push(["multiply", value.name]); return this; }
  multiplyMatrices(a, b) { this.calls.push(["multiplyMatrices", a.name, b.name]); return this; }
}
const axle = radius => ({ radius, fromOriginMatrix: new Matrix("from"), toOriginMatrix: new Matrix("to"), combinedMatrix: new Matrix("combined") });
const frontAxle = axle(.5);
const rearAxle = axle(.6);
const makeBinding = axleValue => ({
  axle: axleValue, mesh: { matrix: new Matrix("mesh"), matrixWorldNeedsUpdate: false },
  parentWorldInverse: new Matrix("parent"), restWorldMatrix: new Matrix("rest")
});
const bindings = [makeBinding(frontAxle), makeBinding(rearAxle)];
const wheelContext = { Matrix4: Matrix, cornerAxles: new Map([[0, frontAxle], [2, rearAxle]]), bindings };
vm.createContext(wheelContext);
vm.runInContext(`globalThis.controller = (function() { ${source.slice(wheelStart, wheelEnd)} })();`, wheelContext);
wheelContext.controller.update(0, .1, 0);
assert.strictEqual(bindings[0].mesh.matrix.calls.length, 0, "stationary wheels skip matrix work");
wheelContext.controller.update(36, .1, .2);
assert.strictEqual(bindings[0].mesh.matrixWorldNeedsUpdate, true);
assert.deepStrictEqual(bindings[0].mesh.matrix.calls[0], ["multiplyMatrices", "parent", "combined"]);
assert.strictEqual(frontAxle.combinedMatrix.calls.filter(call => call[0] === "multiply").length, 3, "front wheels steer and spin");
assert.strictEqual(rearAxle.combinedMatrix.calls.filter(call => call[0] === "multiply").length, 2, "rear wheels spin without steering");
wheelContext.controller.reset();
assert.deepStrictEqual(bindings[1].mesh.matrix.calls.at(-1), ["multiplyMatrices", "parent", "rest"]);

const doorStart = source.indexOf("\t\t\tif (doorMarkerMaterial && (anyDoorOpen || wasAnyDoorOpen))");
const doorEnd = source.indexOf("\n\t\t\twasAnyDoorOpen = anyDoorOpen;", doorStart);
assert(doorStart >= 0 && doorEnd > doorStart);
const marker = () => ({ visible: false, scale: { setScalar(value) { this.value = value; } } });
const doorContext = {
  doorMarkerMaterial: {}, anyDoorOpen: true, wasAnyDoorOpen: false, pulse: .5,
  doorMarkerKeys: ["fl", "fr"], doorMarkers: { fl: marker(), fr: marker() },
  doors: { fl: true, fr: false }, doorPartMaterials: { fl: [], fr: [] }
};
vm.createContext(doorContext);
vm.runInContext(source.slice(doorStart, doorEnd), doorContext);
assert.strictEqual(doorContext.doorMarkers.fl.visible, true);
assert.strictEqual(doorContext.doorMarkers.fr.visible, false);
doorContext.wasAnyDoorOpen = true;
doorContext.anyDoorOpen = false;
doorContext.doors.fl = false;
vm.runInContext(source.slice(doorStart, doorEnd), doorContext);
assert.strictEqual(doorContext.doorMarkers.fl.visible, false, "closing a door clears its marker");
console.log("Render performance checks passed");
