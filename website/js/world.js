// Cherry Grove valley: procedural pixel textures, voxel terrain with ambient occlusion,
// cherry trees, a lake, flowers and falling petals. Everything is generated, no game assets.
import * as THREE from 'three';
import { mergeGeometries } from 'three/addons/utils/BufferGeometryUtils.js';
import { buildAtlas, canopyMaterials, TILES } from './foliage.js?v=9053ec3';

export function rng(seed) {
  return function () {
    seed |= 0; seed = seed + 0x6D2B79F5 | 0;
    let t = Math.imul(seed ^ seed >>> 15, 1 | seed);
    t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t;
    return ((t ^ t >>> 14) >>> 0) / 4294967296;
  };
}
const hex = n => '#' + n.toString(16).padStart(6, '0');
const pick = (r, a) => a[Math.floor(r() * a.length)];
const smooth = (a, b, x) => { const t = Math.min(1, Math.max(0, (x - a) / (b - a))); return t * t * (3 - 2 * t); };

const GRASS = [0x5c9a3c, 0x68a845, 0x74b452, 0x548f36, 0x6fae4c, 0x63a241];
const DIRT = [0x79553a, 0x86603f, 0x6a4a31, 0x916a46, 0x7f5a3c];
const STONE = [0x7d7d7d, 0x8a8a8a, 0x6f6f6f, 0x959595, 0x787878];
const SAND = [0xe2d4a2, 0xd9c993, 0xeadcae, 0xd2c28a];
const BARK = [0x4b302b, 0x3d2622, 0x5a3b33, 0x442a25];
const PINK = [0xf6b8d0, 0xf0a2c0, 0xfacfe0, 0xe88cb2, 0xf4c2d6, 0xfbd9e6];

function paint(seed, fn) {
  const c = document.createElement('canvas'); c.width = c.height = 16;
  const ctx = c.getContext('2d'); const r = rng(seed);
  const px = (x, y, col) => { if (col == null) return; ctx.fillStyle = typeof col === 'string' ? col : hex(col); ctx.fillRect(x, y, 1, 1); };
  fn(px, r); return c;
}
const each = f => { for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) f(x, y); };

const T = {
  grass_top: paint(1, (px, r) => each((x, y) => px(x, y, pick(r, GRASS)))),
  grass_petals: paint(2, (px, r) => each((x, y) => px(x, y, r() < 0.24 ? pick(r, PINK) : pick(r, GRASS)))),
  grass_side: paint(3, (px, r) => { for (let x = 0; x < 16; x++) { const g = 3 + (r() < 0.45 ? 1 : 0) + (r() < 0.15 ? 1 : 0); for (let y = 0; y < 16; y++) px(x, y, y < g ? pick(r, GRASS) : pick(r, DIRT)); } }),
  dirt: paint(4, (px, r) => each((x, y) => px(x, y, pick(r, DIRT)))),
  stone: paint(5, (px, r) => each((x, y) => px(x, y, pick(r, STONE)))),
  sand: paint(6, (px, r) => each((x, y) => px(x, y, pick(r, SAND)))),
  log_side: paint(7, (px, r) => { for (let x = 0; x < 16; x++) { const b = pick(r, BARK); for (let y = 0; y < 16; y++) px(x, y, r() < 0.25 ? pick(r, BARK) : b); } }),
  log_top: paint(8, (px, r) => each((x, y) => { const d = Math.max(Math.abs(x - 7.5), Math.abs(y - 7.5)); px(x, y, d > 6.5 ? pick(r, BARK) : (Math.floor(d) % 2 ? 0xb98a6e : 0xa77a5f)); })),
  leaves: paint(9, (px, r) => each((x, y) => { if (r() < 0.2) return; px(x, y, pick(r, PINK)); })),
};
const ORDER = Object.keys(T);

