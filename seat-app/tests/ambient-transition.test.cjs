const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
const activity = fs.readFileSync(path.join(__dirname, "../app/src/main/java/com/aerodrive/headunit/MainActivity.kt"), "utf8");
const interior = fs.readFileSync(path.join(__dirname, "../app/src/main/java/com/aerodrive/headunit/AmbientInteriorView.kt"), "utf8");
assert(interior.includes("AmbientPreviewLayout.bounds(width, height, splitSource.width(), splitSource.height(), false)") &&
  interior.includes("AmbientPreviewLayout.bounds(width, height, nightBase.width, nightBase.height, true)") &&
  interior.includes("Rect(0, 0, splitBase.width, splitBase.height)") &&
  interior.includes("if (dayMode) splitDayBase else splitBase") &&
  interior.includes("else if (dayMode) dayBase else nightBase") &&
  interior.includes("canvas.drawBitmap(base, null, bounds, paint)") &&
  interior.includes("canvas.scale(bounds.width() / base.width, bounds.height() / base.height)"),
  "split uses the portrait artwork and full screen restores the wide day and night artwork");
assert(interior.includes('assets.open("ambient-split-interior.png")') &&
  interior.includes('assets.open("ambient-base.png")') &&
  interior.includes('assets.open("ambient-base-day.png")') &&
  interior.includes('assets.open("ambient-split-interior-day.png")') &&
  interior.includes("Shader.TileMode.MIRROR") &&
  !interior.includes("canvas.drawPath(windshield, windshieldPaint)") &&
  interior.includes("drawStrip(canvas, if (isSplitArtwork) doorLights else fullLights, color, visibleIntensity)") &&
  activity.includes("preview.setSplitArtwork(!full)") &&
  activity.includes("val bounds = preview.lightingBounds()"),
  "both layouts share lighting controls, and zone selectors follow the image");
assert(interior.includes("moveTo(188f, 464f); lineTo(280f, 464f)") &&
  interior.includes("moveTo(323f, 306f); lineTo(390f, 306f)") &&
  interior.includes("canvas.clipOutPath(if (isSplitArtwork) splitSteeringWheel else fullSteeringWheel)") &&
  interior.includes("canvas.clipOutPath(fullFootwellForeground)") &&
  interior.includes("canvas.clipPath(fullConsoleRecess)") &&
  interior.includes("canvas.clipOutPath(fullGearKnob)") &&
  interior.includes("drawReflection(canvas, 857f, 545f, 75f, 40f)"),
  "each left dashboard strip sits below its vent and full-screen glow avoids foreground objects");
assert(interior.includes("canvas.clipPath(if (isSplitArtwork) splitWheelGap else fullWheelGap)") &&
  interior.includes("drawStrip(canvas, if (isSplitArtwork) splitWheelGapLight else fullWheelGapLight, color, visibleIntensity,") &&
  interior.includes("if (isSplitArtwork) .4f else 1f"),
  "both wheel-gap extensions use the same zone color and intensity and stay clipped to the opening");
const splitDash = interior.match(/moveTo\(188f, (\d+)f\); lineTo\(280f, (\d+)f\)/);
const splitGap = interior.match(/splitWheelGapLight = Path\(\)\.apply \{ moveTo\(303f, (\d+)f\); lineTo\(306f, (\d+)f\) \}/);
assert(splitDash && splitGap && splitDash[1] === splitDash[2] &&
  splitDash[1] === splitGap[1] && splitGap[1] === splitGap[2],
  "split dashboard and visible wheel-gap light stay on the same horizontal line");
assert(interior.includes("setSaturation(0f)") &&
  interior.includes("if (zone == 0)") &&
  interior.includes("canvas.clipOutPath(splitSteeringWheel)") &&
  interior.includes("canvas.clipOutPath(splitGearKnob)") &&
  !interior.includes("floorLights"),
  "floor/console glow stays off the wheel and gear");
assert(interior.includes("reflectionPaint.shader = floorReflection") &&
  interior.includes("intArrayOf(Color.WHITE, 0xC0FFFFFF.toInt(), Color.TRANSPARENT)") &&
  interior.includes("intensities[zone] * breathingFactor") &&
  interior.includes("AmbientPreviewLayout.lightingIntensity(intensity, zone == 1)"),
  "floor reflections follow zone intensity");
