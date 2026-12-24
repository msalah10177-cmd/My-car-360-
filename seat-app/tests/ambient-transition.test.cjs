const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
const activity = fs.readFileSync(path.join(__dirname, "../app/src/main/java/com/aerodrive/headunit/MainActivity.kt"), "utf8");
const interior = fs.readFileSync(path.join(__dirname, "../app/src/main/java/com/aerodrive/headunit/AmbientInteriorView.kt"), "utf8");
assert(activity.includes("val fullScreen = isFullScreenWindow() == true"), "preview follows primary display window mode");
assert(activity.includes("AmbientPreviewLayout.height(fullScreen, root.height"), "split preview is above controls");
assert.match(interior, /else minOf\(width\.toFloat\(\) \/ base\.width, targetHeight\.toFloat\(\) \/ base\.height\)/, "split image fits without cropping");
assert(interior.includes("if (!fullScreen) {") && interior.includes("dayBackdrop else nightBackdrop"), "split background fills the entire view in both themes");
assert(interior.includes('assets.open("ambient-base-day.png")'), "daytime artwork is included");
assert(source.includes("updateAmbientDayMode?.(isDayMode)"), "ambient preview follows the actual day/night theme");
assert(interior.includes("Color.rgb(255, 96, 0)") && activity.includes("updateAmbientWarningPreview(255)"), "warning preview shows orange");
assert(activity.includes("updateAmbientWarningPreview(null)"), "warning overlay is cleared");
assert(interior.includes("ValueAnimator.ofInt(0, peak)") && interior.includes("repeatMode = ValueAnimator.REVERSE") &&
  interior.includes("warningAnimator?.cancel()"), "warning preview breathes and stops cleanly");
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
