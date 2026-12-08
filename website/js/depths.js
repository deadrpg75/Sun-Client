// Below the lobby: the valley's world as one solid block mass (shaft, caves, a lava lake, torches) down to
// a flooded cave above bedrock whose tunnel leads under the sea to a second world: a spruce cliff with a
// river falling off it into a plunge pool, and dust motes. Block faces
// are textured in the shader from their world position (stone, ores, deepslate, bedrock by depth), so the
// masses are just the exposed faces of block columns.
import * as THREE from 'three';
import { rng } from './world.js?v=69e24c3';

export const BOT = -104;                    // bottom of the bedrock
export const SHAFT = new THREE.Vector2(0.5, 2.6);
export const B_TOP = 10;                    // the other world's cliff top
export const EDGE_Z = 26;                   // its edge, facing the sunset
export const WL = 2;                        // the ocean's surface around the second world
export const SEABED = -22;                  // and its floor
export const STEP = 2;                      // grass terraces down to the sea: 1 block high, this deep
export const SHORE = EDGE_Z + (B_TOP - WL) * STEP;   // where the lowest terrace meets the water
const SLOPE_END = SHORE + Math.ceil((WL - 1 - SEABED) / 2);   // under water the steps keep going, steeper
export const CAVES = [
  { c: [SHAFT.x + 3, -30, SHAFT.y - 2], r: [8, 5, 7], floor: -33 },
  { c: [SHAFT.x - 6, -78, SHAFT.y + 3], r: [11, 6.5, 10], floor: -82, lava: [SHAFT.x - 8.5, SHAFT.y + 4.5, 4.6] },
  // the shaft ends here: a flooded deepslate cave just above bedrock
  { c: [SHAFT.x + 1, -91, SHAFT.y + 3], r: [12, 6, 11], floor: -97, water: true },
];
export const WC = -93;                      // the cave's water level
// a flooded tunnel leaving the cave towards the second world (world A, along -x)
export const TUN_A = { x0: SHAFT.x + 2, x1: SHAFT.x - 36, y: -95.2, z: SHAFT.y + 3 };
// the river on the second world: it runs south (+z) and falls off the cliff into a plunge pool
export const FALLS = { x: -164, z0: EDGE_Z - 36, lip: EDGE_Z, top: B_TOP - 0.25, half: 2 };
// a flooded tunnel under the cliff that comes up into the plunge pool (world B, along +z)
export const TUN_B = { x: -164, z0: EDGE_Z - 30, z1: EDGE_Z + 2, y: -7 };

// ---------------------------------------------------------------- block textures

const TILE = { grass_top: 0, grass_side: 1, dirt: 2, stone: 3, coal: 4, iron: 5, gold: 6, redstone: 7, lapis: 8, diamond: 9,
  deepslate: 10, ds_redstone: 11, ds_diamond: 12, ds_gold: 13, bedrock: 14, log_side: 15, log_top: 16, leaves: 17, sand: 18, spruce_log: 19, spruce_top: 20, spruce_leaves: 21, gravel: 22 };

