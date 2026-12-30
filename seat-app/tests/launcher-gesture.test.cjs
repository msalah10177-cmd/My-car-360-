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
  require_react_dom: () => ({ createPortal: (element, target) => { if (element?.props?.label === "Quick ambient colors") assert.strictEqual(target, context.document.body, "floating shortcut must escape the hidden fuel row"); return element; } }),
  Eye: "eye",
  RotateCw: "rotate",
  getHudGlassTint: () => "",
  getHudGlassDayTint: () => "",
  getHudGlassHighlight: () => ""
};
vm.createContext(context);
vm.runInContext(source.slice(start, end), context);
let activated = 0;
let quickColors = 0;
context.window.AeroDriveNative.showAmbientQuickColors = () => quickColors++;
function render(fullScreen) {
  hook = 0;
  context.window.__aeroFullScreen = fullScreen;
  const bar = context.QuickViewBar({
    currentTheme: {}, onReturnHome: () => activated++, onMenuStateChange() {}, shortcutTarget: {}
  });
  return bar.props.children[2].props.children[1];
}
function renderQuick(fullScreen) {
  hook = 0;
  context.window.__aeroFullScreen = fullScreen;
  return context.QuickViewBar({ currentTheme: {}, onReturnHome() {}, onMenuStateChange() {}, shortcutTarget: {} }).props.children[2].props.children[2];
}
const quick = renderQuick(false);
assert.strictEqual(quick.props.label, "Quick ambient colors");
assert.strictEqual(quick.props.compact, true);
quick.props.onActivate();
assert.strictEqual(quickColors, 1, "quick lamp opens the color menu");
assert.strictEqual(renderQuick(true), false, "quick lamp is only shown in split screen");
assert.strictEqual(renderQuick(null), false, "quick lamp is hidden while window mode is unknown");
const quickMenu = activity.slice(activity.indexOf("private fun showAmbientQuickColorsMenu()"), activity.indexOf("private fun showAmbientLightControls()"));
assert(quickMenu.includes("isOutsideTouchable = true") && quickMenu.includes("menu.dismiss()"), "menu closes on outside tap or selection");
assert(quickMenu.includes("ambientWriteCharacteristic == null || !ambientNotificationsReady") && quickMenu.includes("ambientModeReady()"), "color commands require a connected and ready controller");
assert(quickMenu.includes("handleBleShortcut()"), "disconnected floating shortcut starts connection instead of doing nothing");
assert(quickMenu.includes("AMBIENT_SELECTED_ZONE") && quickMenu.includes("AMBIENT_MATCH_ZONES") && quickMenu.includes("sendAmbientColor(color, zone,"), "quick colors respect the normal zone settings and command path");
let shortcut = render(false);
assert.strictEqual(shortcut.props.name, "SEAT");
assert.strictEqual(shortcut.props.label, "Open SEAT full screen");
assert.strictEqual(shortcut.props.children.type, "img");
assert.strictEqual(shortcut.props.children.props.src, "/assets/seat-logo.svg");
assert.strictEqual(shortcut.props.docked, true, "split shortcut belongs to the shared panel");
hook = 0;
const button = context.FloatingShortcut(shortcut.props);
button.props.onClick({ stopPropagation() {} });
assert.strictEqual(activated, 1, "one tap activates the shortcut");
shortcut = render(true);
assert.strictEqual(shortcut.props.name, "CarPlay");
assert.strictEqual(shortcut.props.docked, false, "full-screen shortcut remains draggable");
assert.strictEqual(shortcut.props.label, "Open AB Launcher");
assert.strictEqual(shortcut.props.children.type, "svg", "full screen retains the CarPlay icon");
assert.strictEqual(render(null).props.label, "Screen size unavailable");
assert(!source.includes("installModelDoubleTap"), "GLB double-tap action must be removed");
assert(activity.includes("false -> launchSeatFromAndroidLauncher()"), "split-screen SEAT shortcut launches the app through Android");
assert(activity.includes("private fun launchSeatFromAndroidLauncher()"));
assert(activity.includes("packageManager.getLaunchIntentForPackage(packageName)"));
const seatLaunch = activity.slice(activity.indexOf("private fun launchSeatFromAndroidLauncher()"), activity.indexOf("private fun openAbLauncher()"));
assert(seatLaunch.includes("Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED"), "match factory launcher task flags");
assert(seatLaunch.includes("ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY)"), "target the main display rather than AB's virtual display");
assert(seatLaunch.includes("startActivity(intent, options.toBundle())"), "pass the display options to Android");
assert(seatLaunch.includes("hasWindowFocus() && isFullScreenWindow() == false") && seatLaunch.includes("use the factory app drawer"), "report an unsuccessful move when the split window remains focused");
assert(!activity.includes("com.aibox.launcher.action.APPLY_PRESET"), "split-screen must not request an AB preset");
assert(activity.includes('getLaunchIntentForPackage("com.aibox.launcher")'));
assert(activity.includes("Display.DEFAULT_DISPLAY"), "compare virtual display with the primary display");
assert(source.includes("activateWindowShortcut()") && source.includes("aerodrive:window-mode"));
const icon = fs.readFileSync(path.join(__dirname, "../app/src/main/res/drawable/ic_launcher_foreground.xml"), "utf8");
const logo = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/seat-logo.svg"), "utf8");
assert.strictEqual(logo.match(/ d="([^"]+)"/)[1], icon.match(/android:pathData="([^"]+)"/)[1], "logo matches launcher icon");
console.log("Launcher checks passed");
