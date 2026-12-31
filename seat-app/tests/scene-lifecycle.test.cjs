const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
const start = source.indexOf("function captureSceneSnapshot(");
const end = source.indexOf("\nvar ThreeCanvas", start);
assert(start >= 0 && end > start);
const context = {};
vm.createContext(context);
vm.runInContext(source.slice(start, end), context);

class Vector {
  constructor(...values) { this.values = values; }
  toArray() { return [...this.values]; }
  fromArray(values) { this.values = [...values]; return this; }
  set(...values) { this.values = values; return this; }
}
const camera = { position: new Vector(1, 2, 3) };
const controls = { target: new Vector(4, 5, 6) };
const model = { position: new Vector(7, 8, 9), rotation: new Vector(0.1, 0.2, 0.3, "XYZ") };
const ambient = { position: new Vector(10, 11, 12), target: new Vector(13, 14, 15) };
const saved = context.captureSceneSnapshot(camera, controls, model, ambient);
camera.position.set(0, 0, 0);
controls.target.set(0, 0, 0);
model.position.set(0, 0, 0);
model.rotation.set(0, 0, 0);
context.restoreSceneSnapshot(saved, camera, controls, model, true);
assert.deepStrictEqual(camera.position.values, [1, 2, 3]);
assert.deepStrictEqual(controls.target.values, [4, 5, 6]);
assert.deepStrictEqual(model.position.values, [7, 8, 9]);
assert.deepStrictEqual(model.rotation.values, [0.1, 0.2, 0.3]);
context.restoreSceneSnapshot(saved, camera, controls, model, false);
assert.deepStrictEqual(camera.position.values, [10, 11, 12]);
assert.deepStrictEqual(controls.target.values, [13, 14, 15]);
const withoutModel = context.captureSceneSnapshot(camera, controls, null, null);
assert.strictEqual(withoutModel.modelPosition, null);
assert.strictEqual(withoutModel.modelRotation, null);
context.restoreSceneSnapshot(withoutModel, camera, controls, model, false);

const configStart = source.indexOf("function getTargetCameraConfig(");
const configEnd = source.indexOf("\nfunction getTargetModelPosX(", configStart);
assert(configStart >= 0 && configEnd > configStart);
vm.runInContext(source.slice(configStart, configEnd), context);
const point = () => ({ set(x, y, z) { Object.assign(this, { x, y, z }); return this; } });
function projectedGroundCenter(mode, aspect) {
  const { pos, lookAt } = context.getTargetCameraConfig(mode, "tilt", aspect, 0, point(), point());
  const dx = lookAt.x - pos.x, dy = lookAt.y - pos.y, dz = lookAt.z - pos.z;
  const length = Math.hypot(dx, dy, dz), horizontal = Math.hypot(dx, dz);
  const depth = (-pos.x * dx - pos.y * dy - pos.z * dz) / length;
  const up = -pos.y * horizontal / length - dy * (-pos.x * dx - pos.z * dz) / (length * horizontal);
  return 0.5 - up / depth / Math.tan(Math.PI / 8) / 2;
}
for (const aspect of [16 / 9, 0.65]) {
  assert(projectedGroundCenter("showroom", aspect) > 0.66, "restore old 3D framing");
  assert(projectedGroundCenter("road", aspect) > 0.72, "restore old Road framing");
}
const resizeStart = source.indexOf("\t\tconst handleResize = () => {");
const resizeEnd = source.indexOf('\n\t\twindow.addEventListener("resize", handleResize);', resizeStart);
assert(resizeStart >= 0 && resizeEnd > resizeStart);
const cameraPosition = new Vector(2, 4, 9);
const cameraTarget = new Vector(1, 2, 3);
const resizeContext = {
  container: { clientWidth: 350, clientHeight: 700 },
  rendererRef: { current: { setSize() {} } },
  cameraRef: { current: { aspect: 1, position: cameraPosition, updateProjectionMatrix() {} } },
  camera: { position: cameraPosition }, controls: { target: cameraTarget },
  infoOpenRef: { current: false }, sportActiveRef: { current: false }, activeViewRef: { current: "tilt" },
  window: { innerWidth: 350, innerHeight: 700, __aeroPane: "carlink" },
  lastWidth: 1000, lastHeight: 700, setInfoCameraOffset() {}, startRenderLoop() {},
  speedRef: { current: 0 }, speedUnitRef: { current: "kmh" }, isWelcomeIntroRef: { current: false },
  ambientSavedCamera: null, parkingSavedView: null, isTransitioningRef: { current: false },
  fitAfterResize: false, resizeCameraFit: null, fitCameraAfterResize: () => null,
  targetCameraPosRef: { current: new Vector() }, targetLookAtRef: { current: new Vector() },
  currentModelGroupRef: { current: { rotation: { y: .4 } } }, targetModelRotationYRef: { current: 0 }
};
Vector.prototype.copy = function(other) { return this.fromArray(other.toArray()); };
vm.createContext(resizeContext);
vm.runInContext(source.slice(resizeStart, resizeEnd) + "\nglobalThis.resize = handleResize;", resizeContext);
resizeContext.resize();
assert.deepStrictEqual(resizeContext.targetCameraPosRef.current.values, [2, 4, 9], "split keeps the manual camera position and zoom");
assert.deepStrictEqual(resizeContext.targetLookAtRef.current.values, [1, 2, 3], "split keeps the manual look target");
assert.strictEqual(resizeContext.targetModelRotationYRef.current, .4);
resizeContext.container.clientWidth = 1000;
resizeContext.window.__aeroPane = "home";
resizeContext.resize();
assert.deepStrictEqual(resizeContext.targetCameraPosRef.current.values, [2, 4, 9], "full screen keeps the same camera position");

