const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
const start = source.indexOf("function subscribeWallpaperSync(");
const end = source.indexOf("\nfunction App()", start);
assert(start >= 0 && end > start);
const values = new Map();
const listeners = new Map();
const night = { id: "night" }, day = { id: "day" };
const context = {
  DAY_THEME: day,
  WALLPAPER_THEMES: [night, day],
  localStorage: { getItem: key => values.get(key) ?? null },
  window: {
    addEventListener: (name, handler) => listeners.set(name, handler),
    removeEventListener: (name, handler) => { if (listeners.get(name) === handler) listeners.delete(name); }
  },
  console
};
vm.createContext(context);
vm.runInContext(source.slice(start, end), context);
const current = {};
const cleanup = context.subscribeWallpaperSync({
  theme: value => { current.theme = value; },
  day: value => { current.day = value; },
  color: value => { current.color = value; },
  auto: value => { current.auto = value; }
});
values.set("aerodrive_theme_id_v2", "night");
values.set("aerodrive_day_mode_v2", "false");
values.set("aerodrive_custom_color", "#123456");
listeners.get("aerodrive:window-mode")();
assert.deepStrictEqual(current, { theme: night, day: false, color: "#123456", auto: false });
values.set("aerodrive_theme_id_v2", "day");
values.set("aerodrive_day_mode_v2", "true");
values.delete("aerodrive_custom_color");
values.set("aerodrive_auto_day_night_v2", "true");
listeners.get("focus")();
assert.deepStrictEqual(current, { theme: day, day: true, color: "", auto: true });
values.set("aerodrive_theme_id_v2", "night");
listeners.get("storage")({ key: "unrelated" });
assert.strictEqual(current.theme, day);
listeners.get("storage")({ key: "aerodrive_theme_id_v2" });
assert.strictEqual(current.theme, night);
cleanup();
assert.strictEqual(listeners.size, 0);
console.log("Wallpaper synchronization checks passed");
