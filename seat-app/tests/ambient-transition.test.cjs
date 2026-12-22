const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v157.js"), "utf8");
const start = source.indexOf("\t\tconst previousScene = sceneSnapshotRef.current;");
const end = source.indexOf('\n\t\twindow.addEventListener("aerodrive:ambient-transition"', start);
assert(start >= 0 && end > start);

class Vector {
  constructor(x, y, z) { this.x = x; this.y = y; this.z = z; }
  clone() { return new Vector(this.x, this.y, this.z); }
  copy(v) { this.x = v.x; this.y = v.y; this.z = v.z; return this; }
  sub(v) { this.x -= v.x; this.y -= v.y; this.z -= v.z; return this; }
  addScaledVector(v, s) { this.x += v.x * s; this.y += v.y * s; this.z += v.z * s; return this; }
  distanceTo(v) { return Math.hypot(this.x - v.x, this.y - v.y, this.z - v.z); }
}

const context = {
  sceneSnapshotRef: { current: null },
  window: {},
  camera: { position: new Vector(0, 0, 10) },
  controls: { target: new Vector(0, 0, 0), minDistance: 2.6 },
  isWelcomeIntroRef: { current: false },
  currentModelGroupRef: { current: { position: { x: 0 }, rotation: { y: 0.4 } } },
  shadowDiscRef: { current: null },
  targetCameraPosRef: { current: new Vector(0, 0, 0) },
  targetLookAtRef: { current: new Vector(0, 0, 0) },
  targetModelRotationYRef: { current: 0 },
  targetModelPosXRef: { current: 0 },
  isTransitioningRef: { current: false },
  startRenderLoop() { context.wakes++; },
  wakes: 0
};
vm.createContext(context);
vm.runInContext(source.slice(start, end) + "\nthis.transition = handleAmbientTransition;", context);
context.transition({ detail: { enter: true } });
assert.strictEqual(context.targetCameraPosRef.current.z, 3.2);
assert.strictEqual(context.targetModelRotationYRef.current, 0.4);
assert.strictEqual(context.isTransitioningRef.current, true);
context.transition({ detail: { enter: true } });
assert.strictEqual(context.wakes, 1);
context.camera.position.z = 4;
context.transition({ detail: { enter: false } });
assert.strictEqual(context.targetCameraPosRef.current.z, 10);
assert.strictEqual(context.wakes, 2);
context.transition({ detail: { enter: false } });
assert.strictEqual(context.wakes, 2);
console.log("Ambient transition checks passed");