function tiles() {
  const r = rng(90210);
  const n = Object.keys(TILE).length;
  const data = new Uint8Array(16 * 16 * 4 * n);
  const pick = a => a[Math.floor(r() * a.length)];
  const put = (t, x, y, hex, a = 255) => {
    const o = (t * 256 + (15 - y) * 16 + x) * 4;
    data[o] = hex >> 16 & 255; data[o + 1] = hex >> 8 & 255; data[o + 2] = hex & 255; data[o + 3] = a;
  };
  const grid = (L, s) => { const g = []; for (let i = 0; i < (s + 1) * (s + 1); i++) g.push(r()); return (x, y) => {
    const fx = x / 16 * s, fy = y / 16 * s, i = Math.floor(fx), j = Math.floor(fy), u = fx - i, v = fy - j, at = (a, b) => g[(b % (s + 1)) * (s + 1) + (a % (s + 1))];
    return (at(i, j) * (1 - u) + at(i + 1, j) * u) * (1 - v) + (at(i, j + 1) * (1 - u) + at(i + 1, j + 1) * u) * v; }; };
  const GR = [0x5c9a3c, 0x68a845, 0x74b452, 0x548f36, 0x6fae4c, 0x63a241];
  const DI = [0x79553a, 0x86603f, 0x6a4a31, 0x916a46, 0x7f5a3c];
  const ST = [0x5a5a5a, 0x6b6b6b, 0x7b7b7b, 0x8b8b8b, 0x9d9d9d];
  const DS = [0x2e2e33, 0x3b3b41, 0x47474e, 0x53535a, 0x63636b];
  const each = f => { for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) f(x, y); };
  const stone = (t, pal) => { const g = grid(0, 4); each((x, y) => put(t, x, y, pal[Math.min(4, Math.floor(g(x, y) * 3 + r() * 2.2))])); };
  const deep = t => { each((x, y) => { const row = (y * 7 + Math.floor(r() * 2)) % 5; put(t, x, y, DS[Math.min(4, Math.max(0, (row === 0 ? 0 : 2) + Math.floor(r() * 3) - 1))]); }); };
  // a few clusters of ore pixels with a highlight and a dark rim
  const ore = (t, base, cols) => {
    base(t);
    const k = 3 + Math.floor(r() * 2);
    for (let c = 0; c < k; c++) {
      const cx = 2 + Math.floor(r() * 12), cy = 2 + Math.floor(r() * 12);
      const pts = [[0, 0], [1, 0], [0, 1], [1, 1], [-1, 0], [0, -1], [2, 1], [1, 2]].filter((_, i) => i < 4 || r() < 0.45);
      pts.forEach(([dx, dy], i) => { const x = cx + dx, y = cy + dy; if (x < 0 || y < 0 || x > 15 || y > 15) return; put(t, x, y, i === 0 ? cols[1] : r() < 0.25 ? cols[2] : cols[0]); });
    }
  };
  stone(TILE.stone, ST);
  each((x, y) => put(TILE.grass_top, x, y, pick(GR)));
  each((x, y) => put(TILE.dirt, x, y, pick(DI)));
  for (let x = 0; x < 16; x++) { const g = 3 + (r() < 0.5 ? 1 : 0) + (r() < 0.2 ? 1 : 0); for (let y = 0; y < 16; y++) put(TILE.grass_side, x, y, y < g ? pick(GR) : pick(DI)); }
  ore(TILE.coal, t => stone(t, ST), [0x2c2c2c, 0x484848, 0x1a1a1a]);
  ore(TILE.iron, t => stone(t, ST), [0xd8af93, 0xf0d1b8, 0xaf8e77]);
  ore(TILE.gold, t => stone(t, ST), [0xf5cc27, 0xfff27a, 0xc79a10]);
  ore(TILE.redstone, t => stone(t, ST), [0xd01010, 0xff5a5a, 0x8a0000]);
  ore(TILE.lapis, t => stone(t, ST), [0x2154c4, 0x4d82f0, 0x163a8a]);
  ore(TILE.diamond, t => stone(t, ST), [0x4fe0e6, 0xb8fff4, 0x1fa3a8]);
  deep(TILE.deepslate);
  ore(TILE.ds_redstone, deep, [0xc81010, 0xff6060, 0x7a0000]);
  ore(TILE.ds_diamond, deep, [0x4fe0e6, 0xc2fff7, 0x1c8f94]);
  ore(TILE.ds_gold, deep, [0xf0c524, 0xfff07a, 0xb08812]);
  each((x, y) => put(TILE.bedrock, x, y, r() < 0.5 ? pick([0x1c1c1c, 0x2e2e2e, 0x3a3a3a]) : pick([0x575757, 0x6e6e6e, 0x8c8c8c, 0x4a4a4a])));
  for (let x = 0; x < 16; x++) { const b = pick([0x3b2027, 0x4a2a31, 0x2d181d]); for (let y = 0; y < 16; y++) put(TILE.log_side, x, y, r() < 0.3 ? pick([0x3b2027, 0x4a2a31, 0x2d181d, 0x55323a]) : b); }
  each((x, y) => { const d = Math.max(Math.abs(x - 7.5), Math.abs(y - 7.5)); put(TILE.log_top, x, y, d > 6.5 ? 0x3b2027 : Math.floor(d) % 2 ? 0xc58c95 : 0xb27880); });
  // taiga: spruce bark, its rings, needles; sand and gravel for the sea floor
  for (let x = 0; x < 16; x++) { const b = pick([0x3a2814, 0x45301a, 0x2f2010]); for (let y = 0; y < 16; y++) put(TILE.spruce_log, x, y, r() < 0.35 ? pick([0x3a2814, 0x4f371e, 0x2a1c0e, 0x56402a]) : b); }
  each((x, y) => { const d = Math.max(Math.abs(x - 7.5), Math.abs(y - 7.5)); put(TILE.spruce_top, x, y, d > 6.5 ? 0x3a2814 : Math.floor(d) % 2 ? 0x7a5a36 : 0x6a4c2c); });
  each((x, y) => { if (r() < 0.12) put(TILE.spruce_leaves, x, y, 0, 0); else put(TILE.spruce_leaves, x, y, pick([0x2f4a2c, 0x3a5a34, 0x26402a, 0x345231, 0x2a4630, 0x41633a])); });
  each((x, y) => put(TILE.sand, x, y, pick([0xd9c98f, 0xe2d39c, 0xcfbe84, 0xd5c48a, 0xe8daa8])));
  each((x, y) => put(TILE.gravel, x, y, pick([0x7d7670, 0x8f8780, 0x6a635e, 0x9e958c, 0x5a5450])));
  each((x, y) => { if (r() < 0.18) put(TILE.leaves, x, y, 0, 0); else put(TILE.leaves, x, y, pick([0xf6b8d0, 0xf0a2c0, 0xfacfe0, 0xe88cb2, 0xf4c2d6, 0xd9799f])); });

  const tex = new THREE.DataArrayTexture(data, 16, 16, n);
  tex.format = THREE.RGBAFormat; tex.type = THREE.UnsignedByteType; tex.colorSpace = THREE.SRGBColorSpace;
  tex.magFilter = THREE.NearestFilter; tex.minFilter = THREE.NearestMipmapLinearFilter; tex.generateMipmaps = true;
  tex.anisotropy = 8;                          // crisp blocks at grazing angles (ground, cliff faces)
  tex.needsUpdate = true;
  return tex;
}

// ---------------------------------------------------------------- material

const NT = 10;
const vert = `
  attribute vec2 aSO; attribute float aType;
  varying vec3 vW; varying vec3 vN; varying vec2 vSO; varying float vType;
  void main(){
    vec4 w = modelMatrix * vec4(position, 1.0);
    vW = w.xyz; vN = normal; vSO = aSO; vType = aType;
    gl_Position = projectionMatrix * viewMatrix * w;
  }`;
