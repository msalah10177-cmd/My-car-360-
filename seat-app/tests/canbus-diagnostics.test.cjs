const fs = require("fs");
const path = require("path");
const assert = require("assert");
const read = file => fs.readFileSync(path.join(__dirname, "..", file), "utf8");
const source = read("app/src/main/assets/www/assets/index-seat-v160.js");
const activity = read("app/src/main/java/com/aerodrive/headunit/MainActivity.kt");
const manager = read("app/src/main/java/com/aerodrive/headunit/FytCanbusManager.kt");
const diagnostic = read("app/src/main/java/com/aerodrive/headunit/FytCanbusDiagnostics.kt");

const headunitStart = source.indexOf('activeTab === "settings" &&');
const diagnosticButton = source.slice(headunitStart, source.indexOf('children: "Digital Speedometer"', headunitStart));
assert(diagnosticButton.includes('children: "CANBus diagnostics — capture and save report"') &&
  diagnosticButton.includes("window.AeroDriveNative.openCanbusDiagnostics()") &&
  !diagnosticButton.includes("vehicleService &&"), "diagnostics remain visible at the top of Headunit settings");
assert(activity.includes('ActivityResultContracts.CreateDocument("text/plain")') &&
  activity.includes('canbusReportLauncher.launch("SEAT-CANBus-diagnostic.txt")') &&
  activity.includes("contentResolver.openOutputStream(uri)"), "the report can be saved through the Android picker");
for (const label of ["Left indicator", "Right indicator", "Hazards", "RPM", "Temperature"]) assert(activity.includes(`"${label}"`));
assert(diagnostic.includes("(0..255).toList() + (1000..1100).toList()") &&
  diagnostic.includes("module.register(callback, code, 1)") &&
  diagnostic.includes("module.unregister(callback, code)") &&
  !diagnostic.includes(".cmd("), "diagnostics use temporary read-only subscriptions");
assert(diagnostic.includes("180_000L") && manager.includes("override fun onServiceDisconnected") &&
  /override fun onStop\(\) \{[\s\S]*?canbusManager\.stopDiagnostics\(\)/.test(activity), "capture ends on timeout, disconnect or background");
console.log("CANBus diagnostics integration checks passed");