assert(interior.includes("addOval(RectF(370f, 195f, 730f, 550f), Path.Direction.CW)") &&
  interior.includes("drawFootwellWash(canvas, 550f, 545f, 300f, 110f)") &&
  interior.includes("drawFootwellWash(canvas, 1130f, 545f, 330f, 110f)") &&
  interior.includes("intArrayOf(0x65FFFFFF, 0x4AFFFFFF, 0x18FFFFFF, Color.TRANSPARENT)"),
  "full-screen floor wash reaches across both footwells while protecting the steering wheel");
assert(!interior.includes("moveTo(308f, 311f); lineTo(323f, 311f)"),
  "the left vent uses one continuous strip rather than a second shorter line");
assert(!interior.includes("canvas.clipPath(neutralSplitLightArea)") &&
  !interior.includes("canvas.clipPath(neutralFullLightArea)") &&
  interior.includes("paint.colorFilter = neutralPaint.colorFilter"),
  "artwork retains its dashboard colors while mirrored margins remain neutral");
assert(interior.includes("moveTo(0f, 450f); cubicTo(90f, 420f, 180f, 386f, 267f, 360f)") &&
  interior.includes("moveTo(1402f, 360f); cubicTo(1492f, 386f, 1582f, 420f, 1672f, 450f)"),
  "full-screen door lights follow the existing trim rather than a parallel line");
for (const name of ["ambient-split-interior.png", "ambient-split-interior-day.png"]) {
  const image = fs.readFileSync(path.join(__dirname, "../app/src/main/assets", name));
  assert.strictEqual(image.readUInt32BE(16), 1024);
  assert.strictEqual(image.readUInt32BE(20), 1536);
}
for (const [name, width] of [["ambient-base.png", 1672], ["ambient-base-day.png", 1671]]) {
  const image = fs.readFileSync(path.join(__dirname, "../app/src/main/assets", name));
  assert.strictEqual(image.readUInt32BE(16), width);
  assert.strictEqual(image.readUInt32BE(20), 941);
}
assert(activity.includes("colorTrack.setSize(0, dp(if (isFull) 12 else 6))") &&
  activity.includes("this.height = dp(if (isFull) 36 else 24)"),
  "only full screen enlarges the hue slider");
assert(activity.includes("Gravity.BOTTOM or Gravity.START") && !activity.includes("visibility = View.GONE"), "settings remain visible at bottom left");
assert(activity.includes("background = glassBackground(4)") && activity.includes("colorPresets.chunked(7)"), "bottom bar groups swatches into compact rows");
assert(activity.includes("listOf(powerToggle, autoBrightness, matchSwitch, wallpaperSync, warningSwitch, breathingSwitch).forEach") &&
  activity.includes("controls.addView(actionsColumn"), "toggles use a full-width horizontal row");
assert(activity.includes('Triple(1, .40f, .62f), Triple(1, .60f, .62f)') &&
  activity.includes("selectZone(zonePositions[index].first)") &&
  activity.includes("root.height - panelBottom - panelHeight - dp(40)"), "zone selectors remain above the raised bar and both floor selectors control zone 2");
assert(activity.includes("AmbientPreviewLayout.bottomInset(height, dp(8), dp(56))") &&
  activity.includes("AmbientPreviewLayout.panelHeight(height - panelBottom + dp(8), dp(8), dp(if (isFull) 200 else 160))") &&
  activity.includes("AmbientPreviewLayout.contentScale(panelHeight, contentHeight)") &&
  activity.includes("this.height = contentHeight") &&
  activity.includes("controls.scaleX = scale") && activity.includes("controls.scaleY = scale") &&
  activity.includes("this.width = panelWidth") &&
  activity.includes("this.height = panelHeight") &&
  !activity.includes("ScrollView(this)") &&
  !activity.includes("zoneChoiceButtons") && !activity.includes('text = "Change controller"'),
  "raised bottom bar scales its controls to fit without scrolling");
assert(activity.includes("syncPreviewFromPreferences()") &&
  activity.includes("ambientPreviewStatusRevision == ambientEditRevision") &&
  activity.includes("preferences.registerOnSharedPreferenceChangeListener(brightnessPreferenceListener)"),
  "shared preferences synchronize saved lighting and reject older status responses");
const layoutStart = activity.indexOf("root.addOnLayoutChangeListener {");
const layoutEnd = activity.indexOf("\n        ambientPanel = root", layoutStart);
assert(layoutStart >= 0 && layoutEnd > layoutStart);
const layoutHandler = activity.slice(layoutStart, layoutEnd);
assert(layoutHandler.includes("preview.setSplitArtwork(!full)") && layoutHandler.includes("ambientEditRevision++") &&
  !layoutHandler.includes("syncPreviewFromPreferences()") && !layoutHandler.includes("brightness.progress ="),
  "resizing preserves in-progress edits and invalidates older controller responses");
