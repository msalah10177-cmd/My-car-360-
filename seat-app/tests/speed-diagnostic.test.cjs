const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
const start = source.indexOf("function useSpeedDiagnostic(");
const end = source.indexOf("\nfunction App()", start);
assert(start >= 0 && end > start);
let index = 0;
const hooks = [];
let shared = null;
let nativeRunning = false;
let sample = { active: true, elapsedMs: 12000, canbus: { 42: { ageMs: 100, ints: [100], floats: [] } } };
const context = {
  import_react: {
    useState(initial) {
      const current = index++;
      if (!(current in hooks)) hooks[current] = initial;
      return [hooks[current], value => { hooks[current] = value; }];
    },
    useRef(initial) {
      const current = index++;
      if (!(current in hooks)) hooks[current] = { current: initial };
      return hooks[current];
    },
    useEffect() {}
  },
  window: {
    setTimeout() { return 1; },
    clearTimeout() {},
    AeroDriveNative: {
      startSpeedDiagnostic() { nativeRunning = true; return true; },
      stopSpeedDiagnostic() { nativeRunning = false; },
      readSpeedDiagnostic() { return JSON.stringify(sample); },
      shareSpeedDiagnostic(report) { shared = report; return true; }
    }
  },
  console
};
vm.createContext(context);
vm.runInContext(source.slice(start, end), context);
const render = () => { index = 0; return context.useSpeedDiagnostic(true); };
let diagnostic = render();
assert.strictEqual(diagnostic.active, false);
diagnostic.start();
diagnostic = render();
assert.strictEqual(diagnostic.active, true);
assert.strictEqual(nativeRunning, true);
diagnostic.add();
assert.match(render().status, /Enter the dashboard speed/);
diagnostic.setReference("40");
sample = { active: true, elapsedMs: 11000, canbus: {} };
render().add();
assert.match(render().status, /No CANBus updates/);
sample = { active: true, elapsedMs: 12000, canbus: { 42: { ageMs: 100, ints: [100], floats: [] } } };
render().add();
diagnostic = render();
assert.strictEqual(diagnostic.count, 1);
const report = JSON.parse(diagnostic.report);
assert.strictEqual(report.samples[0].dashboardKmh, 40);
assert.strictEqual(report.samples[0].canbus["42"].ageMs, 100);
assert.strictEqual(shared, null, "capture must not be sent automatically");
diagnostic.share();
assert.strictEqual(nativeRunning, false);
assert.strictEqual(JSON.parse(shared).samples.length, 1);
assert.strictEqual(render().active, false);
render().start();
diagnostic = render();
assert.strictEqual(diagnostic.count, 0, "starting a new capture clears old samples");
diagnostic.setReference("0");
sample = { active: false };
render().add();
assert.strictEqual(render().active, false, "disconnect must stop capture");
assert.match(render().status, /disconnected or capture expired/);
render().start();
render().discard();
assert.strictEqual(nativeRunning, false);
assert.strictEqual(render().count, 0);
assert.strictEqual(render().status, "Capture discarded.");
assert(source.indexOf('activeTab === "settings"') < source.indexOf('children: "Vehicle speed diagnostic"'));
console.log("Speed diagnostic checks passed");
