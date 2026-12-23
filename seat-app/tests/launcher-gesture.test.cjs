const fs = require("fs");
const path = require("path");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
const manifest = fs.readFileSync(path.join(__dirname, "../app/src/main/AndroidManifest.xml"), "utf8");
const activity = fs.readFileSync(path.join(__dirname, "../app/src/main/java/com/aerodrive/headunit/MainActivity.kt"), "utf8");
assert(!source.includes("installModelDoubleTap") && !source.includes("onModelDoubleTap"), "double-tapping the model must not trigger Home");
assert(manifest.includes("android.intent.category.HOME") && manifest.includes("android.intent.category.DEFAULT"));
assert(manifest.includes("com.aibox.launcher") && activity.includes("packageManager.getLaunchIntentForPackage(target)"));
assert(activity.includes("showCarPlayAppPicker()") && activity.includes('.putString("carplay_shortcut_package", packageName)'));
assert(source.includes("onReturnHome: handleCarPlayShortcut"), "CarPlay shortcut remains available");
console.log("Launcher checks passed");
