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

const spoilerStart = source.indexOf("function addIbizaSpoiler(");
const spoilerEnd = source.indexOf("\nvar WHEEL_NAME_INCLUDE_RE", spoilerStart);
assert(spoilerStart >= 0 && spoilerEnd > spoilerStart);
class Group {
  constructor(name = "") { this.name = name; this.children = []; }
  add(child) { this.children.push(child); }
  getObjectByName(name) {
    if (this.name === name) return this;
    for (const child of this.children) {
      const found = child.getObjectByName(name);
      if (found) return found;
    }
    return null;
  }
  traverse(callback) { callback(this); this.children.forEach(child => child.traverse(callback)); }
  updateMatrixWorld() {}
}
class Mesh extends Group {
  constructor(geometry, material) { super(); this.geometry = geometry; this.material = material; }
}
class BufferGeometry {
  setAttribute(name, attribute) { this[name] = attribute; }
  setIndex(indices) { this.indices = indices; }
  computeVertexNormals() {}
}
const spoilerContext = {
  Group, Mesh, BufferGeometry,
  Float32BufferAttribute: class { constructor(values) { this.values = values; } },
  MeshStandardMaterial: class {},
  Box3: class {
    setFromObject(object) {
      this.min = { x: -.55, y: 1.48, z: -1.67 };
      this.max = { x: .55, y: object.name === "trunk_panel_mesh" ? 1.81 : 1.74, z: -1.24 };
      return this;
    }
    isEmpty() { return false; }
  }
};
vm.createContext(spoilerContext);
vm.runInContext(source.slice(spoilerStart, spoilerEnd), spoilerContext);
const ibiza = new Group();
for (const name of ["trunk_glass", "trunk_panel_mesh", "EXT_CHAPA_ACC_M_IBIZAFR_CHAPA_ACC_0", "INT_FAROS_ACC_M_IBIZAFR_INT_FAROS_ACC_0"]) {
  ibiza.add(new Group(name));
}
const wrapper = new Group();
wrapper.add(ibiza);
assert.strictEqual(spoilerContext.addIbizaSpoiler(ibiza, wrapper), true);
const spoiler = wrapper.getObjectByName("IbizaCustomRearSpoiler");
assert.strictEqual(spoiler.children.length, 1, "the spoiler has no raised supports or endplates");
const bladeVertices = spoiler.getObjectByName("SpoilerBlade").geometry.position.values;
const bladeY = bladeVertices.filter((_, index) => index % 3 === 1);
const bladeX = bladeVertices.filter((_, index) => index % 3 === 0);
assert(Math.max(...bladeY) <= 1.81 + .01 * 1.1, "the blade stays close to the existing roof cap");
assert(Math.max(...bladeX) - Math.min(...bladeX) <= 1.1, "the blade fits within the cap width");
assert.strictEqual(spoilerContext.addIbizaSpoiler(ibiza, wrapper), false);
assert.strictEqual(spoilerContext.addIbizaSpoiler(new Group(), new Group()), false);
ibiza.add(new Group("original_rear_wing"));
assert.strictEqual(spoilerContext.addIbizaSpoiler(ibiza, new Group()), false);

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