const frag = `
  precision highp float; precision highp sampler2DArray;
  uniform sampler2DArray uTiles;
  uniform vec3 uSunDir, uSunCol, uAmb, uCam, uLanternCol, uLavaCol;
  uniform vec4 uTorch[${NT}]; uniform vec4 uLava;
  uniform float uTime, uBot, uUnder, uOre, uWL, uUW; uniform vec3 uWaterFog;
  varying vec3 vW; varying vec3 vN; varying vec2 vSO; varying float vType;
  float h3(vec3 p){ return fract(sin(dot(p, vec3(12.9898, 78.233, 37.719))) * 43758.5453); }
  float tileAt(vec3 b, float surf, vec3 n){
    float d = surf - 1.0 - b.y, r = h3(b), r2 = h3(b + 17.3), vein = h3(floor(b / 2.0) + 3.1);
    float k = b.y - uBot;
    if (k < 5.0 && (k < 0.5 || r < 1.0 - k * 0.22)) return 14.0;
    if (b.x < -100.0 && b.y < uWL - 0.5 && d < 2.5) return 18.0;     // sand on the terraces under the sea
    if (d < 0.5) return n.y > 0.5 ? 0.0 : n.y < -0.5 ? 2.0 : 1.0;
    if (d < 3.0 + floor(r2 * 2.0)) return 2.0;
    if (b.y < -56.0 + floor(r2 * 5.0)) {
      if (vein < 0.06 && r < 0.6) return 11.0;
      if (vein > 0.94 && r < 0.55) return 12.0;
      if (vein > 0.47 && vein < 0.505 && r < 0.6) return 13.0;
      return 10.0;
    }
    if (vein < 0.07 && r < 0.6 && b.y > -45.0) return 4.0;
    if (vein > 0.93 && r < 0.5) return 5.0;
    if (b.y < -20.0 && vein > 0.5 && vein < 0.53 && r < 0.6) return 6.0;
    if (b.y < -30.0 && vein > 0.3 && vein < 0.33 && r < 0.6) return 8.0;
    if (b.y < -38.0 && vein > 0.7 && vein < 0.74 && r < 0.6) return 7.0;
    if (b.y < -46.0 && vein > 0.2 && vein < 0.222 && r < 0.6) return 9.0;
    return 3.0;
  }
  float glow(float t){ return t == 7.0 || t == 11.0 ? 0.7 : t == 9.0 || t == 12.0 ? 0.45 : t == 8.0 ? 0.18 : t == 6.0 || t == 13.0 ? 0.22 : 0.0; }
  void main(){
    vec3 n = normalize(vN);
    vec3 b = floor(vW - n * 0.5);
    float t = vType >= 0.0 ? (vType == 15.0 && abs(n.y) > 0.5 ? 16.0 : vType == 19.0 && abs(n.y) > 0.5 ? 20.0 : vType) : tileAt(b, vSO.x, n);
    vec2 c = abs(n.x) > 0.5 ? vec2(-vW.z * n.x, vW.y) : abs(n.z) > 0.5 ? vec2(vW.x * n.z, vW.y) : vec2(vW.x, vW.z);
    vec4 tx = textureGrad(uTiles, vec3(fract(c), t), dFdx(c), dFdy(c));
    if (tx.a < 0.5) discard;
    vec3 alb = tx.rgb * (0.93 + 0.07 * h3(b + 5.0));
    if (vW.x < -100.0 && t < 1.5) alb *= vec3(0.8, 0.9, 0.78);          // cooler taiga grass
    float face = n.y > 0.5 ? 1.0 : n.y < -0.5 ? 0.62 : abs(n.x) > 0.5 ? 0.76 : 0.88;
    // daylight: outer faces, and the first few blocks down the shaft
    float sky = max(vSO.y, smoothstep(vSO.x - 9.0, vSO.x, vW.y)) * (1.0 - uUnder * (1.0 - vSO.y));
    vec3 L = (uAmb * face + uSunCol * max(dot(n, uSunDir), 0.0)) * sky;
    // underground: torches, a lantern on the camera, the lava lake
    vec3 U = vec3(0.010, 0.011, 0.016) * face;
    for (int i = 0; i < ${NT}; i++) {
      vec3 d = uTorch[i].xyz - vW; float dd = dot(d, d);
      U += vec3(1.0, 0.58, 0.26) * uTorch[i].w * (max(dot(n, d) * inversesqrt(dd + 1e-4), 0.0) * 0.75 + 0.25) / (1.0 + dd * 0.3);
    }
    vec3 dc = uCam - vW; float dcc = dot(dc, dc);
    U += uLanternCol * (max(dot(n, dc) * inversesqrt(dcc + 1e-4), 0.0) * 0.7 + 0.3) / (1.0 + dcc * 0.03);
    vec3 dl = uLava.xyz - vW; float dll = dot(dl, dl);
    U += uLavaCol * uLava.w * (max(dot(n, dl) * inversesqrt(dll + 1e-4), 0.0) * 0.8 + 0.2) / (1.0 + dll * 0.018);
    // under the sea: sunlight fades with depth, dances in caustics, and turns blue
    float sub = uWL - vW.y;
    if (sub > 0.0 && vW.x < -100.0) {
      vec2 cp = vW.xz * 0.45;
      float ca = 0.0;
      for (int k = 0; k < 3; k++) {
        float fk = float(k);
        vec2 q = cp * (1.0 + fk * 0.7) + vec2(uTime * (0.31 + fk * 0.1), -uTime * (0.23 - fk * 0.05));
        vec2 w = sin(q + sin(q.yx * 1.7 + fk));
        ca += pow(0.5 + 0.5 * sin(dot(w, vec2(2.3, 1.9)) + q.x - q.y), 6.0);
      }
      vec3 absorb = exp(-sub * vec3(0.32, 0.09, 0.055));
      L = L * absorb * (0.55 + 1.4 * ca * max(n.y, 0.25) * exp(-sub * 0.05)) + uWaterFog * 1.6 * face;
    }
    vec3 col = alb * (L + U);
    float g = glow(t);
    if (g > 0.0) col += alb * g * uOre * (0.75 + 0.25 * sin(uTime * 2.3 + h3(b) * 6.28));
    if (uUW > 0.0) { float fd = length(uCam - vW); col = mix(col, uWaterFog, uUW * (1.0 - exp(-fd * 0.075))); }
    gl_FragColor = vec4(col, 1.0);
  }`;

// ---------------------------------------------------------------- columns → exposed faces

const FACES = [
  { n: [1, 0, 0], c: [[1, 0, 1], [1, 0, 0], [1, 1, 0], [1, 1, 1]], d: [1, 0] },
  { n: [-1, 0, 0], c: [[0, 0, 0], [0, 0, 1], [0, 1, 1], [0, 1, 0]], d: [-1, 0] },
  { n: [0, 0, 1], c: [[0, 0, 1], [1, 0, 1], [1, 1, 1], [0, 1, 1]], d: [0, 1] },
  { n: [0, 0, -1], c: [[1, 0, 0], [0, 0, 0], [0, 1, 0], [1, 1, 0]], d: [0, -1] },
];
const TOP = [[0, 1, 1], [1, 1, 1], [1, 1, 0], [0, 1, 0]], BOTTOM = [[0, 0, 0], [1, 0, 0], [1, 0, 1], [0, 0, 1]];

function subtract(a0, a1, list) {
  let segs = [[a0, a1]];
  for (const [b0, b1] of list) {
    const next = [];
    for (const [s0, s1] of segs) {
      if (b1 <= s0 || b0 >= s1) next.push([s0, s1]);
      else { if (b0 > s0) next.push([s0, b0]); if (b1 < s1) next.push([b1, s1]); }
    }
    segs = next; if (!segs.length) break;
  }
  return segs;
}

