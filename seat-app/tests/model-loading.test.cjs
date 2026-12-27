const fs = require("fs");
const path = require("path");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
const sw = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/sw.js"), "utf8");
assert(!source.includes('onSelectPresetGLB("ibiza_plates_IBIZA")'));
assert(!sw.includes("/models/ibiza_plates_IBIZA.glb"));
assert(!fs.existsSync(path.join(__dirname, "../app/src/main/assets/www/models/ibiza_plates_IBIZA.glb")));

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
  assert.deepStrictEqual(await load(null), { loading: false });
  const error = await load(new Error("storage failure"));
  assert.strictEqual(error.loading, false);
  assert.strictEqual(error.toast[1], "error");
  assert.deepStrictEqual(await load(null, true), {});
  console.log("Model loading checks passed");
})().catch(error => { console.error(error); process.exitCode = 1; });