const fitStart = source.indexOf("function fitCameraToModel(");
const fitEnd = source.indexOf("\nfunction setInfoCameraOffset(", fitStart);
assert(fitStart >= 0 && fitEnd > fitStart);
class Point {
  constructor(x, y, z) { Object.assign(this, { x, y, z }); }
  clone() { return new Point(this.x, this.y, this.z); }
  copy(p) { Object.assign(this, p); return this; }
  sub(p) { this.x -= p.x; this.y -= p.y; this.z -= p.z; return this; }
  length() { return Math.hypot(this.x, this.y, this.z); }
  distanceTo(p) { return this.clone().sub(p).length(); }
  normalize() { const n = this.length(); this.x /= n; this.y /= n; this.z /= n; return this; }
  addScaledVector(p, n) { this.x += p.x * n; this.y += p.y * n; this.z += p.z * n; return this; }
  project(camera) { const depth = camera.position.z - this.z; this.x /= depth * camera.aspect; this.y /= depth; this.z = depth > 0 ? 0 : 2; return this; }
}
const makeCamera = (distance, aspect) => ({
  position: new Point(0, 0, distance), aspect, far: 200,
  clone() { return makeCamera(this.position.z, this.aspect); },
  lookAt() {}, updateMatrixWorld() {}
});
const fitContext = {
  Vector3: Point,
  Box3: class {
    setFromObject(model) { this.min = model.min; this.max = model.max; return this; }
    isEmpty() { return false; }
  }
};
vm.createContext(fitContext);
vm.runInContext(source.slice(fitStart, fitEnd), fitContext);
const car = { min: new Point(-2, -1, -1), max: new Point(2, 1, 1), updateMatrixWorld() {} };
const fitControls = { target: new Point(0, 0, 0), maxDistance: 35 };
const fitCamera = makeCamera(4, .5);
const fitted = fitContext.fitCameraAfterResize(fitCamera, fitControls, car, null);
assert(fitted && fitCamera.position.z > 4, "a cropped narrow view zooms out");
assert.strictEqual(fitCamera.position.x, 0, "fitting preserves viewing direction");
fitCamera.aspect = 2;
assert.strictEqual(fitContext.fitCameraAfterResize(fitCamera, fitControls, car, fitted), null);
assert.strictEqual(fitCamera.position.z, 4, "returning to a wider pane restores the previous zoom");
fitCamera.aspect = .5;
const refitted = fitContext.fitCameraAfterResize(fitCamera, fitControls, car, null);
fitCamera.position.z += 2;
const manuallyChanged = fitCamera.position.z;
fitCamera.aspect = 2;
fitContext.fitCameraAfterResize(fitCamera, fitControls, car, refitted);
assert.strictEqual(fitCamera.position.z, manuallyChanged, "a manual zoom is not overwritten by an older automatic fit");
assert.strictEqual(fitContext.fitCameraToModel(fitCamera, fitControls, null), false, "missing models are ignored");
console.log("Scene snapshot checks passed");