function atlas() {
  const C = 32, cols = 8, rows = 2;
  const cv = document.createElement('canvas'); cv.width = C * cols; cv.height = C * rows;
  const ctx = cv.getContext('2d'); ctx.imageSmoothingEnabled = false;
  ORDER.forEach((k, i) => {
    const cx = (i % cols) * C, cy = Math.floor(i / cols) * C;
    ctx.save(); ctx.beginPath(); ctx.rect(cx, cy, C, C); ctx.clip();
    for (let dy = -1; dy <= 1; dy++) for (let dx = -1; dx <= 1; dx++) ctx.drawImage(T[k], cx + 8 + dx * 16, cy + 8 + dy * 16);
    ctx.restore();
  });
  const tex = new THREE.CanvasTexture(cv);
  tex.magFilter = THREE.NearestFilter; tex.minFilter = THREE.NearestMipmapLinearFilter;
  tex.colorSpace = THREE.SRGBColorSpace; tex.anisotropy = 8;
  const uv = {};
  ORDER.forEach((k, i) => {
    const cx = (i % cols) * C + 8, cy = Math.floor(i / cols) * C + 8;
    uv[k] = [cx / cv.width, (cx + 16) / cv.width, 1 - (cy + 16) / cv.height, 1 - cy / cv.height];
  });
  return { tex, uv };
}

function plantTexture(seed, kind) {
  const c = paint(seed, (px, r) => {
    if (kind === 'grass') {
      for (let i = 0; i < 9; i++) { const x = 1 + Math.floor(r() * 14), h = 5 + Math.floor(r() * 10); for (let y = 15; y > 15 - h; y--) px(x + (y < 8 && r() < 0.3 ? 1 : 0), y, pick(r, GRASS)); }
    } else {
      for (let y = 6; y < 16; y++) px(7 + (y > 12 ? 1 : 0), y, 0x4f8a33);
      px(6, 11, 0x5c9a3c); px(5, 10, 0x5c9a3c); px(9, 12, 0x5c9a3c); px(10, 11, 0x5c9a3c);
      if (kind === 'tulip') { for (let y = 2; y < 6; y++) for (let x = 6; x < 10; x++) px(x, y, y === 2 && (x === 7 || x === 8) ? null : pick(r, [0xf07aa8, 0xf48cb5, 0xe6699a])); }
      else { const P = [[7, 2], [8, 2], [6, 3], [9, 3], [6, 4], [9, 4], [7, 5], [8, 5], [5, 3], [10, 4]]; P.forEach(([x, y]) => px(x, y, 0xfafafa)); px(7, 3, 0xf3c13a); px(8, 3, 0xf3c13a); px(7, 4, 0xe8a92b); px(8, 4, 0xf3c13a); }
    }
  });
  const t = new THREE.CanvasTexture(c); t.magFilter = THREE.NearestFilter; t.minFilter = THREE.NearestMipmapLinearFilter; t.colorSpace = THREE.SRGBColorSpace;
  return t;
}

const AIR = 0, GRASS_B = 1, PETAL_B = 2, DIRT_B = 3, STONE_B = 4, SAND_B = 5, LOG_B = 6, LEAF_B = 7, LOGX_B = 8;
function tileFor(b, f) {
  switch (b) {
    case GRASS_B: return f === 2 ? 'grass_top' : f === 3 ? 'dirt' : 'grass_side';
    case PETAL_B: return f === 2 ? 'grass_petals' : f === 3 ? 'dirt' : 'grass_side';
    case DIRT_B: return 'dirt';
    case STONE_B: return 'stone';
    case SAND_B: return 'sand';
    case LOG_B: return f === 2 || f === 3 ? 'log_top' : 'log_side';
    case LOGX_B: return f === 0 || f === 1 ? 'log_top' : 'log_side';
    default: return 'leaves';
  }
}
const FACES = [
  { n: [1, 0, 0], c: [[1, 0, 1], [1, 0, 0], [1, 1, 0], [1, 1, 1]] },
  { n: [-1, 0, 0], c: [[0, 0, 0], [0, 0, 1], [0, 1, 1], [0, 1, 0]] },
  { n: [0, 1, 0], c: [[0, 1, 1], [1, 1, 1], [1, 1, 0], [0, 1, 0]] },
  { n: [0, -1, 0], c: [[0, 0, 0], [1, 0, 0], [1, 0, 1], [0, 0, 1]] },
  { n: [0, 0, 1], c: [[0, 0, 1], [1, 0, 1], [1, 1, 1], [0, 1, 1]] },
  { n: [0, 0, -1], c: [[1, 0, 0], [0, 0, 0], [0, 1, 0], [1, 1, 0]] },
];
const AO = [0.5, 0.68, 0.84, 1];

