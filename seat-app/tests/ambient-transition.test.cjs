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
  interior.includes("canvas.drawBitmap(base, if (isSplitArtwork) splitSource else null, bounds, paint)") &&
  interior.includes("canvas.scale(bounds.width() / splitSource.width(), bounds.height() / splitSource.height())") &&
  interior.includes("canvas.translate(-splitSource.left.toFloat(), -splitSource.top.toFloat())"),
  "split preserves the entire artwork and aligns lighting to its source without changing full-screen framing");
assert(interior.includes('assets.open("ambient-split-interior.png")') &&
  interior.includes("Shader.TileMode.MIRROR") &&
  interior.includes("if (dayMode) canvas.drawPath(windshield, windshieldPaint)") &&
  interior.includes('assets.open("ambient-base.png")') &&
  interior.includes("canvas.drawBitmap(mask, null, bounds, paint)") &&
  interior.includes("canvas.drawPath(doorLights, lightPaint)") &&
  activity.includes("preview.setSplitArtwork(full == false)") &&
  activity.includes("val bounds = preview.lightingBounds()"),
  "split artwork and its lighting are independent of full-screen artwork and zone selectors follow the image");
assert(interior.includes("canvas.clipPath(neutralLightArea)") &&
  interior.includes("setSaturation(0f)") &&
  interior.includes("if (zone == 0)") &&
  interior.includes("drawReflection(canvas, 514f, 792f, 65f, 72f)") &&
  !interior.includes("floorLights"),
  "split artwork neutralizes baked red strips and renders dashboard and floor/console lighting by zone");
assert(interior.includes("reflectionPaint.shader = if (zone == 0) doorReflection else floorReflection") &&
  interior.includes("intArrayOf(Color.WHITE, 0xC0FFFFFF.toInt(), Color.TRANSPARENT)") &&
  interior.includes("paint.alpha = (paint.alpha * (if (zone == 1) .65f else .35f)).toInt()") &&
  interior.includes("intensities[zone] * breathingFactor") &&
  (interior.match(/AmbientPreviewLayout\.lightingIntensity\(intensity, zone == 1\)/g) || []).length === 2 &&
  interior.includes("bounds.left + bounds.width() * .35f") &&
  interior.includes("bounds.left + bounds.width() * .65f"),
  "floor reflections are brighter in both layouts and still follow zone intensity");
assert(interior.includes("canvas.clipOutRect(bounds.left, pocketTop, floor.left, pocketBottom)") &&
  interior.includes("canvas.clipOutRect(floor.right, pocketTop, bounds.right, pocketBottom)") &&
  interior.includes("canvas.clipOutRect(floor)") && interior.includes("else canvas.clipRect(floor)"),
  "full-screen door-pocket glows are excluded without hiding the footwell lights");
assert(interior.includes("canvas.clipPath(neutralFullLightArea)") &&
  interior.includes("canvas.clipPath(neutralSplitLightArea)") &&
  interior.includes("paint.colorFilter = neutralPaint.colorFilter") &&
  interior.indexOf("canvas.clipPath(neutralFullLightArea)") < interior.indexOf("for (zone in 0..1)", interior.indexOf("override fun onDraw")) &&
  interior.indexOf("canvas.clipPath(neutralSplitLightArea)") < interior.indexOf("for (zone in 0..1)", interior.indexOf("canvas.clipPath(neutralSplitLightArea)")),
  "baked strip colors are neutralized before live lighting in both layouts and mirrored margins");
const splitImage = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/ambient-split-interior.png"));
assert.strictEqual(splitImage.readUInt32BE(16), 1024);
assert.strictEqual(splitImage.readUInt32BE(20), 1536);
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
assert(layoutHandler.includes("preview.setSplitArtwork(full == false)") && layoutHandler.includes("ambientEditRevision++") &&
  !layoutHandler.includes("syncPreviewFromPreferences()") && !layoutHandler.includes("brightness.progress ="),
  "resizing preserves in-progress edits and invalidates older controller responses");
assert(activity.includes("powerToggle.setOnCheckedChangeListener") && activity.includes("sendAmbientPower(checked)"), "power is a single toggle");
assert(activity.includes('enqueueAmbientCommand("0A01")') && activity.includes("ambientPreviewStatusRevision == ambientEditRevision"), "controller preview refresh rejects responses after local edits");
assert(activity.includes("SystemClock.elapsedRealtime() - it >= 5000L") &&
  activity.includes("!ambientCommandWritePending && ambientCommandQueue.isEmpty()") &&
  activity.includes("!ambientSliderEditing && ambientPreviewStatusRevision == ambientEditRevision") &&
  activity.includes("syncColorSlider()") && activity.includes("brightness.progress = levels[selectedZone]"),
  "controls follow saved settings and recent commands are protected from stale status");
assert(activity.includes("ambientPreviewStatusPending || ambientWarningRunning"), "warning snapshots wait for preview status requests");
assert(activity.includes('contentDescription = "Close ambient controls"') && activity.includes("R.drawable.ambient_car"), "car icon closes the ambient screen");
assert(interior.includes('assets.open("ambient-base-day.png")'), "daytime artwork is included");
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
