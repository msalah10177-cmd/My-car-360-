const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
const css = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/hud.css"), "utf8");
const start = source.indexOf("function resetDoorAlertPosition(");
const end = source.indexOf("\nvar ThreeCanvas", start);
assert(start >= 0 && end > start);
const context = {};
vm.createContext(context);
vm.runInContext(source.slice(start, end), context);

class Point {
  set(x, y, z) { this.x = x; this.y = y; this.z = z; return this; }
  applyMatrix4(model) {
    const x = this.x;
    this.x = x * model.cos - this.z * model.sin + model.x;
    this.z = x * model.sin + this.z * model.cos + model.z;
    this.y += model.y;
    return this;
  }
  project(camera) {
    this.x = (this.x - camera.x) / 10;
    this.y = (this.y - camera.y) / 10;
    this.z = (this.z - camera.z) / 10;
    return this;
  }
}
const alert = { style: {} };
const bounds = { min: { x: -1, y: 0, z: -2 }, max: { x: 1, y: 2, z: 2 } };
const model = { matrixWorld: { x: 0, y: 0, z: 0, cos: 1, sin: 0 } };
const camera = { x: 0, y: 0, z: 0 };
const place = (width = 1000, height = 600) =>
  context.positionDoorAlert(alert, bounds, model, camera, width, height, new Point());

place();
assert.strictEqual(alert.style.left, "500px");
assert.strictEqual(alert.style.top, "238px");
assert.strictEqual(alert.style.transform, "translate(-50%, -100%)");
model.matrixWorld.x = 2;
place();
assert.strictEqual(alert.style.left, "600px", "alert follows the car");
camera.x = 1;
place();
assert.strictEqual(alert.style.left, "550px", "alert follows camera changes");
model.matrixWorld.y = 1;
place(500, 300);
assert.strictEqual(alert.style.left, "275px", "alert follows split-screen dimensions");
assert.strictEqual(alert.style.top, "103px");
model.matrixWorld.cos = 0;
model.matrixWorld.sin = 1;
place();
assert.strictEqual(alert.style.left, "550px", "alert follows a rotated model");
model.matrixWorld.x = 100;
place();
assert.strictEqual(alert.style.left, "980px", "alert stays inside the viewport");
model.matrixWorld.z = 100;
place();
assert.strictEqual(alert.style.left, "", "off-camera model falls back to dashboard position");
assert.strictEqual(alert.style.top, "");
assert.strictEqual(alert.style.bottom, "");
model.matrixWorld.z = 0;
alert.childElementCount = 2;
place();
assert.strictEqual(alert.style.left, "963px", "both icons stay within the viewport when shown together");
model.matrixWorld.x = 0;
model.matrixWorld.y = 4;
camera.x = 0;
context.positionDoorAlert(alert, bounds, model, camera, 1000, 600, new Point(), { left: 440, right: 560, top: 78, bottom: 140 });
assert.strictEqual(alert.style.top, "180px", "alerts must clear the speed widget when their positions overlap");
context.positionDoorAlert(alert, bounds, model, camera, 1000, 600, new Point(), { left: 50, right: 150, top: 78, bottom: 140 });
assert.strictEqual(alert.style.top, "118px", "alerts continue to follow the model when the speed widget is elsewhere");
assert.match(css, /\.hud-door-alert\s*\{[^}]*width:\s*34px;[^}]*height:\s*34px;/s);
assert.match(css, /\.hud-door-alert svg\s*\{[^}]*width:\s*20px;[^}]*height:\s*20px;/s);
assert.match(source, /\(nativeCanbus\.anyDoorOpen \|\| isServiceAlert && !serviceAnimationDismissed\).*?ref: doorAlertRef,/s);
assert.match(source, /className: "hud-model-alerts"/);
assert.match(source, /className: "hud-door-alert hud-service-alert"/);
assert.match(css, /\.hud-service-alert\s*\{[^}]*pointer-events:\s*auto/s);
console.log("Door alert position checks passed");