export const N = 128, H = 64, H0 = 16, WATER = 14;

export function buildWorld(opts = {}) {
  const r = rng(8675309);
  const c = N / 2;
  const vox = new Uint8Array(N * N * H);
  const idx = (x, y, z) => (y * N + z) * N + x;
  const get = (x, y, z) => (x < 0 || z < 0 || x >= N || z >= N || y >= H) ? AIR : y < 0 ? STONE_B : vox[idx(x, y, z)];
  const set = (x, y, z, b) => { if (x >= 0 && z >= 0 && x < N && z < N && y >= 0 && y < H) vox[idx(x, y, z)] = b; };
  const opaque = b => b !== AIR && b !== LEAF_B;

  // value noise
  const P = new Float32Array(256 * 256); for (let i = 0; i < P.length; i++) P[i] = r();
  const g = (a, b) => P[((a & 255) << 8) | (b & 255)];
  const noise = (x, y) => { const xi = Math.floor(x), yi = Math.floor(y), u = smooth(0, 1, x - xi), v = smooth(0, 1, y - yi); const a = g(xi, yi) + (g(xi + 1, yi) - g(xi, yi)) * u, b = g(xi, yi + 1) + (g(xi + 1, yi + 1) - g(xi, yi + 1)) * u; return a + (b - a) * v; };
  const fbm = (x, y) => (noise(x, y) * 0.5 + noise(x * 2.1, y * 2.1) * 0.25 + noise(x * 4.3, y * 4.3) * 0.125 + noise(x * 8.7, y * 8.7) * 0.0625) / 0.9375;

  const LX = c + 17, LZ = c - 19;
  const lakeDist = (x, z) => Math.hypot(x - LX, (z - LZ) * 1.25);
  const height = new Int16Array(N * N);
  for (let z = 0; z < N; z++) for (let x = 0; x < N; x++) {
    const d = Math.hypot(x - c, z - c);
    let h = 17 + (fbm(x / 22 + 3, z / 22 + 7) - 0.5) * 12 + Math.pow(d / c, 2) * 18;
    const fl = smooth(8, 15, d); h = H0 * (1 - fl) + h * fl;
    const rl = lakeDist(x, z);
    if (rl < 14) { const k = smooth(14, 6, rl); h = h * (1 - k) + (WATER - 3 + (rl / 14) * 2.5) * k; }
    if (rl > 12) h = Math.max(h, WATER + 1);
    // a flat spot for the launch pad
    if (opts.pad) { const k = smooth(opts.pad[2] + 5, opts.pad[2], Math.hypot(x - c - opts.pad[0], z - c - opts.pad[1])); h = h * (1 - k) + H0 * k; }
    height[z * N + x] = Math.min(44, Math.round(h));
  }
  for (let z = 0; z < N; z++) for (let x = 0; x < N; x++) {
    const h = height[z * N + x];
    const sandy = lakeDist(x, z) < 15.5 && h <= WATER + 1;
    for (let y = 0; y <= h; y++) set(x, y, z, y === h ? (sandy ? SAND_B : GRASS_B) : y >= h - 3 ? (sandy ? SAND_B : DIRT_B) : STONE_B);
  }

  // cherry trees
  const trees = [];
  const canopy = (tx, ty, tz, rh, rv) => {
    for (let dy = -Math.ceil(rv); dy <= Math.ceil(rv); dy++) for (let oz = -Math.ceil(rh) - 1; oz <= Math.ceil(rh) + 1; oz++) for (let ox = -Math.ceil(rh) - 1; ox <= Math.ceil(rh) + 1; ox++) {
      const e = (ox * ox + oz * oz) / (rh * rh) + (dy * dy) / (rv * rv);
      if (e > 1 + r() * 0.35) continue;
      if (get(tx + ox, ty + dy, tz + oz) === AIR) set(tx + ox, ty + dy, tz + oz, LEAF_B);
    }
    for (let k = 0; k < rh * 4; k++) { const a = r() * Math.PI * 2, rr = rh * (0.55 + r() * 0.4); const ox = Math.round(Math.cos(a) * rr), oz = Math.round(Math.sin(a) * rr); for (let d = 1; d <= 1 + Math.floor(r() * 2); d++) if (get(tx + ox, ty - Math.ceil(rv) - d + 1, tz + oz) === AIR) set(tx + ox, ty - Math.ceil(rv) - d + 1, tz + oz, LEAF_B); }
  };
  if (opts.hero) {
    // the cherry the camera flies straight through on its way into the lobby (opts.hero = crown centre)
    const hx = Math.round(opts.hero.x + c), hz = Math.round(opts.hero.z + c), hy = Math.round(opts.hero.y + H0 + 1);
    const base = height[hz * N + hx] + 1, tz = hz + 1;
    for (let y = base; y < hy - 1; y++) { set(hx, y, tz, LOG_B); if (y < base + 2) set(hx + 1, y, tz, LOG_B); }
    [[1, 0], [-1, 0], [0, 1]].forEach(([dx, dz]) => { for (let k = 1; k <= 2; k++) set(hx + dx * k, hy - 2 + Math.floor(k / 2), tz + dz * k, LOGX_B); });
    canopy(hx, hy, hz, 3.3, 2.1);
    [[2.6, 0, 1.4], [-2.5, 0, 0.9], [0.4, 1, 2.8], [1.6, 1, -1.2]].forEach(([dx, dy, dz]) => canopy(hx + Math.round(dx), hy + dy, hz + Math.round(dz), 2.3, 1.6));
    trees.push([hx, hz], [hx + 3, hz + 1], [hx - 3, hz + 1], [hx, hz + 3]);
  }
  for (let tries = 0; tries < 900 && trees.length < 62; tries++) {
    const x = 4 + Math.floor(r() * (N - 8)), z = 4 + Math.floor(r() * (N - 8));
    const dx = x - c, dz = z - c, d = Math.hypot(dx, dz);
    if (d < 12 || lakeDist(x, z) < 16) continue;
    if (dz > -2 && dz < 18 && Math.abs(dx) < 10) continue;
    if (opts.pad && Math.hypot(dx - opts.pad[0], dz - opts.pad[1]) < opts.pad[2] + 6) continue;
    if (trees.some(t => Math.hypot(t[0] - x, t[1] - z) < 6)) continue;
    trees.push([x, z]);
    const base = height[z * N + x] + 1, th = 4 + Math.floor(r() * 3);
    const lx = r() < 0.5 ? (r() < 0.5 ? 1 : -1) : 0, lz = lx ? 0 : (r() < 0.5 ? 1 : -1);
    let tx = x, tz = z;
    for (let y = 0; y < th; y++) { if (y === th - 2) { tx += lx; tz += lz; } set(tx, base + y, tz, LOG_B); }
    const ty = base + th - 1;
    for (let dy = -1; dy <= 2; dy++) {
      const rad = dy === 2 ? 1.6 : dy === -1 ? 2.6 : 3.3;
      for (let oz = -4; oz <= 4; oz++) for (let ox = -4; ox <= 4; ox++) {
        if (ox * ox + oz * oz > rad * rad + r() * 1.6) continue;
        if (get(tx + ox, ty + dy, tz + oz) === AIR) set(tx + ox, ty + dy, tz + oz, LEAF_B);
      }
    }
    for (let k = 0; k < 7; k++) { const a = r() * Math.PI * 2; const ox = Math.round(Math.cos(a) * 2.6), oz = Math.round(Math.sin(a) * 2.6); if (get(tx + ox, ty - 2, tz + oz) === AIR) set(tx + ox, ty - 2, tz + oz, LEAF_B); }
    for (let oz = -5; oz <= 5; oz++) for (let ox = -5; ox <= 5; ox++) {
      const gx = x + ox, gz = z + oz; if (gx < 0 || gz < 0 || gx >= N || gz >= N) continue;
      const h = height[gz * N + gx];
      if (get(gx, h, gz) === GRASS_B && ox * ox + oz * oz < 20 && r() < 0.6) set(gx, h, gz, PETAL_B);
    }
  }
  // lobby props: two fallen logs behind the stage
  for (let x = c - 4; x <= c - 2; x++) set(x, H0 + 1, c - 4, LOGX_B);
  for (let x = c + 2; x <= c + 4; x++) set(x, H0 + 1, c - 3, LOGX_B);

  // mesh
  const { tex, uv } = atlas();
  const buckets = { solid: { p: [], n: [], u: [], c: [], i: [] }, leaf: { p: [], n: [], u: [], c: [], i: [] } };
  const occ = (x, y, z) => opaque(get(x, y, z)) ? 1 : 0;
  const OY = -(H0 + 1);
  for (let y = 0; y < H; y++) for (let z = 0; z < N; z++) for (let x = 0; x < N; x++) {
    const b = vox[idx(x, y, z)]; if (b === AIR || b === LEAF_B) continue;
    const B = buckets.solid;
    for (let f = 0; f < 6; f++) {
      const F = FACES[f], n = F.n;
      const nb = get(x + n[0], y + n[1], z + n[2]);
      if (opaque(nb)) continue;
      if (f === 3 && y === 0) continue;
      const [u0, u1, v0, v1] = uv[tileFor(b, f)];
      const ax = n[0] ? 0 : n[1] ? 1 : 2, t1 = ax === 0 ? 1 : 0, t2 = ax === 2 ? 1 : 2;
      const bx = x + n[0], by = y + n[1], bz = z + n[2];
      const ao = F.c.map(cn => {
        const o1 = [0, 0, 0], o2 = [0, 0, 0]; o1[t1] = cn[t1] ? 1 : -1; o2[t2] = cn[t2] ? 1 : -1;
        const s1 = occ(bx + o1[0], by + o1[1], bz + o1[2]), s2 = occ(bx + o2[0], by + o2[1], bz + o2[2]);
        const cr = occ(bx + o1[0] + o2[0], by + o1[1] + o2[1], bz + o1[2] + o2[2]);
        return s1 && s2 ? 0 : 3 - (s1 + s2 + cr);
      });
      const base = B.p.length / 3;
      const UV = [[u0, v0], [u1, v0], [u1, v1], [u0, v1]];
      F.c.forEach((cn, k) => {
        B.p.push(x - c + cn[0], y + OY + cn[1], z - c + cn[2]);
        B.n.push(n[0], n[1], n[2]);
        B.u.push(UV[k][0], UV[k][1]);
        const a = AO[ao[k]]; B.c.push(a, a, a);
      });
      if (ao[0] + ao[2] < ao[1] + ao[3]) B.i.push(base + 1, base + 2, base + 3, base + 1, base + 3, base);
      else B.i.push(base, base + 1, base + 2, base, base + 2, base + 3);
    }
  }
  const toMesh = (B, mat) => {
    const geo = new THREE.BufferGeometry();
    geo.setAttribute('position', new THREE.Float32BufferAttribute(B.p, 3));
    geo.setAttribute('normal', new THREE.Float32BufferAttribute(B.n, 3));
    geo.setAttribute('uv', new THREE.Float32BufferAttribute(B.u, 2));
    geo.setAttribute('color', new THREE.Float32BufferAttribute(B.c, 3));
    geo.setIndex(B.i); geo.computeBoundingSphere();
    const m = new THREE.Mesh(geo, mat); m.castShadow = true; m.receiveShadow = true; return m;
  };
  const group = new THREE.Group();
  group.add(toMesh(buckets.solid, new THREE.MeshLambertMaterial({ map: tex, vertexColors: true })));
  // Foliage: every leaf cell of a crown becomes a spray of drawn blossom clusters and leaf sprigs,
  // turned outward from the crown, darker inside it.
  const fAtlas = buildAtlas(opts.tile || 768);
  if (opts.aniso) fAtlas.tex.anisotropy = opts.aniso;
  const foliageU = {
    uTime: { value: 0 }, uWind: { value: 0.022 }, uAtlas: { value: new THREE.Vector2(...fAtlas.size) },
    uSunDir: opts.sunDir || { value: new THREE.Vector3(0, 1, 0) }, uSunCol: opts.sunCol || { value: new THREE.Vector3(1, 1, 1) },
  };
  const { material: canopyMat, depth: canopyDepth } = canopyMaterials(fAtlas, foliageU);
  const card = new THREE.PlaneGeometry(1, 1, 2, 1);
  { const pa = card.attributes.position; for (let i = 0; i < pa.count; i++) if (Math.abs(pa.getX(i)) < 1e-4) pa.setZ(i, -0.1); }
  const dens = opts.density ?? 1, fr = rng(4711), chunks = new Map();
  const fo = new THREE.Object3D(), fdir = new THREE.Vector3(), ftgt = new THREE.Vector3();
  let cards = 0;
  for (let y = 0; y < H; y++) for (let z = 0; z < N; z++) for (let x = 0; x < N; x++) {
    if (vox[idx(x, y, z)] !== LEAF_B) continue;
    let ax = 0, ay = 0, az = 0, leafN = 0, tot = 0, exposed = 0;
    for (let k = -2; k <= 2; k++) for (let j = -2; j <= 2; j++) for (let i = -2; i <= 2; i++) {
      const nb = get(x + i, y + j, z + k); tot++;
      if (nb === LEAF_B) leafN++; else if (nb === AIR) { ax += i; ay += j; az += k; }
    }
    for (const F of FACES) if (get(x + F.n[0], y + F.n[1], z + F.n[2]) === AIR) exposed++;
    fdir.set(ax, ay, az); if (fdir.lengthSq() < 0.01) fdir.set(0, 1, 0); fdir.normalize(); fdir.y += 0.35; fdir.normalize();
    const shade = 1 - 0.62 * smooth(0.3, 0.92, leafN / tot);
    const n = Math.round((exposed ? 7 + exposed + fr() * 3 : 2 + fr() * 1.5) * dens);
    const key = (x >> 4) + (z >> 4) * 16;
    let ch = chunks.get(key); if (!ch) chunks.set(key, ch = { m: [], t: [], d: [], c: [] });
    for (let m = 0; m < n; m++) {
      fo.position.set(x - c + 0.5 + (fr() - 0.5) * 1.1 + fdir.x * 0.2, y + OY + 0.5 + (fr() - 0.5) * 1.1 + fdir.y * 0.2, z - c + 0.5 + (fr() - 0.5) * 1.1 + fdir.z * 0.2);
      ftgt.set(fr() - 0.5, fr() - 0.5, fr() - 0.5).multiplyScalar(2.4).add(fdir).add(fo.position);
      fo.lookAt(ftgt); fo.rotateZ((fr() - 0.5) * 1.8);
      fo.scale.setScalar(exposed ? 0.8 + fr() * 0.5 : 1.3); fo.updateMatrix();
      ch.m.push(...fo.matrix.elements);
      const sprig = fr() < 0.22, tile = sprig ? TILES.sprigs[Math.floor(fr() * 2)] : TILES.blossoms[Math.floor(fr() * 5)];
      ch.t.push(...fAtlas.rect(tile)); ch.d.push(fdir.x, fdir.y, fdir.z);
      const v = shade * (0.9 + fr() * 0.14);
      if (sprig) ch.c.push(v * 0.95, v, v * 0.92);
      else ch.c.push(v, v * (0.9 + fr() * 0.05), v * (0.94 + fr() * 0.05));
      cards++;
    }
  }
  for (const ch of chunks.values()) {
    const n = ch.t.length / 4; if (!n) continue;
    const geo = card.clone();
    geo.setAttribute('aTile', new THREE.InstancedBufferAttribute(new Float32Array(ch.t), 4));
    geo.setAttribute('aDir', new THREE.InstancedBufferAttribute(new Float32Array(ch.d), 3));
    const mesh = new THREE.InstancedMesh(geo, canopyMat, n);
    mesh.instanceMatrix.array.set(ch.m);
    mesh.instanceColor = new THREE.InstancedBufferAttribute(new Float32Array(ch.c), 3);
    mesh.customDepthMaterial = canopyDepth;
    mesh.castShadow = true; mesh.receiveShadow = true;
    mesh.computeBoundingSphere();
    group.add(mesh);
  }

  // water: one quad per submerged column, so the shoreline follows the blocks
  const wp = [], wi = [];
  for (let z = 0; z < N; z++) for (let x = 0; x < N; x++) {
    if (height[z * N + x] >= WATER) continue;
    const b = wp.length / 3, y = WATER + OY - 0.12;
    wp.push(x - c, y, z - c + 1, x - c + 1, y, z - c + 1, x - c + 1, y, z - c, x - c, y, z - c);
    wi.push(b, b + 1, b + 2, b, b + 2, b + 3);
  }
  const wgeo = new THREE.BufferGeometry();
  wgeo.setAttribute('position', new THREE.Float32BufferAttribute(wp, 3)); wgeo.setIndex(wi); wgeo.computeVertexNormals();
  const waterMat = new THREE.MeshStandardMaterial({ color: 0x3f86c9, transparent: true, opacity: 0.8, roughness: 0.12, metalness: 0.15 });
  const water = new THREE.Mesh(wgeo, waterMat); water.receiveShadow = true; group.add(water);

  // flowers and grass tufts
  const cross = (() => {
    const a = new THREE.PlaneGeometry(0.9, 0.9); a.rotateY(Math.PI / 4); a.translate(0, 0.45, 0);
    const b = new THREE.PlaneGeometry(0.9, 0.9); b.rotateY(-Math.PI / 4); b.translate(0, 0.45, 0);
    const m = mergeGeometries([a, b]); const nn = m.attributes.normal; for (let i = 0; i < nn.count; i++) nn.setXYZ(i, 0, 1, 0); return m;
  })();
  const spots = { grass: [], tulip: [], daisy: [] };
  for (let z = 1; z < N - 1; z++) for (let x = 1; x < N - 1; x++) {
    const h = height[z * N + x], top = get(x, h, z);
    if ((top !== GRASS_B && top !== PETAL_B) || get(x, h + 1, z) !== AIR) continue;
    if (Math.hypot(x - c + 0.5, z - c + 0.5) < 3.5) continue;
    const k = r();
    if (z - c >= 0 && z - c < 9 && Math.abs(x - c) < 7 && k < 0.2) continue;
    const where = [x - c + 0.5 + (r() - 0.5) * 0.4, h + 1 + OY, z - c + 0.5 + (r() - 0.5) * 0.4, r() * Math.PI, 0.8 + r() * 0.4];
    if (k < 0.16) spots.grass.push(where); else if (k < 0.2) spots.tulip.push(where); else if (k < 0.225) spots.daisy.push(where);
  }
  const dummy = new THREE.Object3D();
  [['grass', 11], ['tulip', 12], ['daisy', 13]].forEach(([kind, seed]) => {
    const list = spots[kind]; if (!list.length) return;
    const mat = new THREE.MeshLambertMaterial({ map: plantTexture(seed, kind), alphaTest: 0.5, side: THREE.DoubleSide });
    const im = new THREE.InstancedMesh(cross, mat, list.length);
    list.forEach((s, i) => { dummy.position.set(s[0], s[1], s[2]); dummy.rotation.set(0, s[3], 0); dummy.scale.setScalar(s[4]); dummy.updateMatrix(); im.setMatrixAt(i, dummy.matrix); });
    im.castShadow = true; im.receiveShadow = true; group.add(im);
  });

  // distant mountains out to the horizon (coarse 4x4 columns, softened by the haze)
  {
    const CELL = 4, R = 300, cols = [];
    const tint = new THREE.Color();
    for (let gz = -R; gz < R; gz += CELL) for (let gx = -R; gx < R; gx += CELL) {
      if (Math.abs(gx + 2) < 68 && Math.abs(gz + 2) < 68) continue;
      const d = Math.hypot(gx, gz); if (d > R) continue;
      const ridge = fbm(gx / 70 + 11, gz / 70 + 5), detail = fbm(gx / 18 + 2, gz / 18 + 9);
      const rise = smooth(64, 220, d);
      let h = 8 + ridge * 26 + detail * 8 + rise * (30 + ridge * 55);
      h = Math.round(h);
      const g = r();
      if (h > 58) tint.setHex(g < 0.5 ? 0x8b8f96 : 0x9ba0a6);
      else if (h > 44) tint.setHex(g < 0.5 ? 0x6f8a4f : 0x7d8a6a);
      else if (g < 0.16 && d < 200) tint.setHex(g < 0.08 ? 0xf3b5cc : 0xeaa2bf);
      else tint.setHex(GRASS[Math.floor(g * GRASS.length)]);
      cols.push(gx, h, gz, tint.r, tint.g, tint.b);
    }
    const n = cols.length / 6;
    const geo = new THREE.BoxGeometry(CELL, 1, CELL); geo.translate(CELL / 2, -0.5, CELL / 2);
    const far = new THREE.InstancedMesh(geo, new THREE.MeshLambertMaterial(), n);
    for (let i = 0; i < n; i++) {
      const [x, h, z, cr, cg, cb] = cols.slice(i * 6, i * 6 + 6);
      dummy.position.set(x, h + OY, z); dummy.rotation.set(0, 0, 0); dummy.scale.set(1, h + 30, 1); dummy.updateMatrix();
      far.setMatrixAt(i, dummy.matrix); far.setColorAt(i, tint.setRGB(cr, cg, cb));
    }
    far.receiveShadow = true; group.add(far);
  }

  // petals drifting through the valley
  const PN = 1100;
  const petalGeo = new THREE.PlaneGeometry(0.13, 0.13);
  { const [u0, v0, du, dv] = fAtlas.rect(TILES.singles[0]), uv = petalGeo.attributes.uv; for (let i = 0; i < uv.count; i++) uv.setXY(i, u0 + uv.getX(i) * du, v0 + (1 - uv.getY(i)) * dv); }
  const petals = new THREE.InstancedMesh(petalGeo, new THREE.MeshLambertMaterial({ map: fAtlas.tex, alphaTest: 0.5, side: THREE.DoubleSide }), PN);
  const pd = Array.from({ length: PN }, () => ({ x: (r() - 0.5) * 90, y: r() * 26 - 4, z: (r() - 0.5) * 90, ph: r() * 6.28, sp: 0.35 + r() * 0.5, rx: r() * 6, ry: r() * 6, s: 0.7 + r() * 0.7 }));
  petals.frustumCulled = false; group.add(petals);

  function leafNear(pos, rad) {
    const gx = Math.floor(pos.x + c), gy = Math.floor(pos.y + H0 + 1), gz = Math.floor(pos.z + c);
    let n = 0, t = 0;
    for (let k = -rad; k <= rad; k++) for (let j = -rad; j <= rad; j++) for (let i = -rad; i <= rad; i++) {
      t++; if (get(gx + i, gy + j, gz + k) === LEAF_B) n++;
    }
    return n / t;
  }
  function heightAt(wx, wz) {
    const gx = Math.floor(wx + c), gz = Math.floor(wz + c);
    if (gx < 0 || gz < 0 || gx >= N || gz >= N) return -100;
    return height[gz * N + gx] - H0;
  }
  function update(t, dt, still) {
    foliageU.uTime.value = t;
    for (let i = 0; i < PN; i++) {
      const q = pd[i];
      if (!still) {
        q.y -= q.sp * dt; q.x += (0.55 + Math.sin(t * 0.6 + q.ph) * 0.5) * dt; q.z += Math.cos(t * 0.45 + q.ph) * 0.3 * dt;
        q.rx += dt * 1.7 * q.s; q.ry += dt * 1.1;
        if (q.y < -6 || q.x > 45) { q.y = 20 + r() * 4; q.x = (r() - 0.5) * 90; q.z = (r() - 0.5) * 90; }
      }
      dummy.position.set(q.x, q.y, q.z); dummy.rotation.set(q.rx, q.ry, 0); dummy.scale.setScalar(q.s); dummy.updateMatrix();
      petals.setMatrixAt(i, dummy.matrix);
    }
    petals.instanceMatrix.needsUpdate = true;
  }
  return { group, water, waterMat, petals, heightAt, leafNear, update, atlas: fAtlas, foliageU, cards };
}
