const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
const sw = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/sw.js"), "utf8");
for (const name of ["ibiza_plates_IBIZA", "gt_sports_coupe", "formula_concept"]) {
  assert(!sw.includes(`/models/${name}.glb`));
  assert(!fs.existsSync(path.join(__dirname, `../app/src/main/assets/www/models/${name}.glb`)));
}
assert(!source.includes("handleSelectPresetGLB"));
assert(!source.includes("Cyber Coupe"));
assert(!source.includes("Formula Racer"));
assert(!source.includes("removeSavedSample"));

assert(!source.includes("addIbizaSpoiler") && !source.includes("IbizaCustomRearSpoiler"),
  "uploaded models do not receive the extra Ibiza spoiler");

const start = source.indexOf("\t(0, import_react.useEffect)(() => {\n\t\tlet isMounted = true;\n\t\tasync function loadPersistentModel()");
const end = source.indexOf("\n\t(0, import_react.useEffect)", start + 10);
assert(start >= 0 && end > start);
async function load(stored, unmount = false) {
  const state = {};
  let cleanup;
  const context = {
    import_react: { useEffect: effect => { cleanup = effect(); } },
    getStoredGLBModel: async () => {
      if (stored instanceof Error) throw stored;
      return stored;
    },
    setStoredModelName: value => { state.name = value; },
    setStoredModelSize: value => { state.size = value; },
    setCustomGlbBuffer: value => { state.buffer = value; },
    setActiveModelType: value => { state.type = value; },
    setLoading: value => { state.loading = value; },
    showToast: (...args) => { state.toast = args; },
    console: { error() {} }
  };
  vm.createContext(context);
  vm.runInContext(source.slice(start, end), context);
  if (unmount) cleanup();
  await new Promise(resolve => setImmediate(resolve));
  return state;
}
(async () => {
  assert.deepStrictEqual(await load({ name: "custom.glb", buffer: "saved", size: 5 }), { name: "custom.glb", size: 5, buffer: "saved", type: "custom_glb" });
  assert.deepStrictEqual(await load({ name: "ibiza_plates_IBIZA.glb", buffer: "saved", size: 5 }), { name: "ibiza_plates_IBIZA.glb", size: 5, buffer: "saved", type: "custom_glb" });
  assert.deepStrictEqual(await load(null), { loading: false });
  const error = await load(new Error("storage failure"));
  assert.strictEqual(error.loading, false);
  assert.strictEqual(error.toast[1], "error");
  assert.deepStrictEqual(await load(null, true), {});
  const helperStart = source.indexOf("async function saveGLBModel(");
  const helperEnd = source.indexOf("\n/**", helperStart);
  assert(helperStart >= 0 && helperEnd > helperStart);
  let tx, record, closed;
  const context = {
    getDatabase: async () => ({
      transaction: () => {
        closed = false;
        tx = { objectStore: () => ({ put: value => { record = value; } }) };
        return tx;
      },
      close: () => { closed = true; }
    }),
    STORE_NAME: "models", CURRENT_MODEL_KEY: "active_model"
  };
  vm.createContext(context);
  vm.runInContext(source.slice(helperStart, helperEnd), context);
  let finished = false;
  const save = context.saveGLBModel("ibiza_plates_IBIZA.glb", "saved", 5).then(() => { finished = true; });
  await new Promise(resolve => setImmediate(resolve));
  assert.strictEqual(finished, false);
  tx.oncomplete();
  await save;
  assert.strictEqual(closed, true);
  assert.strictEqual(record.name, "ibiza_plates_IBIZA.glb");
  assert.strictEqual(record.buffer, "saved");
  assert.strictEqual((await load(record)).buffer, "saved");
  const failed = context.saveGLBModel("failed.glb", "data", 4);
  await new Promise(resolve => setImmediate(resolve));
  tx.error = new Error("quota exceeded");
  tx.onabort();
  await assert.rejects(failed, /quota exceeded/);
  console.log("Model loading checks passed");
})().catch(error => { console.error(error); process.exitCode = 1; });