const windowMode = activity.slice(activity.indexOf("private fun dispatchWindowMode()"), activity.indexOf("override fun onDestroy()"));
assert(windowMode.includes("if (full != null) ambientPreview?.setSplitArtwork(!full)") &&
  windowMode.indexOf("ambientPreview?.setSplitArtwork(!full)") < windowMode.indexOf("if (!isWebReady) return"),
  "window-mode updates synchronize the ambient artwork even when the WebView is not ready");
assert(activity.includes("powerToggle.setOnCheckedChangeListener") && activity.includes("sendAmbientPower(checked)"), "power is a single toggle");
assert(activity.includes('enqueueAmbientCommand("0A01")') && activity.includes("ambientPreviewStatusRevision == ambientEditRevision"), "controller preview refresh rejects responses after local edits");
assert(activity.includes("SystemClock.elapsedRealtime() - it >= 5000L") &&
  activity.includes("!ambientCommandWritePending && ambientCommandQueue.isEmpty()") &&
  activity.includes("!ambientSliderEditing && ambientPreviewStatusRevision == ambientEditRevision") &&
  activity.includes("syncColorSlider()") && activity.includes("brightness.progress = levels[selectedZone]"),
  "controls follow saved settings and recent commands are protected from stale status");
assert(activity.includes("ambientPreviewStatusPending || ambientSliderEditing || ambientWarningRunning"), "warning snapshots wait for preview status requests and active edits");
assert(activity.includes('contentDescription = "Close ambient controls"') && activity.includes("R.drawable.ambient_car"), "car icon closes the ambient screen");
assert(source.includes("updateAmbientDayMode?.(isDayMode)"), "full-screen ambient preview follows the actual day/night theme");
assert(interior.includes("Color.rgb(255, 96, 0)") && activity.includes("updateAmbientWarningPreview(255)"), "warning preview shows orange");
assert(activity.includes("updateAmbientWarningPreview(null)"), "warning overlay is cleared");
assert(interior.includes("ValueAnimator.ofInt(0, peak)") && interior.includes("repeatMode = ValueAnimator.REVERSE") &&
  interior.includes("warningAnimator?.cancel()"), "warning preview breathes and stops cleanly");
const start = source.indexOf("\t\tconst previousScene = sceneSnapshotRef.current;");
const end = source.indexOf('\n\t\twindow.addEventListener("aerodrive:ambient-transition"', start);
assert(start >= 0 && end > start);

class Vector {
  constructor(x, y, z) { this.x = x; this.y = y; this.z = z; }
  clone() { return new Vector(this.x, this.y, this.z); }
  copy(v) { this.x = v.x; this.y = v.y; this.z = v.z; return this; }
  sub(v) { this.x -= v.x; this.y -= v.y; this.z -= v.z; return this; }
  addScaledVector(v, s) { this.x += v.x * s; this.y += v.y * s; this.z += v.z * s; return this; }
  distanceTo(v) { return Math.hypot(this.x - v.x, this.y - v.y, this.z - v.z); }
}

const context = {
  sceneSnapshotRef: { current: null },
  window: {},
  camera: { position: new Vector(0, 0, 10) },
  controls: { target: new Vector(0, 0, 0), minDistance: 2.6 },
  isWelcomeIntroRef: { current: false },
  currentModelGroupRef: { current: { position: { x: 0 }, rotation: { y: 0.4 } } },
  shadowDiscRef: { current: null },
  targetCameraPosRef: { current: new Vector(0, 0, 0) },
  targetLookAtRef: { current: new Vector(0, 0, 0) },
  targetModelRotationYRef: { current: 0 },
  targetModelPosXRef: { current: 0 },
  isTransitioningRef: { current: false },
  startRenderLoop() { context.wakes++; },
  wakes: 0
};
vm.createContext(context);
vm.runInContext(source.slice(start, end) + "\nthis.transition = handleAmbientTransition;", context);
context.transition({ detail: { enter: true } });
assert.strictEqual(context.targetCameraPosRef.current.z, 3.2);
assert.strictEqual(context.targetModelRotationYRef.current, 0.4);
assert.strictEqual(context.isTransitioningRef.current, true);
context.transition({ detail: { enter: true } });
assert.strictEqual(context.wakes, 1);
context.camera.position.z = 4;
context.transition({ detail: { enter: false } });
assert.strictEqual(context.targetCameraPosRef.current.z, 10);
assert.strictEqual(context.wakes, 2);
context.transition({ detail: { enter: false } });
assert.strictEqual(context.wakes, 2);
console.log("Ambient transition checks passed");
