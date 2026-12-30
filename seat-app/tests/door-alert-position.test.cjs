const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
const css = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/hud.css"), "utf8");
const start = source.indexOf("var DAYS = [");
const end = source.indexOf("\n// src/constants/wallpapers.ts", start);
assert(start >= 0 && end > start);
const context = {
  import_react: {
    memo: component => component,
    useState: initial => [typeof initial === "function" ? initial() : initial, () => {}],
    useRef: initial => ({ current: initial }),
    useEffect: () => {}
  },
  import_jsx_runtime: {
    jsx: (type, props) => ({ type, props }),
    jsxs: (type, props) => ({ type, props })
  },
  CircleAlert: "CircleAlert", Wrench: "Wrench", Navigation: "Navigation",
  useVehicleSpeed: (speed, available) => available ? speed : null,
  window: {}
};
vm.createContext(context);
vm.runInContext(source.slice(start, end), context);

assert.strictEqual(context.VehicleAlerts({ anyDoorOpen: false, serviceAlert: false }), null);
const door = context.VehicleAlerts({ anyDoorOpen: true, serviceAlert: false });
assert.strictEqual(door.props.children[0].props["aria-label"], "Door, hood, or trunk open alert");
assert.strictEqual(door.props.children[0].props.children.props.className, "text-amber-300");
assert.strictEqual(door.props.children[1], false);
let dismissed = 0;
const both = context.VehicleAlerts({
  anyDoorOpen: true, serviceAlert: true,
  serviceReading: { km: 200, source: "vehicle", overdue: false },
  onDismissService: () => dismissed++
});
assert(both.props.children[0]);
assert.strictEqual(both.props.children[1].props["aria-label"], "Clear oil service alarm");
both.props.children[1].props.onClick();
assert.strictEqual(dismissed, 1);
const serviceOnly = context.VehicleAlerts({
  anyDoorOpen: false, serviceAlert: true,
  serviceReading: { km: 10, overdue: true }
});
assert.strictEqual(serviceOnly.props.children[0], false);
assert(serviceOnly.props.children[1].props.title.includes("overdue"));
for (const showSpeedometer of [true, false]) {
  const hud = context.ClockHUD({ currentTheme: { accentTextColor: "#fff" }, showSpeedometer, alerts: door });
  const top = hud.props.children.find(child => child && child.props.className?.includes("hud-top"));
  assert.strictEqual(top.props.children.at(-1), door, "warnings stay below the speedometer, even when it is hidden");
  if (showSpeedometer) assert(top.props.children.at(-2).props.className.includes("hud-speed"));
}
assert(!source.includes("positionDoorAlert("), "warnings must not be repositioned per frame");
assert.match(css, /\.hud-model-alerts\s*\{[^}]*margin-top:\s*4px/s);
assert.match(css, /\.hud-service-alert\s*\{[^}]*pointer-events:\s*auto/s);
console.log("Door alert position checks passed");
