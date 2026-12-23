const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
let page = 0;
const touch = { current: null };
const context = {
  import_react: {
    memo: component => component,
    useState: () => [page, next => { page = next; }],
    useRef: () => touch
  },
  import_jsx_runtime: {
    jsx: (type, props) => ({ type, props }),
    jsxs: (type, props) => ({ type, props })
  }
};
vm.createContext(context);
const serviceStart = source.indexOf("function decodeCandidateOil(");
const serviceEnd = source.indexOf("\nfunction serviceAlertState(", serviceStart);
const infoStart = source.indexOf("function formatDriveTime(");
const infoEnd = source.indexOf("\nvar NativeCanbusHud", infoStart);
const cameraStart = source.indexOf("function setInfoCameraOffset(");
const cameraEnd = source.indexOf("\nfunction captureSceneSnapshot(", cameraStart);
assert(serviceStart >= 0 && serviceEnd > serviceStart && infoStart >= 0 && infoEnd > infoStart && cameraStart >= 0 && cameraEnd > cameraStart);
vm.runInContext(source.slice(serviceStart, serviceEnd) + source.slice(infoStart, infoEnd) + source.slice(cameraStart, cameraEnd), context);

assert.strictEqual(context.formatFactoryTrip((1 << 29) | 177, "fuel"), "17.7 km/L");
assert.strictEqual(context.formatFactoryTrip(640, "range"), "640 km");
assert.strictEqual(context.formatFactoryTrip(31, "distance"), "31 km");
assert.strictEqual(context.formatFactoryTrip(43, "time"), "43m");
assert.strictEqual(context.formatFactoryTrip(44, "speed"), "44 km/h");
assert.strictEqual(context.formatFactoryTrip(65535, "fuel"), "--");
assert.strictEqual(context.formatFactoryTrip(null, "speed"), "--");
assert.strictEqual(context.formatFactoryTrip(-1, "time"), "--");
assert.strictEqual(context.formatFactoryService((1 << 24) | 50), "5,000 km remaining");
assert.strictEqual(context.formatFactoryService((2 << 24) | 10, true), "10 days overdue");
assert.strictEqual(context.formatFactoryService(0), "--");

const snapshot = { syuBound: true, factoryInfo: { 97: (1 << 29) | 177, 100: 43, 170: (1 << 24) | 50 } };
let panel = context.VehicleInfoPanel({ snapshot, isDayMode: false });
let rows = panel.props.children[1].props.children;
assert.strictEqual(rows[0].props.children[1].props.children, "17.7 km/L");
panel.props.onTouchStart({ touches: [{ clientX: 200 }] });
panel.props.onTouchEnd({ changedTouches: [{ clientX: 100 }] });
assert.strictEqual(page, 1);
panel = context.VehicleInfoPanel({ snapshot, isDayMode: false });
rows = panel.props.children[1].props.children;
assert.strictEqual(rows[2].props.children[1].props.children, "5,000 km remaining");
panel.props.children[0].props.children[0].props.onClick();
assert.strictEqual(page, 0);
panel = context.VehicleInfoPanel({ snapshot: { ...snapshot, syuBound: false }, isDayMode: false });
assert.strictEqual(panel.props.children[1].props.children[0].props.children[1].props.children, "--");

const calls = [];
const camera = {
  setViewOffset: (...args) => calls.push(args),
  clearViewOffset: () => calls.push("clear")
};
context.setInfoCameraOffset(camera, 1000, 500, "info");
assert.deepStrictEqual(calls[0], [1000, 500, 240, 0, 1000, 500]);
context.setInfoCameraOffset(camera, 1000, 500, "road");
context.setInfoCameraOffset(camera, 500, 1000, "info");
assert.deepStrictEqual(calls.slice(1), ["clear", "clear"]);

let menuOpen = true;
let selectedView;
let rotationToggles = 0;
const menuContext = {
  import_react: {
    memo: component => component,
    useState: () => [menuOpen, update => { menuOpen = typeof update === "function" ? update(menuOpen) : update; }],
    useRef: () => ({ current: null }),
    useEffect: () => {},
    useLayoutEffect: () => {}
  },
  import_jsx_runtime: context.import_jsx_runtime,
  useShortcutsReady: () => false,
  Eye: "eye", Camera: "camera", Compass: "compass", MoveHorizontal: "side",
  SlidersHorizontal: "sliders", RotateCw: "rotate"
};
const menuStart = source.indexOf("var QuickViewBar =");
const menuEnd = source.indexOf("\n// src/", menuStart);
assert(menuStart >= 0 && menuEnd > menuStart);
vm.createContext(menuContext);
vm.runInContext(source.slice(menuStart, menuEnd), menuContext);
const menuProps = {
  currentTheme: { colorHex: "#000" }, activeView: "tilt", appMode: "info", autoRotate: false,
  onSelectView: view => { selectedView = view; }, onToggleAutoRotate: () => { rotationToggles++; }, onMenuStateChange() {}
};
const menu = menuContext.QuickViewBar(menuProps);
const [viewButtons, rotationButton] = menu.props.children[1].props.children;
assert.deepStrictEqual(Array.from(viewButtons, button => button.props["aria-label"]), ["Front view", "Back view", "Tilt view", "Side view"]);
assert.strictEqual(viewButtons[2].props["aria-pressed"], true);
viewButtons[3].props.onClick({ stopPropagation() {} });
assert.strictEqual(selectedView, "side");
assert.strictEqual(rotationButton.props["aria-pressed"], false);
assert.strictEqual(rotationButton.props.disabled, false);
rotationButton.props.onClick({ stopPropagation() {} });
assert.strictEqual(rotationToggles, 1);
const enabledMenu = menuContext.QuickViewBar({ ...menuProps, autoRotate: true });
assert.strictEqual(enabledMenu.props.children[1].props.children[1].props["aria-pressed"], true);
const roadMenu = menuContext.QuickViewBar({ ...menuProps, appMode: "road" });
assert.strictEqual(roadMenu.props.children[1].props.children[1].props.disabled, true);
menu.props.children[0].props.onClick({ stopPropagation() {} });
assert.strictEqual(menuOpen, false);
console.log("Vehicle info checks passed");
