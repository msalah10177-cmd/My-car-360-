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
  require_react_dom: () => ({ createPortal: element => element }),
  Eye: "eye",
  RotateCw: "rotate",
  getHudGlassTint: () => "",
  getHudGlassDayTint: () => "",
  getHudGlassHighlight: () => ""
};
vm.createContext(context);
vm.runInContext(source.slice(start, end), context);
let activated = 0;
function render(fullScreen) {
  hook = 0;
  context.window.__aeroFullScreen = fullScreen;
  const bar = context.QuickViewBar({
    currentTheme: {}, onReturnHome: () => activated++, onMenuStateChange() {}
  });
  return bar.props.children[2].props.children[1];
}
let shortcut = render(false);
assert.strictEqual(shortcut.props.name, "SEAT");
assert.strictEqual(shortcut.props.label, "Open SEAT full screen");
assert.strictEqual(shortcut.props.children.type, "img");
assert.strictEqual(shortcut.props.children.props.src, "/assets/seat-logo.svg");
hook = 0;
const button = context.FloatingShortcut(shortcut.props);
button.props.onClick({ stopPropagation() {} });
assert.strictEqual(activated, 1, "one tap activates the shortcut");
shortcut = render(true);
assert.strictEqual(shortcut.props.name, "CarPlay");
assert.strictEqual(shortcut.props.label, "Open AB Launcher");
assert.strictEqual(shortcut.props.children.type, "svg", "full screen retains the CarPlay icon");
assert.strictEqual(render(null).props.label, "Screen size unavailable");
assert(!source.includes("installModelDoubleTap"), "GLB double-tap action must be removed");
assert(activity.includes('Intent("com.aibox.launcher.action.APPLY_PRESET")') && activity.includes('.putExtra("preset_index", 1)'));
assert(!activity.includes("Requested AB preset 1; full screen is not confirmed"));
assert(activity.includes('getLaunchIntentForPackage("com.aibox.launcher")'));
assert(activity.includes("Display.DEFAULT_DISPLAY"), "compare virtual display with the primary display");
assert(source.includes("activateWindowShortcut()") && source.includes("aerodrive:window-mode"));
const icon = fs.readFileSync(path.join(__dirname, "../app/src/main/res/drawable/ic_launcher_foreground.xml"), "utf8");
const logo = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/seat-logo.svg"), "utf8");
assert.strictEqual(logo.match(/ d="([^"]+)"/)[1], icon.match(/android:pathData="([^"]+)"/)[1], "logo matches launcher icon");
console.log("Launcher checks passed");
