const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
const activity = fs.readFileSync(path.join(__dirname, "../app/src/main/java/com/aerodrive/headunit/MainActivity.kt"), "utf8");
const start = source.indexOf("function ambientWarningMaskFor(");
const end = source.indexOf("\nfunction useGpsSpeed(", start);
assert(start >= 0 && end > start);
const context = {};
vm.createContext(context);
vm.runInContext(source.slice(start, end), context);
const mask = context.ambientWarningMaskFor;
assert.strictEqual(mask({ syuBound: false, fuelRangeLive: true }, true, true, true), 0);
assert.strictEqual(mask({ syuBound: true, fuelRangeLive: true }, true, true, true), 7);
assert.strictEqual(mask({ syuBound: true, fuelRangeLive: false }, false, true, false), 0);
assert.strictEqual(mask({ syuBound: true, fuelRangeLive: true }, false, true, false), 2);
assert.strictEqual(mask({ syuBound: true, fuelRangeLive: true }, true, false, false), 1);
assert.strictEqual(mask({ syuBound: true, fuelRangeLive: true }, false, false, true), 4);
assert.strictEqual(context.displayedGpsSpeed(null, "kmh"), null);
assert.strictEqual(context.displayedGpsSpeed(0.27, "kmh"), 0);
assert.strictEqual(context.displayedGpsSpeed(0.28, "kmh"), 1);
assert.strictEqual(context.displayedGpsSpeed(0.28, "mph"), 1);
assert.strictEqual(context.displayedGpsSpeed(-1, "kmh"), null);
assert(activity.includes('enqueueAmbientCommand("0A01")'), "query status before warning");
assert(activity.includes('enqueueAmbientColor(Color.rgb(255, 96, 0))'), "warning uses orange");
assert(activity.includes("AmbientControllerStatus.modeCommand(status.generation, if (status.generation == 0) 2 else 3)"), "controller performs breathing");
assert(activity.includes("status?.restoreCommands()"), "restore controller state");
assert(activity.includes("saved.matches(status)") && activity.includes("ambientRestoreVerifying") &&
  activity.includes("retryAmbientWarningRestore()") && activity.includes("AMBIENT_WARNING_RESTORE_ATTEMPTS"),
  "restoration is confirmed by controller status and retried a bounded number of times");
assert(activity.includes("sendAmbientPower(power)") && activity.includes("scheduleAmbientRestore()"),
  "saved power state is resent after reconnect and wake");
assert(activity.includes("if (ambientWarningRunning) ambientWarningGate.markHandled()"),
  "a disconnected warning does not restart immediately after restoring");
assert(activity.includes('putBoolean(AMBIENT_BREATHING, false)') &&
  activity.includes("AmbientControllerStatus.modeCommand(generation, 0)") &&
  activity.includes("AmbientControllerStatus.breathingMode(generation)"),
  "color selections switch to static mode and the breathing toggle selects the controller mode");
assert(!activity.includes("zeroSpeed(") && !activity.includes("updateAmbientWarningGps"), "warning is independent of GPS and speed");
assert(!source.includes("updateAmbientWarningGps"), "GPS samples do not stop the warning");
const tick = activity.slice(activity.indexOf("private val ambientWarningTick"), activity.indexOf("private var openAmbientControlsWhenReady"));
assert(tick.includes("!sceneActive") && tick.includes("reverseActive") && tick.includes("!ambientWarningGate.hasAlarm()"), "retain reverse, background and alarm-clear guards");
assert(!tick.includes("9_000L") && !activity.includes("ambientWarningStartedAt"), "do not stop an active warning after a fixed duration");
const eligibility = activity.slice(activity.indexOf("private fun maybeStartAmbientWarning()"), activity.indexOf("private fun startAmbientWarning("));
assert(eligibility.includes("!ambientWarningGate.hasPending()") && eligibility.includes("!sceneActive") && eligibility.includes("reverseActive"), "pending alarms can start without GPS while preserving lifecycle guards");
assert(eligibility.includes("ambientSliderEditing") && eligibility.includes("ambientStatusRevision = ambientEditRevision"),
  "warning snapshots wait for active edits and record their revision");
const statusResponse = activity.slice(activity.indexOf("} else if (status != null && ambientStatusPending)"), activity.indexOf("} else if (status != null && ambientPreviewStatusPending)"));
assert(statusResponse.includes("ambientStatusRevision == ambientEditRevision") &&
  statusResponse.includes("!ambientSliderEditing") &&
  statusResponse.includes("ambientCommandQueue.isEmpty()") && statusResponse.includes("maybeStartAmbientWarning()"),
  "a snapshot made stale by edits or pending writes is retried rather than restoring an old mode");
const warningStart = activity.slice(activity.indexOf("private fun startAmbientWarning("), activity.indexOf("private fun stopAmbientWarning("));
assert(warningStart.includes("status.withColors(") &&
  warningStart.includes("preferences.getInt(AMBIENT_ZONE1_COLOR, status.color1)") &&
  warningStart.includes("preferences.getInt(AMBIENT_ZONE2_COLOR, status.color2)") &&
  warningStart.includes("restoreStatus.serialize()") && !warningStart.includes("AMBIENT_AUTO_BRIGHTNESS"),
  "warning restoration saves the last selected colors independently of automatic brightness");
assert(warningStart.indexOf('enqueueAmbientCommand("0700")') < warningStart.indexOf("enqueueAmbientColor(Color.rgb(255, 96, 0))"));
assert(warningStart.indexOf("enqueueAmbientColor(Color.rgb(255, 96, 0))") < warningStart.indexOf('enqueueAmbientCommand("0701")'));
assert(warningStart.indexOf("if (status.generation == 0) 2 else 3") < warningStart.indexOf('enqueueAmbientCommand("0701")'));
const warningStop = activity.slice(activity.indexOf("private fun stopAmbientWarning("), activity.indexOf("private fun updateAmbientWarningPreview("));
assert(warningStop.includes("if (rearm) ambientWarningGate.rearm()"), "interrupted warnings rearm, completed panel warnings stay handled");
assert(tick.includes("AmbientWarningGate.panelPulseCount()") && tick.includes("stopAmbientWarning(rearm = false)") &&
  tick.includes("!ambientCommandWritePending && ambientCommandQueue.isEmpty()"), "panel pulses complete once and wait for each BLE write");
assert(activity.includes("if (ambientWarningRunning) startAmbientPanelPulse()") &&
  warningStart.includes("ambientPanelPulseIndex = 0"), "opening controls or starting an alarm there uses the limited pulse");
const panelClose = activity.slice(activity.indexOf("private fun closeAmbientControls("), activity.indexOf("private fun updateAmbientDiagnostic("));
assert(panelClose.includes("ambientWarningGate.rearm()") && panelClose.includes("maybeStartAmbientWarning()"),
  "returning home rearms persistent alarms");
console.log("Ambient warning source checks passed");