// cols: [{ x, z, surf, iv: [[b0, b1], ...] }] in block units; returns one geometry of the visible faces
function columnsGeometry(cols, edgeOut = true, type = -1) {
  const map = new Map(cols.map(c => [c.x + ',' + c.z, c]));
  const P = [], Nn = [], SO = [], I = [];
  const quad = (corners, x, y0, y1, z, n, so) => {
    const b = P.length / 3;
    for (const k of corners) { P.push(x + k[0], y0 + k[1] * (y1 - y0), z + k[2]); Nn.push(n[0], n[1], n[2]); SO.push(so[0], so[1]); }
    I.push(b, b + 1, b + 2, b, b + 2, b + 3);
  };
  for (const c of cols) {
    for (const [b0, b1] of c.iv) {
      quad(TOP, c.x, b1 - 1, b1, c.z, [0, 1, 0], [c.surf, b1 === c.surf ? 1 : 0]);
      quad(BOTTOM, c.x, b0, b0 + 1, c.z, [0, -1, 0], [c.surf, b0 === BOT ? 1 : 0]);
      for (const F of FACES) {
        const nb = map.get((c.x + F.d[0]) + ',' + (c.z + F.d[1]));
        const out = nb ? 0 : edgeOut ? 1 : 0;
        for (const [y0, y1] of subtract(b0, b1, nb ? nb.iv : [])) quad(F.c, c.x, y0, y1, c.z, F.n, [c.surf, out]);
      }
    }
  }
  const geo = new THREE.BufferGeometry();
  geo.setAttribute('position', new THREE.Float32BufferAttribute(P, 3));
  geo.setAttribute('normal', new THREE.Float32BufferAttribute(Nn, 3));
  geo.setAttribute('aSO', new THREE.Float32BufferAttribute(SO, 2));
  geo.setAttribute('aType', new THREE.Float32BufferAttribute(new Float32Array(P.length / 3).fill(type), 1));
  geo.setIndex(P.length / 3 > 65535 ? new THREE.Uint32BufferAttribute(I, 1) : new THREE.Uint16BufferAttribute(I, 1));
  geo.computeBoundingSphere();
  return geo;
}

// separate blocks (the cherry tree): all six faces, type given
function blocksGeometry(blocks) {
  const P = [], Nn = [], SO = [], T = [], I = [];
  const ALL = [...FACES.map(F => ({ n: F.n, c: F.c })), { n: [0, 1, 0], c: TOP }, { n: [0, -1, 0], c: BOTTOM }];
  const has = new Set(blocks.map(b => b.x + ',' + b.y + ',' + b.z + ',' + b.t)), any = new Set(blocks.map(b => b.x + ',' + b.y + ',' + b.z));
  for (const b of blocks) for (const F of ALL) {
    if ((b.t === TILE.log_side || b.t === TILE.spruce_log) && has.has((b.x + F.n[0]) + ',' + (b.y + F.n[1]) + ',' + (b.z + F.n[2]) + ',' + b.t)) continue;
    if (b.t === TILE.spruce_leaves && any.has((b.x + F.n[0]) + ',' + (b.y + F.n[1]) + ',' + (b.z + F.n[2]))) continue;
    const s = P.length / 3;
    for (const k of F.c) { P.push(b.x + k[0], b.y + k[1], b.z + k[2]); Nn.push(...F.n); SO.push(999, 1); T.push(b.t); }
    I.push(s, s + 1, s + 2, s, s + 2, s + 3);
  }
  const geo = new THREE.BufferGeometry();
  geo.setAttribute('position', new THREE.Float32BufferAttribute(P, 3));
  geo.setAttribute('normal', new THREE.Float32BufferAttribute(Nn, 3));
  geo.setAttribute('aSO', new THREE.Float32BufferAttribute(SO, 2));
  geo.setAttribute('aType', new THREE.Float32BufferAttribute(T, 1));
  geo.setIndex(I); geo.computeBoundingSphere();
  return geo;
}

// ---------------------------------------------------------------- noise

const vhash = (x, y) => { const s = Math.sin(x * 127.1 + y * 311.7) * 43758.5453; return s - Math.floor(s); };
function vnoise(x, y) {
  const xi = Math.floor(x), yi = Math.floor(y), u = x - xi, v = y - yi, su = u * u * (3 - 2 * u), sv = v * v * (3 - 2 * v);
  const a = vhash(xi, yi), b = vhash(xi + 1, yi), c = vhash(xi, yi + 1), d = vhash(xi + 1, yi + 1);
  return a + (b - a) * su + (c - a) * sv + (a - b - c + d) * su * sv;
}
// shaft radius by depth and direction (also used to put torches on the wall)
export const shaftRadius = (ang, y) => 2.2 + 1.5 * vnoise(Math.cos(ang) * 1.6 + y * 0.11 + 9, Math.sin(ang) * 1.6 + y * 0.13) + 0.5 * vnoise(Math.cos(ang) * 4 + y * 0.4, Math.sin(ang) * 4 - y * 0.3);

// ---------------------------------------------------------------- build

