// Below the lobby: the valley's world as one solid block mass (shaft, caves, a lava lake, torches) down to
// bedrock, a second world floating beside it with a cliff at its edge, and dust / void motes. Block faces
// are textured in the shader from their world position (stone, ores, deepslate, bedrock by depth), so the
// masses are just the exposed faces of block columns.
import * as THREE from 'three';
import { rng } from './world.js';

export const BOT = -104;                    // bottom of the bedrock
export const SHAFT = new THREE.Vector2(0.5, 2.6);
export const B_TOP = 10;                    // the other world's cliff top
export const EDGE_Z = 26;                   // its edge, facing the sunset
export const CAVES = [
  { c: [SHAFT.x + 3, -30, SHAFT.y - 2], r: [8, 5, 7], floor: -33 },
  { c: [SHAFT.x - 6, -78, SHAFT.y + 3], r: [11, 6.5, 10], floor: -82, lava: [SHAFT.x - 8.5, SHAFT.y + 4.5, 4.6] },
];

// ---------------------------------------------------------------- block textures

const TILE = { grass_top: 0, grass_side: 1, dirt: 2, stone: 3, coal: 4, iron: 5, gold: 6, redstone: 7, lapis: 8, diamond: 9,
  deepslate: 10, ds_redstone: 11, ds_diamond: 12, ds_gold: 13, bedrock: 14, log_side: 15, log_top: 16, leaves: 17 };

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
  each((x, y) => { if (r() < 0.18) put(TILE.leaves, x, y, 0, 0); else put(TILE.leaves, x, y, pick([0xf6b8d0, 0xf0a2c0, 0xfacfe0, 0xe88cb2, 0xf4c2d6, 0xd9799f])); });

  const tex = new THREE.DataArrayTexture(data, 16, 16, n);
  tex.format = THREE.RGBAFormat; tex.type = THREE.UnsignedByteType; tex.colorSpace = THREE.SRGBColorSpace;
  tex.magFilter = THREE.NearestFilter; tex.minFilter = THREE.NearestMipmapLinearFilter; tex.generateMipmaps = true;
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
  uniform float uTime, uBot, uUnder, uOre;
  varying vec3 vW; varying vec3 vN; varying vec2 vSO; varying float vType;
  float h3(vec3 p){ return fract(sin(dot(p, vec3(12.9898, 78.233, 37.719))) * 43758.5453); }
  float tileAt(vec3 b, float surf, vec3 n){
    float d = surf - 1.0 - b.y, r = h3(b), r2 = h3(b + 17.3), vein = h3(floor(b / 2.0) + 3.1);
    float k = b.y - uBot;
    if (k < 5.0 && (k < 0.5 || r < 1.0 - k * 0.22)) return 14.0;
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
    float t = vType >= 0.0 ? (vType == 15.0 && abs(n.y) > 0.5 ? 16.0 : vType) : tileAt(b, vSO.x, n);
    vec2 c = abs(n.x) > 0.5 ? vec2(-vW.z * n.x, vW.y) : abs(n.z) > 0.5 ? vec2(vW.x * n.z, vW.y) : vec2(vW.x, vW.z);
    vec4 tx = textureGrad(uTiles, vec3(fract(c), t), dFdx(c), dFdy(c));
    if (tx.a < 0.5) discard;
    vec3 alb = tx.rgb * (0.93 + 0.07 * h3(b + 5.0));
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
    vec3 col = alb * (L + U);
    float g = glow(t);
    if (g > 0.0) col += alb * g * uOre * (0.75 + 0.25 * sin(uTime * 2.3 + h3(b) * 6.28));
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
function columnsGeometry(cols, edgeOut = true) {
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
  geo.setAttribute('aType', new THREE.Float32BufferAttribute(new Float32Array(P.length / 3).fill(-1), 1));
  geo.setIndex(P.length / 3 > 65535 ? new THREE.Uint32BufferAttribute(I, 1) : new THREE.Uint16BufferAttribute(I, 1));
  geo.computeBoundingSphere();
  return geo;
}

// separate blocks (the cherry tree): all six faces, type given
function blocksGeometry(blocks) {
  const P = [], Nn = [], SO = [], T = [], I = [];
  const ALL = [...FACES.map(F => ({ n: F.n, c: F.c })), { n: [0, 1, 0], c: TOP }, { n: [0, -1, 0], c: BOTTOM }];
  const has = new Set(blocks.map(b => b.x + ',' + b.y + ',' + b.z + ',' + b.t));
  for (const b of blocks) for (const F of ALL) {
    if (b.t === TILE.log_side && has.has((b.x + F.n[0]) + ',' + (b.y + F.n[1]) + ',' + (b.z + F.n[2]) + ',' + b.t)) continue;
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
  };
  const mat = new THREE.ShaderMaterial({ uniforms: U, vertexShader: vert, fragmentShader: frag });

  // world A: the valley, solid down to bedrock, with the shaft and two caves
  const lava = CAVES[1].lava;
  const carved = (x, y, z, surf) => {
    const cx = x + 0.5, cy = y + 0.5, cz = z + 0.5;
    const dx = cx - SHAFT.x, dz = cz - SHAFT.y;
    if (Math.hypot(dx, dz) < shaftRadius(Math.atan2(dz, dx), y)) return true;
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
  for (let z = BZ0; z < EDGE_Z; z++) for (let x = BX0; x < BX1; x++) {
    const seat = Math.max(0, 1 - Math.hypot((x + 172) / 9, (z - 24) / 7));
    let h = B_TOP + Math.round((vnoise(x * 0.06 + 40, z * 0.06 + 3) - 0.45) * 6 * (1 - seat) + vnoise(x * 0.17, z * 0.17) * 1.2 * (1 - seat));
    if (z > EDGE_Z - 4) h = Math.min(h, B_TOP + 1);
    if (seat > 0) h = B_TOP;
    colsB.push({ x, z, surf: h, iv: [[BOT, h]] });
  }
  const massB = new THREE.Mesh(columnsGeometry(colsB), mat);
  massB.frustumCulled = false;
  const surfB = (x, z) => { const c = colsB[(Math.floor(z) - BZ0) * (BX1 - BX0) + (Math.floor(x) - BX0)]; return c ? c.surf : B_TOP; };

  // a cherry tree beside the seat
  const blocks = [];
  const TX = -178, TZ = 21, ty = surfB(TX, TZ);
  for (let y = ty; y < ty + 5; y++) blocks.push({ x: TX, y, z: TZ, t: TILE.log_side });
  blocks.push({ x: TX + 1, y: ty + 4, z: TZ, t: TILE.log_side }, { x: TX + 2, y: ty + 5, z: TZ, t: TILE.log_side }, { x: TX - 1, y: ty + 4, z: TZ + 1, t: TILE.log_side });
  const lr = rng(77);
  for (let dy = -1; dy <= 3; dy++) for (let dz = -4; dz <= 4; dz++) for (let dx = -4; dx <= 5; dx++) {
    const e = (dx - 0.5) ** 2 / 20 + dz * dz / 16 + (dy - 0.8) ** 2 / 5;
    if (e < 1 && lr() < 0.93 && !(dx === 0 && dz === 0 && dy < 2)) blocks.push({ x: TX + dx, y: ty + 5 + dy, z: TZ + dz, t: TILE.leaves });
  }
  for (let k = 0; k < 7; k++) { const dx = Math.floor(lr() * 8) - 3, dz = Math.floor(lr() * 8) - 4; blocks.push({ x: TX + dx, y: ty + 3, z: TZ + dz, t: TILE.leaves }); }
  const tree = new THREE.Mesh(blocksGeometry(blocks), mat);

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
  const torchY = [-6, -15, -24, -42, -51, -60, -69, -88, -96];
  const torches = torchY.map((y, i) => {
    const ang = i * 2.39 + 0.7, rad = shaftRadius(ang, y) - 0.12;
    return { pos: new THREE.Vector3(SHAFT.x + Math.cos(ang) * rad, y + 0.5, SHAFT.y + Math.sin(ang) * rad), ang, ph: i * 1.7 };
  });
  const stickGeo = new THREE.BoxGeometry(0.125, 0.6, 0.125); stickGeo.translate(0, -0.3, 0);
  const headGeo = new THREE.BoxGeometry(0.15, 0.15, 0.15);
  const sticks = new THREE.InstancedMesh(stickGeo, new THREE.MeshBasicMaterial({ color: 0x2a1a0e }), torches.length);
  const heads = new THREE.InstancedMesh(headGeo, new THREE.MeshBasicMaterial({ color: new THREE.Color(5, 2.6, 0.7) }), torches.length);
  const dmy = new THREE.Object3D();
  torches.forEach((t, i) => {
    dmy.position.copy(t.pos); dmy.rotation.set(0, 0, 0);
    // lean away from the wall
    dmy.lookAt(SHAFT.x, t.pos.y, SHAFT.y); dmy.rotateX(0.42); dmy.updateMatrix();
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

  const groupA = new THREE.Group(); groupA.add(massA, lavaMesh, sticks, heads);
  const groupB = new THREE.Group(); groupB.add(massB, tree);
  return { U, PU, groupA, groupB, motes, torches, lavaPos: new THREE.Vector3(lava[0], CAVES[1].floor + 0.5, lava[1]), surfB, tree: { x: TX, z: TZ, top: ty + 5 } };
}
