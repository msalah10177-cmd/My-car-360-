const fs = require("fs");
const path = require("path");
const assert = require("assert");
const vm = require("vm");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
const start = source.indexOf("function FloatingShortcut(");
const end = source.indexOf("\n// src/utils/storage.ts", start);
assert(start >= 0 && end > start);
let hook = 0;
let activations = 0;
let stored;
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
  window: {
    AeroDriveNative: { openMusicAccessSettings: () => activations++ },
    innerWidth: 1000, innerHeight: 600,
    localStorage: { getItem: () => null, setItem: (key, value) => { stored = [key, JSON.parse(value)]; } }
  },
  document: { body: {} },
  require_react_dom: () => ({ createPortal: element => element }),
  Eye: "eye", RotateCw: "rotate",
  getHudGlassTint: () => "", getHudGlassDayTint: () => "", getHudGlassHighlight: () => ""
};
vm.createContext(context);
vm.runInContext(source.slice(start, end), context);

function bar(fullScreen) {
  hook = 0;
  context.window.__aeroFullScreen = fullScreen;
  return context.QuickViewBar({ currentTheme: {}, onReturnHome() {}, onMenuStateChange() {} });
}
assert.strictEqual(bar(false).props.children[3], false, "music is hidden in split screen");
assert.strictEqual(bar(null).props.children[3], false, "unknown window mode must not show music");
assert.strictEqual(bar(true).props.children[3].type, context.CarLinkMusicWidget, "music is shown in full screen");

function widget(music) {
  hook = 0;
  context.window.__aeroCarLinkMusic = music;
  return context.CarLinkMusicWidget({ onStorageError() {} });
}
let element = widget({ status: "permission" });
assert.strictEqual(element.props.children.props.children[1].props.children[0].props.children, "Tap to enable notification access");
element.props.onActivate();
assert.strictEqual(activations, 1, "access settings only open when requested");
element = widget({ status: "no_session" });
element.props.onActivate();
assert.strictEqual(activations, 1);
assert.strictEqual(element.props.children.props.children[1].props.children[0].props.children, "Waiting for a CarLink media session");
element = widget({ status: "no_metadata" });
assert.strictEqual(element.props.children.props.children[1].props.children[0].props.children, "CarLink did not share song details");
element = widget({ status: "ready", title: "Song", artist: "Artist", album: "Album", art: "data:image/png;base64,abc" });
const parts = element.props.children.props.children;
assert.strictEqual(parts[0].props.src, "data:image/png;base64,abc");
assert.deepStrictEqual(Array.from(parts[1].props.children, child => child.props.children), ["Song", "Artist", "Album"]);

hook = 0;
const button = context.FloatingShortcut(element.props);
const target = { getBoundingClientRect: () => ({ left: 10, top: 76, width: 250, height: 74 }), setPointerCapture() {} };
button.props.onPointerDown({ button: 0, pointerId: 1, clientX: 20, clientY: 80, currentTarget: target, stopPropagation() {} });
button.props.onPointerMove({ pointerId: 1, clientX: 120, clientY: 180, stopPropagation() {} });
button.props.onPointerUp({ pointerId: 1, stopPropagation() {} });
assert.strictEqual(stored[0], "seat_music_widget_position");
assert(stored[1].x > 0 && stored[1].x < 1 && stored[1].y > 0 && stored[1].y < 1);
button.props.onClick({ stopPropagation() {} });
assert.strictEqual(activations, 1, "drag does not activate the widget");
console.log("CarLink music widget checks passed");
