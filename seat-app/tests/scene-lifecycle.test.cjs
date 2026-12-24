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
  assert(projectedGroundCenter("showroom", aspect) > 0.5 && projectedGroundCenter("showroom", aspect) < 0.68, "3D model should be centered");
  assert(projectedGroundCenter("road", aspect) > 0.5 && projectedGroundCenter("road", aspect) < 0.68, "Road model should be centered");
}
console.log("Scene snapshot checks passed");
