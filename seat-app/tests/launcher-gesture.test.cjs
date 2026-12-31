const fs = require("fs");
const path = require("path");
const assert = require("assert");
const vm = require("vm");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
const activity = fs.readFileSync(path.join(__dirname, "../app/src/main/java/com/aerodrive/headunit/MainActivity.kt"), "utf8");
const start = source.indexOf("function FloatingShortcut(");
const end = source.indexOf("\n// src/utils/storage.ts", start);
assert(start >= 0 && end > start);
let hook = 0;
const context = {
  import_react: {
    memo: fn => fn,
    useState: initial => [++hook === 3 ? true : typeof initial === "function" ? initial() : initial, () => {}],
    useRef: initial => ({ current: initial }),
    useEffect() {},
    useLayoutEffect() {}
  },
  import_jsx_runtime: {
    jsx: (type, props) => ({ type, props }),
    jsxs: (type, props) => ({ type, props }),
    Fragment: "fragment"
  },
  window: { AeroDriveNative: {}, localStorage: { getItem: () => null } },
  document: { body: {} },
  require_react_dom: () => ({ createPortal: (element, target) => { assert.strictEqual(target, context.document.body); return element; } }),
  Eye: "eye",
  RotateCw: "rotate",
  getHudGlassTint: () => "",
  getHudGlassDayTint: () => "",
  getHudGlassHighlight: () => ""
};
vm.createContext(context);
vm.runInContext(source.slice(start, end), context);
let activated = 0;
let closed = 0;
context.window.AeroDriveNative.closePane = () => closed++;
function render(pane) {
  hook = 0;
  context.window.__aeroPane = pane;
  const bar = context.QuickViewBar({
    currentTheme: {}, onReturnHome: () => activated++, onMenuStateChange() {}, shortcutTarget: {}
  });
  return bar.props.children[2].props.children;
}
let shortcuts = render("home");
assert.strictEqual(shortcuts[1].props.label, "Open CarPlay");
assert.strictEqual(shortcuts[2], false, "return to full screen is hidden at home");
hook = 0;
const button = context.FloatingShortcut(shortcuts[1].props);
button.props.onClick({ stopPropagation() {} });
assert.strictEqual(activated, 1, "one tap activates the shortcut");
shortcuts = render("carlink");
assert.strictEqual(shortcuts[1], false, "CarPlay shortcut is hidden while open");
shortcuts[2].props.onActivate();
assert.strictEqual(closed, 1, "full screen closes the pane");
assert.strictEqual(render("ambient")[0], false, "ambient shortcut is hidden while open");
assert.strictEqual(render("home").length, 3, "manual camera shortcut is removed");
assert.strictEqual(render("camera")[2], false, "camera view has no full-screen shortcut");
assert.strictEqual(render("carlink")[0], false, "ambient shortcut moves to the dock in split view");
assert(source.includes('className: "hud-dock-button hud-split-shortcut", title: "Open CarPlay"'));
assert(source.includes('className: "hud-dock-button hud-split-shortcut", title: "Ambient light"'));
assert(source.includes("window.AeroDriveNative.openAppWidget()"), "dock opens the app drawer");
assert(!source.includes("installModelDoubleTap"), "GLB double-tap action must be removed");
assert(activity.includes("runOnUiThread { showCarLink() }") && activity.includes('const val CARLINK_PACKAGE = "com.syu.carlink"'));
assert(source.includes("activateWindowShortcut()") && source.includes("aerodrive:pane"));
const icon = fs.readFileSync(path.join(__dirname, "../app/src/main/res/drawable/ic_launcher_foreground.xml"), "utf8");
const logo = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/seat-logo.svg"), "utf8");
assert.strictEqual(logo.match(/ d="([^"]+)"/)[1], icon.match(/android:pathData="([^"]+)"/)[1], "logo matches launcher icon");
console.log("Launcher checks passed");
