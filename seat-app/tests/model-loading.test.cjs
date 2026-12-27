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

const start = source.indexOf("\t(0, import_react.useEffect)(() => {\n\t\tlet isMounted = true;\n\t\tasync function loadPersistentModel()");
const end = source.indexOf("\n\t(0, import_react.useEffect)", start + 10);
assert(start >= 0 && end > start);
async function load(stored, unmount = false, migrate = async record => record) {
  const state = {};
  let cleanup;
  const context = {
    import_react: { useEffect: effect => { cleanup = effect(); } },
    getStoredGLBModel: async () => {
      if (stored instanceof Error) throw stored;
      return stored;
    },
    removeSavedSample: migrate,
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
  assert.deepStrictEqual(await load(null), { loading: false });
  assert.deepStrictEqual(await load({ name: "sample.glb", buffer: "saved" }, false, async () => null), { loading: false });
  const kept = await load({ name: "custom.glb", buffer: "saved", size: 5 }, false, async () => { throw new Error("hash unavailable"); });
  assert.strictEqual(kept.name, "custom.glb");
  assert.strictEqual(kept.toast[1], "error");
  const error = await load(new Error("storage failure"));
  assert.strictEqual(error.loading, false);
  assert.strictEqual(error.toast[1], "error");
  assert.deepStrictEqual(await load(null, true), {});
  const helperStart = source.indexOf("async function removeSavedSample(record)");
  const helperEnd = source.indexOf("\n// src/components/SeatEmblem", helperStart);
  assert(helperStart >= 0 && helperEnd > helperStart);
  const hash = Buffer.from("b655fae1883840c6f3a4821726e71cf433fcac44b689d4d49b8b7bb3540a493f", "hex");
  const sample = { name: "GT_Sports_Coupe.glb", buffer: Uint8Array.from([1, 2]).buffer, timestamp: 5 };
  async function migrate(record, current, digest = hash) {
    let deleted = false;
    const tx = {
      objectStore: () => ({
        get: () => {
          const request = { result: current };
          setImmediate(() => { request.onsuccess(); tx.oncomplete(); });
          return request;
        },
        delete: () => { deleted = true; }
      })
    };
    const context = {
      crypto: { subtle: { digest: async () => digest } },
      getDatabase: async () => ({ transaction: () => tx, close() {} }),
      STORE_NAME: "models", CURRENT_MODEL_KEY: "active_model",
      Uint8Array, Array
    };
    vm.createContext(context);
    vm.runInContext(source.slice(helperStart, helperEnd), context);
    return { result: await context.removeSavedSample(record), deleted };
  }
  assert.strictEqual((await migrate(sample, sample)).deleted, true);
  const replacement = { ...sample, buffer: Uint8Array.from([1, 3]).buffer };
  const race = await migrate(sample, replacement);
  assert.strictEqual(race.deleted, false);
  assert.strictEqual(race.result, replacement);
  assert.strictEqual((await migrate(sample, sample, Buffer.alloc(32))).deleted, false);
  assert.strictEqual((await migrate({ ...sample, name: "upload.glb" }, sample)).deleted, false);
  console.log("Model loading checks passed");
})().catch(error => { console.error(error); process.exitCode = 1; });
