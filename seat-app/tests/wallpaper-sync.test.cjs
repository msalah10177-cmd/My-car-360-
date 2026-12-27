const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
const mapperStart = source.indexOf("function getAmbientWallpaperTheme(");
const mapperEnd = source.indexOf("\nfunction useDismissedAnimation(", mapperStart);
assert(mapperStart >= 0 && mapperEnd > mapperStart);
const mapper = vm.createContext({});
vm.runInContext(source.slice(mapperStart, mapperEnd), mapper);
for (const color of ["#FF6000", "#FFA500", "#FFFF00"]) {
  for (const [hour, day] of [[6, false], [7, true], [16, true], [17, false]]) {
    const result = mapper.getAmbientWallpaperTheme(color, hour);
    assert.strictEqual(result.id, day ? "ios27_hero_light" : "ios27_brown_dark", `${color} uses the golden day or bronze night wallpaper at ${hour}:00`);
    assert.strictEqual(result.day, day, "wallpaper choice does not change day/night mode");
  }
}
assert.strictEqual(mapper.getAmbientWallpaperTheme("#FF0000", 22).id, "ios27_red_dark");
assert.strictEqual(mapper.getAmbientWallpaperTheme("#00FF00", 12).id, "ios27_green_light");
assert.strictEqual(mapper.getAmbientWallpaperTheme("#0000FF", 22).id, "ios27_blue_dark");
assert.strictEqual(mapper.getAmbientWallpaperTheme("#ffffff", 22).id, "ios27_grey_dark");
assert.strictEqual(mapper.getAmbientWallpaperTheme("orange", 12), null);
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