export function buildDepths({ heightAt, mobile }) {
  const tileTex = tiles();
  const U = {
    uTiles: { value: tileTex }, uSunDir: { value: new THREE.Vector3(0, 0.05, 1) }, uSunCol: { value: new THREE.Vector3() },
    uAmb: { value: new THREE.Vector3() }, uCam: { value: new THREE.Vector3() }, uLanternCol: { value: new THREE.Vector3() },
    uLavaCol: { value: new THREE.Vector3(1.0, 0.36, 0.08) }, uTorch: { value: Array.from({ length: NT }, () => new THREE.Vector4()) },
    uLava: { value: new THREE.Vector4() }, uTime: { value: 0 }, uBot: { value: BOT }, uUnder: { value: 0 }, uOre: { value: 1 },
    uWL: { value: WL }, uUW: { value: 0 }, uWaterFog: { value: new THREE.Vector3(0.03, 0.15, 0.17) },
  };
  const mat = new THREE.ShaderMaterial({ uniforms: U, vertexShader: vert, fragmentShader: frag });

  // world A: the valley, solid down to bedrock, with the shaft and two caves
  const lava = CAVES[1].lava;
  const carved = (x, y, z, surf) => {
    const cx = x + 0.5, cy = y + 0.5, cz = z + 0.5;
    const dx = cx - SHAFT.x, dz = cz - SHAFT.y;
    if (y >= CAVES[2].c[1] && Math.hypot(dx, dz) < shaftRadius(Math.atan2(dz, dx), y)) return true;
    if (cx < TUN_A.x0 && cx > TUN_A.x1) {
      const ty = TUN_A.y + Math.sin(cx * 0.21) * 0.8, tz = TUN_A.z + Math.sin(cx * 0.13 + 1) * 2.2;
      const rr = 2.1 + 0.9 * vnoise(cx * 0.3 + 4, cy * 0.3) - (cx < TUN_A.x1 + 6 ? (TUN_A.x1 + 6 - cx) * 0.3 : 0);
      if (Math.hypot(cy - ty, cz - tz) < rr) return true;
    }
    for (const C of CAVES) {
      const ex = (cx - C.c[0]) / C.r[0], ey = (cy - C.c[1]) / C.r[1], ez = (cz - C.c[2]) / C.r[2];
      const e = ex * ex + ey * ey + ez * ez + (vnoise(cx * 0.35 + cy * 0.2, cz * 0.35 - cy * 0.15) - 0.5) * 0.5;
      if (e < 1 && y >= C.floor) return true;
      if (C.lava && y === C.floor - 1 && Math.hypot(cx - C.lava[0], cz - C.lava[1]) < C.lava[2]) return true;
    }
    return false;
  };
  const near = (x, z) => {
    if (Math.hypot(x + 0.5 - SHAFT.x, z + 0.5 - SHAFT.y) < 4) return true;
    if (x + 0.5 < TUN_A.x0 + 1 && x + 0.5 > TUN_A.x1 - 1 && Math.abs(z + 0.5 - TUN_A.z) < 7) return true;
    return CAVES.some(C => Math.abs(x + 0.5 - C.c[0]) < C.r[0] + 1.5 && Math.abs(z + 0.5 - C.c[2]) < C.r[2] + 1.5);
  };
  const colsA = [];
  for (let z = -64; z < 64; z++) for (let x = -64; x < 64; x++) {
    const surf = Math.round(heightAt(x + 0.5, z + 0.5));
    let iv = [[BOT, surf]];
    if (near(x, z)) {
      iv = []; let s = null;
      for (let y = BOT; y < surf; y++) {
        const solid = !carved(x, y, z, surf);
        if (solid && s === null) s = y;
        if (!solid && s !== null) { iv.push([s, y]); s = null; }
      }
      if (s !== null) iv.push([s, surf]);
    }
    colsA.push({ x, z, surf, iv });
  }
  const massA = new THREE.Mesh(columnsGeometry(colsA), mat);
  massA.frustumCulled = false;

  // world B: rolling grass falling away to a straight cliff at z = EDGE_Z, the same bedrock floor
  const colsB = [];
  const BX0 = -220, BX1 = -124, BZ0 = -70;
  for (let z = BZ0; z < SLOPE_END; z++) for (let x = BX0; x < BX1; x++) {
    let h;
    if (z >= EDGE_Z) {
      // stepping down from the seat to the sea, one block at a time; the step edges wander a little
      const k = z - EDGE_Z + Math.round((vnoise(x * 0.09 + 11, 5) - 0.5) * 2.4) * (z > EDGE_Z + 1 ? 1 : 0);
      h = B_TOP - 1 - Math.floor(Math.max(0, k) / STEP);
      if (h < WL) h = Math.max(SEABED, WL - 1 - 2 * Math.max(0, z - SHORE));
      // the gorge the river has cut down to the sea, deepest in the plunge pool under the falls
      if (Math.abs(x + 0.5 - FALLS.x) < FALLS.half + 2.5 - (z < EDGE_Z + 2 ? 1.5 : 0)) h = Math.min(h, z < EDGE_Z + 7 ? -6 : -3);
    } else {
      const seat = Math.max(0, 1 - Math.hypot((x + 172) / 9, (z - 24) / 7));
      h = B_TOP + Math.round((vnoise(x * 0.06 + 40, z * 0.06 + 3) - 0.45) * 6 * (1 - seat) + vnoise(x * 0.17, z * 0.17) * 1.2 * (1 - seat));
      if (z > EDGE_Z - 4) h = Math.min(h, B_TOP + 1);
      if (seat > 0) h = B_TOP;
      // the river: a channel two blocks deep, banks held up to the water, a hill it springs from
      const rd = Math.abs(x + 0.5 - FALLS.x);
      if (z < FALLS.z0 && rd < FALLS.half + 3) h = Math.max(h, B_TOP + 4);
      else if (rd < FALLS.half) h = B_TOP - 2;
      else if (rd < FALLS.half + 2.5) h = Math.max(h, B_TOP);
    }
    let iv = [[SEABED, h]];
    // the tunnel from the deep up into the plunge pool
    if (Math.abs(x + 0.5 - TUN_B.x) < 4 && z + 0.5 > TUN_B.z0 - 1 && z + 0.5 < TUN_B.z1) {
      iv = []; let st = null;
      for (let y = SEABED; y < h; y++) {
        const cx = x + 0.5, cy = y + 0.5, cz = z + 0.5;
        const ty = TUN_B.y + Math.sin(cz * 0.25) * 0.6, tx = TUN_B.x + Math.sin(cz * 0.17 + 2) * 0.9;
        const rr = 2.0 + 0.8 * vnoise(cz * 0.3 + 8, cy * 0.3) - (cz < TUN_B.z0 + 5 ? (TUN_B.z0 + 5 - cz) * 0.35 : 0);
        const solid = Math.hypot(cx - tx, cy - ty) >= rr;
        if (solid && st === null) st = y;
        if (!solid && st !== null) { iv.push([st, y]); st = null; }
      }
      if (st !== null) iv.push([st, h]);
    }
    colsB.push({ x, z, surf: h, iv });
  }
  const massB = new THREE.Mesh(columnsGeometry(colsB), mat);
  massB.frustumCulled = false;
  const surfB = (x, z) => { const c = colsB[(Math.floor(z) - BZ0) * (BX1 - BX0) + (Math.floor(x) - BX0)]; return c ? c.surf : B_TOP; };

  // a spruce forest over the cliff, kept clear round the seat, Steve's path and the camera's last move
  const blocks = [];
  const spruce = (X, Z, y0, H, rr, list = blocks) => {
    for (let y = y0; y < y0 + H; y++) list.push({ x: X, y, z: Z, t: TILE.spruce_log });
    // needles: wide at the bottom, stepping in and out up to a single tip
    const top = y0 + H, levels = H - 2;
    for (let k = 0; k <= levels; k++) {
      const y = top - k;
      let r = k === 0 ? 0 : k === 1 ? 1 : 1 + ((k - 2) % 2) + Math.floor((k - 2) / 3);
      r = Math.min(r, 3);
      if (y < y0 + 2) break;
      for (let dz = -r; dz <= r; dz++) for (let dx = -r; dx <= r; dx++) {
        if (r > 0 && Math.abs(dx) === r && Math.abs(dz) === r) continue;
        if (dx === 0 && dz === 0 && y < top) continue;
        if (r >= 2 && Math.abs(dx) + Math.abs(dz) > r + 1 && rr() < 0.6) continue;
        list.push({ x: X + dx, y, z: Z + dz, t: TILE.spruce_leaves });
      }
    }
    list.push({ x: X, y: top + 1, z: Z, t: TILE.spruce_leaves });
  };
  const SEAT_X = -171.7;
  const clear = (x, z) => Math.abs(x + 0.5 - FALLS.x) < FALLS.half + 3.5 || (x > SEAT_X - 5.5 && x < SEAT_X + 9 && z > EDGE_Z - 10) || (x > SEAT_X - 7 && x < SEAT_X + 1.5 && z > EDGE_Z - 17 && z < EDGE_Z - 6) || (Math.abs(x - SEAT_X) < 3 && z > EDGE_Z - 4);
  const fr = rng(4242);
  const GAP = mobile ? 5 : 4;
  for (let gz = BZ0 + 3; gz < EDGE_Z - 1; gz += GAP) for (let gx = BX0 + 3; gx < BX1 - 3; gx += GAP) {
    const x = gx + Math.floor(fr() * (GAP - 1)), z = Math.min(EDGE_Z - 2, gz + Math.floor(fr() * (GAP - 1)));
    const dSeat = Math.hypot(x - SEAT_X, z - EDGE_Z);
    if (dSeat > 58 || clear(x, z) || fr() < 0.12 + dSeat / 160) continue;
    spruce(x, z, surfB(x, z), 6 + Math.floor(fr() * 6), fr);
  }
  // two tall ones framing the seat
  spruce(SEAT_X - 7, EDGE_Z - 3, B_TOP, 12, fr); spruce(SEAT_X + 11, EDGE_Z - 5, B_TOP, 10, fr);
  const tree = new THREE.Mesh(blocksGeometry(blocks), mat);
  tree.frustumCulled = false;

  // the sea floor: sand and gravel dunes under the camera's climb, out past where the water swallows the view
  const colsS = [], colsG = [];
  for (let z = SLOPE_END; z < SLOPE_END + 70; z++) for (let x = BX0 - 10; x < BX1 + 10; x++) {
    const h = SEABED + Math.round(vnoise(x * 0.08 + 7, z * 0.08) * 4 + vnoise(x * 0.3, z * 0.3) * 1.2);
    (vnoise(x * 0.15 + 30, z * 0.15) > 0.72 ? colsG : colsS).push({ x, z, surf: h, iv: [[SEABED - 2, h]] });
  }
  const floor = new THREE.Group();
  floor.add(new THREE.Mesh(columnsGeometry(colsS, false, TILE.sand), mat), new THREE.Mesh(columnsGeometry(colsG, false, TILE.gravel), mat));
  floor.children.forEach(m => { m.frustumCulled = false; });

  // spruce islands far out on either side of the sunset
  const far = [];
  const isl = (cx, cz, R, H, seed) => {
    const ir = rng(seed), cols = [];
    for (let z = Math.floor(cz - R); z < cz + R; z++) for (let x = Math.floor(cx - R); x < cx + R; x++) {
      const d = Math.hypot((x - cx) / R, (z - cz) / (R * 0.7)) + (vnoise(x * 0.12 + seed, z * 0.12) - 0.5) * 0.5;
      if (d > 1) continue;
      const h = WL + Math.round((1 - d * d) * H + vnoise(x * 0.2, z * 0.2) * 2);
      cols.push({ x, z, surf: h, iv: [[SEABED, h]] });
      if (d < 0.75 && ir() < 0.07) far.push([x, z, h]);
    }
    return cols;
  };
  const colsF = [...isl(-262, 175, 30, 14, 11), ...isl(-95, 205, 38, 18, 23), ...isl(-330, 280, 26, 10, 37)];
  const farMass = new THREE.Mesh(columnsGeometry(colsF), mat); farMass.frustumCulled = false;
  const farTrees = []; const fr2 = rng(99);
  for (const [x, z, h] of far) spruce(x, z, h, 7 + Math.floor(fr2() * 7), fr2, farTrees);
  const farTree = new THREE.Mesh(blocksGeometry(farTrees), mat); farTree.frustumCulled = false;
  const ty = B_TOP, TX = SEAT_X - 7, TZ = EDGE_Z - 3;

  // lava lake in the deep cave
  const lavaU = { uTime: U.uTime };
  const lavaGeo = new THREE.CircleGeometry(lava[2] + 0.6, 40); lavaGeo.rotateX(-Math.PI / 2);
  const lavaMesh = new THREE.Mesh(lavaGeo, new THREE.ShaderMaterial({
    uniforms: lavaU,
    vertexShader: `varying vec3 vW; void main(){ vec4 w = modelMatrix * vec4(position, 1.0); vW = w.xyz; gl_Position = projectionMatrix * viewMatrix * w; }`,
    fragmentShader: `uniform float uTime; varying vec3 vW;
      float h(vec2 p){ return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
      float n(vec2 p){ vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f); return mix(mix(h(i), h(i + vec2(1, 0)), f.x), mix(h(i + vec2(0, 1)), h(i + 1.0), f.x), f.y); }
      void main(){
        vec2 p = floor(vW.xz * 16.0) / 16.0;
        float v = n(p * 1.3 + vec2(uTime * 0.12, uTime * 0.05)) * 0.6 + n(p * 3.1 - vec2(uTime * 0.2, -uTime * 0.13)) * 0.4;
        vec3 col = mix(vec3(0.9, 0.18, 0.01), vec3(1.0, 0.72, 0.16), smoothstep(0.35, 0.85, v));
        gl_FragColor = vec4(col * (2.2 + 1.2 * v), 1.0);
      }`,
  }));
  lavaMesh.position.set(lava[0], CAVES[1].floor - 0.18, lava[1]);

  // torches down the shaft
  const torchY = [-6, -15, -24, -42, -51, -60, -69, -82];
  const torches = torchY.map((y, i) => {
    const ang = i * 2.39 + 0.7, rad = shaftRadius(ang, y) - 0.12;
    return { pos: new THREE.Vector3(SHAFT.x + Math.cos(ang) * rad, y + 0.5, SHAFT.y + Math.sin(ang) * rad), ang, ph: i * 1.7, at: new THREE.Vector3(SHAFT.x, y + 0.5, SHAFT.y) };
  });
  // two on the water cave's walls, just above the water: walk out from the middle until the rock
  const WCV = CAVES[2];
  for (const ang of [0.9, 3.6]) {
    const y = WC + 2;
    let r = 1;
    while (r < 20 && carved(Math.floor(WCV.c[0] + Math.cos(ang) * (r + 0.4)), y, Math.floor(WCV.c[2] + Math.sin(ang) * (r + 0.4)))) r += 0.25;
    const pos = new THREE.Vector3(WCV.c[0] + Math.cos(ang) * (r - 0.1), y + 0.5, WCV.c[2] + Math.sin(ang) * (r - 0.1));
    torches.push({ pos, ang, ph: torches.length * 1.7, at: new THREE.Vector3(WCV.c[0], y + 0.5, WCV.c[2]) });
  }
  const stickGeo = new THREE.BoxGeometry(0.125, 0.6, 0.125); stickGeo.translate(0, -0.3, 0);
  const headGeo = new THREE.BoxGeometry(0.15, 0.15, 0.15);
  const sticks = new THREE.InstancedMesh(stickGeo, new THREE.MeshBasicMaterial({ color: 0x2a1a0e }), torches.length);
  const heads = new THREE.InstancedMesh(headGeo, new THREE.MeshBasicMaterial({ color: new THREE.Color(5, 2.6, 0.7) }), torches.length);
  const dmy = new THREE.Object3D();
  torches.forEach((t, i) => {
    dmy.position.copy(t.pos); dmy.rotation.set(0, 0, 0);
    // lean away from the wall
    dmy.lookAt(t.at); dmy.rotateX(0.42); dmy.updateMatrix();
    sticks.setMatrixAt(i, dmy.matrix); heads.setMatrixAt(i, dmy.matrix);
  });
  sticks.frustumCulled = heads.frustumCulled = false;

  // dust in the shaft / motes in the void: points wrapped into a box that follows the camera
  const PN = mobile ? 500 : 900, BOX = 26;
  const pp = new Float32Array(PN * 3), pr = rng(5);
  for (let i = 0; i < PN * 3; i++) pp[i] = pr() * BOX;
  const pgeo = new THREE.BufferGeometry(); pgeo.setAttribute('position', new THREE.Float32BufferAttribute(pp, 3));
  const PU = { uCam: U.uCam, uOff: { value: new THREE.Vector3() }, uCol: { value: new THREE.Color() }, uAlpha: { value: 0 }, uSize: { value: 1 }, uPR: { value: 1 } };
  const motes = new THREE.Points(pgeo, new THREE.ShaderMaterial({
    uniforms: PU, transparent: true, depthWrite: false, blending: THREE.AdditiveBlending,
    vertexShader: `uniform vec3 uCam, uOff; uniform float uSize, uPR; varying float vA;
      void main(){
        vec3 p = mod(position + uOff - uCam, ${BOX.toFixed(1)}) - ${(BOX / 2).toFixed(1)} + uCam;
        vec4 mv = viewMatrix * vec4(p, 1.0);
        float d = -mv.z; vA = smoothstep(0.4, 2.0, d) * (1.0 - smoothstep(${(BOX * 0.3).toFixed(1)}, ${(BOX * 0.5).toFixed(1)}, d));
        gl_PointSize = uSize * uPR * (0.6 + fract(position.x * 7.13) * 0.9) * 18.0 / max(d, 0.5);
        gl_Position = projectionMatrix * mv;
      }`,
    fragmentShader: `uniform vec3 uCol; uniform float uAlpha; varying float vA;
      void main(){ vec2 q = gl_PointCoord - 0.5; float a = smoothstep(0.5, 0.1, length(q)); gl_FragColor = vec4(uCol * a * uAlpha * vA, 1.0); }`,
  }));
  motes.frustumCulled = false;

  // the water cave's surface: dark and still from above with the lantern and torches in it, silver from below
  const caveWater = new THREE.Mesh(new THREE.CircleGeometry(15, 48).rotateX(-Math.PI / 2), new THREE.ShaderMaterial({
    uniforms: U, transparent: true, depthWrite: false, side: THREE.DoubleSide,
    vertexShader: `varying vec3 vW; void main(){ vec4 w = modelMatrix * vec4(position, 1.0); vW = w.xyz; gl_Position = projectionMatrix * viewMatrix * w; }`,
    fragmentShader: `uniform float uTime; uniform vec3 uCam, uLanternCol, uWaterFog; uniform vec4 uTorch[${NT}]; varying vec3 vW;
      void main(){
        vec2 p = floor(vW.xz * 16.0) / 16.0;
        float rip = sin(p.x * 9.1 + p.y * 3.0 + uTime * 1.3) * sin(p.y * 8.3 - p.x * 2.0 - uTime * 1.1) * 0.5 + 0.5;
        vec3 V = normalize(uCam - vW);
        vec3 lit = uLanternCol * 0.05 / (1.0 + dot(uCam - vW, uCam - vW) * 0.05);
        for (int i = 0; i < ${NT}; i++) { vec3 d = uTorch[i].xyz - vW; lit += vec3(1.0, 0.58, 0.26) * uTorch[i].w * 0.12 / (1.0 + dot(d, d) * 0.25); }
        if (!gl_FrontFacing) { gl_FragColor = vec4(uWaterFog * (2.0 + 1.5 * rip) + lit * 0.2, 0.92); return; }
        float F = 0.1 + 0.9 * pow(1.0 - abs(V.y), 4.0);
        vec3 col = vec3(0.004, 0.02, 0.028) + lit * pow(rip, 3.0) * (0.3 + F) + vec3(0.02, 0.06, 0.07) * rip * 0.3;
        gl_FragColor = vec4(col, 0.9);
      }`,
  }));
  caveWater.position.set(WCV.c[0], WC, WCV.c[2]);

  // the river and the falls: blocky water with streaks flowing along it, lit by the low sun
  const flowMat = (speed, alpha) => new THREE.ShaderMaterial({
    uniforms: { uTime: U.uTime, uSunCol: U.uSunCol, uAmb: U.uAmb, uCam: U.uCam, uSpeed: { value: speed }, uAlpha: { value: alpha } },
    transparent: true, depthWrite: false, side: THREE.DoubleSide,
    vertexShader: `varying vec2 vUv; varying vec3 vW; void main(){ vUv = uv; vec4 w = modelMatrix * vec4(position, 1.0); vW = w.xyz; gl_Position = projectionMatrix * viewMatrix * w; }`,
    fragmentShader: `uniform float uTime, uSpeed, uAlpha; uniform vec3 uSunCol, uAmb, uCam; varying vec2 vUv; varying vec3 vW;
      float h(vec2 p){ return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
      void main(){
        // 16 pixels a block, streaks scrolling along v
        vec2 px = floor(vec2(vUv.x * ${(FALLS.half * 2 * 16).toFixed(1)}, vUv.y * 160.0 + uTime * uSpeed));
        float col = h(vec2(px.x, 0.0));
        float streak = step(0.55, fract(px.y * (0.05 + col * 0.04) + col * 7.0));
        float sparkle = step(0.93, h(px + floor(uTime * 8.0)));
        vec3 base = mix(vec3(0.07, 0.2, 0.42), vec3(0.42, 0.62, 0.8), streak * 0.45 + sparkle * 0.35);
        vec3 L = uAmb * 0.4 + uSunCol * 0.9 + 0.05;
        float edge = smoothstep(0.0, 0.08, vUv.x) * smoothstep(1.0, 0.92, vUv.x);
        // white water at the foot of the falls
        float foot = smoothstep(0.18, 0.0, vUv.y) * step(0.5, uSpeed / 30.0);
        vec3 c = mix(base * L, vec3(0.95, 0.93, 0.9) * L * 1.1, foot * 0.8);
        gl_FragColor = vec4(c, uAlpha * mix(0.75, 1.0, edge));
      }`,
  });
  const fallH = FALLS.top - WL, fallW = FALLS.half * 2;
  const sheetGeo = new THREE.PlaneGeometry(fallW, fallH, 1, 24);
  { const pa = sheetGeo.attributes.position;
    for (let i = 0; i < pa.count; i++) { const v = (pa.getY(i) + fallH / 2) / fallH; pa.setZ(i, 0.1 + 1.1 * Math.pow(1 - v, 0.6)); }
    sheetGeo.computeVertexNormals(); }
  const sheet = new THREE.Mesh(sheetGeo, flowMat(36, 0.86));
  sheet.position.set(FALLS.x, WL + fallH / 2, FALLS.lip);
  const riverLen = FALLS.lip - FALLS.z0 + 0.1;
  const river = new THREE.Mesh(new THREE.PlaneGeometry(fallW, riverLen).rotateX(-Math.PI / 2), flowMat(-14, 0.88));
  river.position.set(FALLS.x, FALLS.top, FALLS.z0 + riverLen / 2);
  // foam churning where the falls hit the pool
  const foam = new THREE.Mesh(new THREE.CircleGeometry(3.2, 32).rotateX(-Math.PI / 2), new THREE.ShaderMaterial({
    uniforms: { uTime: U.uTime, uSunCol: U.uSunCol }, transparent: true, depthWrite: false,
    vertexShader: `varying vec2 vP; void main(){ vP = position.xz; gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0); }`,
    fragmentShader: `uniform float uTime; uniform vec3 uSunCol; varying vec2 vP;
      float h(vec2 p){ return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
      void main(){
        vec2 p = floor(vP * 8.0);
        float r = length(vP) / 3.2;
        float f = step(0.35 + r * 0.55, h(p + floor(uTime * 7.0) * 0.37));
        gl_FragColor = vec4(vec3(0.95, 0.94, 0.9) * (0.6 + 0.5 * uSunCol), f * (1.0 - r) * 0.85);
      }`,
  }));
  foam.position.set(FALLS.x, WL + 0.04, FALLS.lip + 1.3);
  // spray: a cloud of drifting points over the pool
  const SN = mobile ? 160 : 320, sp = new Float32Array(SN * 3), srn = rng(77);
  for (let i = 0; i < SN; i++) { sp[i * 3] = srn(); sp[i * 3 + 1] = srn(); sp[i * 3 + 2] = srn(); }
  const sgeo = new THREE.BufferGeometry(); sgeo.setAttribute('position', new THREE.Float32BufferAttribute(sp, 3));
  const spray = new THREE.Points(sgeo, new THREE.ShaderMaterial({
    uniforms: { uTime: U.uTime, uSunCol: U.uSunCol, uPR: PU.uPR, uO: { value: new THREE.Vector3(FALLS.x, WL, FALLS.lip + 1.3) } },
    transparent: true, depthWrite: false, blending: THREE.AdditiveBlending,
    vertexShader: `uniform float uTime, uPR; uniform vec3 uO; varying float vA;
      void main(){
        float k = fract(position.y + uTime * (0.25 + position.x * 0.2));
        float a = position.z * 6.283;
        vec3 p = uO + vec3(cos(a) * (0.6 + k * 3.2), k * 4.5 * (0.4 + position.x), sin(a) * (0.4 + k * 2.4));
        vA = sin(k * 3.14159) * 0.5;
        vec4 mv = viewMatrix * vec4(p, 1.0);
        gl_PointSize = uPR * (3.0 + position.x * 6.0) * 10.0 / max(-mv.z, 0.4);
        gl_Position = projectionMatrix * mv;
      }`,
    fragmentShader: `uniform vec3 uSunCol; varying float vA;
      void main(){ float l = length(gl_PointCoord - 0.5); gl_FragColor = vec4(vec3(0.8, 0.85, 0.9) * (0.3 + 0.4 * uSunCol) * smoothstep(0.5, 0.0, l) * vA, 1.0); }`,
  }));
  sheet.frustumCulled = river.frustumCulled = foam.frustumCulled = spray.frustumCulled = false;
  sheet.renderOrder = river.renderOrder = 2; foam.renderOrder = 3;

  const groupA = new THREE.Group(); groupA.add(massA, lavaMesh, sticks, heads, caveWater);
  const groupB = new THREE.Group(); groupB.add(massB, tree, floor, farMass, farTree, sheet, river, foam, spray);
  return { U, PU, groupA, groupB, motes, torches, spray, caveWater, lavaPos: new THREE.Vector3(lava[0], CAVES[1].floor + 0.5, lava[1]), surfB, tree: { x: TX, z: TZ, top: ty + 5 } };
}
