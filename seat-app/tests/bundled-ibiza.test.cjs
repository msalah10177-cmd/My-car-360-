const fs = require("fs");
const path = require("path");
const crypto = require("crypto");
const vm = require("vm");
const assert = require("assert");

const source = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/assets/index-seat-v160.js"), "utf8");
const file = fs.readFileSync(path.join(__dirname, "../app/src/main/assets/www/models/ibiza_plates_IBIZA.glb"));
assert.strictEqual(crypto.createHash("sha256").update(file).digest("hex"), "4cf2f7a17a0be0d16bac29aa47f4475fd29bb01cc2b3a1688000700b0e2cd4e0", "the supplied model must remain byte-identical");
assert.strictEqual(file.toString("ascii", 0, 4), "glTF");
const model = JSON.parse(file.toString("utf8", 20, 20 + file.readUInt32LE(12)));
assert.strictEqual(model.meshes.length, 33);
for (const name of ["FL_door", "FR_door", "RL_door", "RR_door", "trunk"]) {
  assert(model.nodes.some(node => node.name === name), `separate ${name} node is retained`);
}

const start = source.indexOf("\t(0, import_react.useEffect)(() => {\n\t\tlet isMounted = true;\n\t\tasync function loadPersistentModel()");
const end = source.indexOf("\n\t(0, import_react.useEffect)", start + 10);
assert(start >= 0 && end > start);
async function load(stored, fetchModel, unmount = false) {
  const state = {};
  let fetches = 0;
  let cleanup;
  const context = {
    import_react: { useEffect: effect => { cleanup = effect(); } },
    getStoredGLBModel: async () => stored,
    fetchPresetGLB: async name => { fetches++; assert.strictEqual(name, "ibiza_plates_IBIZA"); return fetchModel(); },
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
  return { state, fetches };
}
async function main() {
  const presetStart = source.indexOf("async function fetchPresetGLB(");
  const presetEnd = source.indexOf("\n// src/components/SeatEmblem.tsx", presetStart);
  assert(presetStart >= 0 && presetEnd > presetStart);
  let savedPreset;
  const presetContext = {
    CURRENT_MODEL_KEY: "active_model",
    fetch: async url => ({ ok: url === "/models/ibiza_plates_IBIZA.glb", status: 404, arrayBuffer: async () => file.buffer.slice(file.byteOffset, file.byteOffset + file.byteLength) }),
    saveGLBModel: async (...args) => { savedPreset = args; }
  };
  vm.createContext(presetContext);
  vm.runInContext(source.slice(presetStart, presetEnd), presetContext);
  const fetched = await presetContext.fetchPresetGLB("ibiza_plates_IBIZA");
  assert.strictEqual(fetched.size, file.length);
  assert.strictEqual(savedPreset, undefined, "default fetch must not overwrite saved data");
  await presetContext.loadPresetGLB("ibiza_plates_IBIZA");
  assert.strictEqual(savedPreset[0], "ibiza_plates_IBIZA.glb");
  await assert.rejects(() => presetContext.fetchPresetGLB("missing"), /Failed to fetch preset model/);
  const saved = { name: "custom.glb", buffer: "saved", size: 5 };
  const preset = { name: "ibiza_plates_IBIZA.glb", buffer: "ibiza", size: 6 };
  let result = await load(saved, () => { throw Error("must not replace saved car"); });
  assert.deepStrictEqual(result.state, { name: "custom.glb", size: 5, buffer: "saved", type: "custom_glb" });
  assert.strictEqual(result.fetches, 0);
  result = await load(null, () => preset);
  assert.deepStrictEqual(result.state, { name: preset.name, size: 6, buffer: "ibiza", type: "custom_glb" });
  result = await load(null, () => { throw Error("missing preset"); });
  assert.strictEqual(result.state.loading, false);
  assert.strictEqual(result.state.toast[1], "error");
  result = await load(null, () => preset, true);
  assert.deepStrictEqual(result.state, {});
  assert.strictEqual(result.fetches, 0);
  assert(source.includes('onSelectPresetGLB("ibiza_plates_IBIZA")'));
  console.log("Bundled Ibiza checks passed");
}
main().catch(error => { console.error(error); process.exitCode = 1; });
