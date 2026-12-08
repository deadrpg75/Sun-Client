// The rocket: a voxel rocket on a launch pad beside the lobby. LIFTOFF walks the party up the stairs into the
// glass cabin, counts down and launches on its own clock; after that, scrolling (F = 0..1 through #flight)
// flies it up through the clouds into space, past a blocky crescent moon, round to the Sun, and then spins it
// while the party is thrown against the glass, slides down, falls over and sees birds.
import * as THREE from 'three';

const clamp = (v, a, b) => Math.min(b, Math.max(a, v));
const sm = (a, b, x) => { const t = clamp((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t); };
const lerp = (a, b, t) => a + (b - a) * t;
const easeIO = t => t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2;
const easeIn = t => t * t * t;
const TAU = Math.PI * 2;
const S = 0.9375 / 16;            // player model scale (same as player.js)
const B = 0.5;                    // one rocket block in world units
const V = (x = 0, y = 0, z = 0) => new THREE.Vector3(x, y, z);
const UP = V(0, 1, 0);

export const PAD = { x: 7.5, z: -9.5, r: 6 };       // where the pad sits (world), flattened by the world builder
const PAD_TOP = 0.5;              // pad surface height
const FLOOR = 2.5;                // cabin floor above the pad
const GLASS_IN = 2.0;             // inner radius of the cabin glass
const HOVER = 34;                 // height the launch climbs to before scrolling takes over
const SPOT_R = 1.05;

// flight beats (F)
export const FQ = { space: 0.24, moon: [0.27, 0.41], sun: [0.45, 0.57], spin: [0.6, 0.94], end: 0.95 };
export const FEATURES = 6;

// ---------------------------------------------------------------- textures

function canvas(w, h) { const c = document.createElement('canvas'); c.width = w; c.height = h; return c; }
function hash3(x, y, z) { let h = (x * 374761393 + y * 668265263 + z * 2147483647) | 0; h = (h ^ (h >>> 13)) * 1274126177; return ((h ^ (h >>> 16)) >>> 0) / 4294967295; }
function pixTex(c, mips = false) {
  const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace; t.magFilter = THREE.NearestFilter;
  t.minFilter = mips ? THREE.LinearMipmapLinearFilter : THREE.NearestFilter; t.generateMipmaps = mips;
  return t;
}
// panel detail for every rocket block: speckle, seams and rivets
function detailTexture() {
  const c = canvas(16, 16), x = c.getContext('2d'), img = x.createImageData(16, 16);
  for (let j = 0; j < 16; j++) for (let i = 0; i < 16; i++) {
    let v = 232 + hash3(i, j, 7) * 23;
    if (i === 0 || j === 0) v = 214; if (i === 15 || j === 15) v = 196;
    if ((i === 2 || i === 13) && (j === 2 || j === 13)) v = 186;
    const k = (j * 16 + i) * 4; img.data[k] = img.data[k + 1] = img.data[k + 2] = v; img.data[k + 3] = 255;
  }
  x.putImageData(img, 0, 0);
  return pixTex(c, true);
}
// blocky crescent moon: a disc with a bite taken out towards the top right, so its horns point top left and bottom right
function moonTexture() {
  const n = 32, c = canvas(n, n), x = c.getContext('2d'), img = x.createImageData(n, n);
  const cut = [5.5, -5.5], R1 = 14, R2 = 13.2;
  for (let j = 0; j < n; j++) for (let i = 0; i < n; i++) {
    const dx = i + 0.5 - 16, dy = j + 0.5 - 16;
    const d1 = Math.hypot(dx, dy), d2 = Math.hypot(dx - cut[0], dy - cut[1]);
    if (d1 > R1 || d2 < R2) continue;
    // lighter towards the outer rim, darker along the inner curve, a few craters
    const rim = clamp((d2 - R2) / 6, 0, 1), outer = clamp((R1 - d1) / 2.2, 0, 1);
    let v = 196 + 34 * rim - 26 * (1 - outer) + (hash3(i, j, 3) - 0.5) * 14;
    const cr = [[-7, 7, 2.2], [-10, -1, 1.6], [-2, 10, 1.5], [-11, 5, 1.1], [3, 11, 1]];
    for (const [cx, cy, rr] of cr) { const dc = Math.hypot(dx - cx, dy - cy); if (dc < rr) v -= 34; else if (dc < rr + 0.9 && dx - cx < 0) v += 10; }
    const k = (j * n + i) * 4;
    img.data[k] = v * 0.96; img.data[k + 1] = v * 0.98; img.data[k + 2] = Math.min(255, v * 1.06); img.data[k + 3] = 255;
  }
  x.putImageData(img, 0, 0);
  return pixTex(c);
}
// square pixel sun: rings of colour from a white-hot middle to an orange rim
function sunTexture() {
  const n = 32, c = canvas(n, n), x = c.getContext('2d'), img = x.createImageData(n, n);
  const ring = ['#FFF8E1', '#FFF0BE', '#FFE08A', '#FFD06A', '#FFB84F', '#FF9A3D', '#F27A2C'];
  for (let j = 0; j < n; j++) for (let i = 0; i < n; i++) {
    const d = Math.max(Math.abs(i + 0.5 - 16), Math.abs(j + 0.5 - 16));
    const r = Math.min(ring.length - 1, Math.floor(d / 16 * ring.length * 1.02));
    const col = new THREE.Color(ring[r]); const f = 1 + (hash3(i, j, 11) - 0.5) * 0.08;
    const k = (j * n + i) * 4;
    img.data[k] = Math.min(255, col.r * 255 * f); img.data[k + 1] = Math.min(255, col.g * 255 * f); img.data[k + 2] = Math.min(255, col.b * 255 * f); img.data[k + 3] = 255;
  }
  x.putImageData(img, 0, 0);
  return pixTex(c);
}
function glowTexture(stops) {
  const c = canvas(256, 256), x = c.getContext('2d');
  const g = x.createRadialGradient(128, 128, 0, 128, 128, 128);
  stops.forEach(([o, col]) => g.addColorStop(o, col));
  x.fillStyle = g; x.fillRect(0, 0, 256, 256);
  const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace; return t;
}
// the little blue birds that circle a knocked-out head, two wing frames
const BIRD = [[
  '......WW....',
  '.....WWW....',
  '..HH.WW.....',
  '.KHHBBBBB...',
  'OHHHBBBBBTT.',
  '..HbbbbBB.TT',
  '...bbbbB....',
  '....Y..Y....',
], [
  '............',
  '............',
  '..HH........',
  '.KHHBBBBB...',
  'OHHHBBWBBTT.',
  '..HbbbWWB.TT',
  '...bbbWWW...',
  '....Y..Y....',
]];
const BIRD_COL = { H: '#2F6FE8', K: '#0E1220', O: '#F6A21E', B: '#4C8DF6', b: '#CFE3FF', W: '#1D4FC4', T: '#1B3E9A', Y: '#F6A21E' };
function birdTexture(rows) {
  const c = canvas(12, 8), x = c.getContext('2d');
  rows.forEach((row, j) => [...row].forEach((ch, i) => { if (BIRD_COL[ch]) { x.fillStyle = BIRD_COL[ch]; x.fillRect(i, j, 1, 1); } }));
  return pixTex(c);
}
function starTexture() {
  const c = canvas(5, 5), x = c.getContext('2d'); x.fillStyle = '#FFE27A';
  [[2, 0], [2, 1], [0, 2], [1, 2], [2, 2], [3, 2], [4, 2], [2, 3], [2, 4]].forEach(([i, j]) => x.fillRect(i, j, 1, 1));
  x.fillStyle = '#FFF7D6'; x.fillRect(2, 2, 1, 1);
  return pixTex(c);
}

// ---------------------------------------------------------------- voxels

const COLORS = { hull: '#EEEAE3', orange: '#F08A24', tip: '#FFBE4A', dark: '#3A3F4A', floor: '#59606C', steel: '#8E95A0', concrete: '#B7B1A7', scorch: '#5A544D', hzY: '#F2C230', hzK: '#2B2B30', window: '#2C3A55' };
const FACE = [
  { n: [1, 0, 0], c: [[1, 0, 1], [1, 0, 0], [1, 1, 0], [1, 1, 1]], s: 0.86 },
  { n: [-1, 0, 0], c: [[0, 0, 0], [0, 0, 1], [0, 1, 1], [0, 1, 0]], s: 0.86 },
  { n: [0, 1, 0], c: [[0, 1, 1], [1, 1, 1], [1, 1, 0], [0, 1, 0]], s: 1 },
  { n: [0, -1, 0], c: [[0, 0, 0], [1, 0, 0], [1, 0, 1], [0, 0, 1]], s: 0.66 },
  { n: [0, 0, 1], c: [[0, 0, 1], [1, 0, 1], [1, 1, 1], [0, 1, 1]], s: 0.93 },
  { n: [0, 0, -1], c: [[1, 0, 0], [0, 0, 0], [0, 1, 0], [1, 1, 0]], s: 0.93 },
];
const key3 = (x, y, z) => `${x},${y},${z}`;
// one mesh from a map of cells; a face is drawn unless `hides(neighbour)` says the neighbour covers it
function voxGeometry(cells, hides) {
  const pos = [], nor = [], col = [], uv = [], idx = [];
  const c = new THREE.Color();
  for (const [k, type] of cells) {
    const [x, y, z] = k.split(',').map(Number);
    c.set(COLORS[type] || '#ff00ff');
    const jit = 1 + (hash3(x, y, z) - 0.5) * 0.07;
    for (const f of FACE) {
      if (hides(key3(x + f.n[0], y + f.n[1], z + f.n[2]))) continue;
      const b = pos.length / 3;
      for (const [ox, oy, oz] of f.c) { pos.push((x + ox) * B, (y + oy) * B, (z + oz) * B); nor.push(...f.n); col.push(c.r * f.s * jit, c.g * f.s * jit, c.b * f.s * jit); }
      uv.push(0, 0, 1, 0, 1, 1, 0, 1);
      idx.push(b, b + 1, b + 2, b, b + 2, b + 3);
    }
  }
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3));
  g.setAttribute('normal', new THREE.Float32BufferAttribute(nor, 3));
  g.setAttribute('color', new THREE.Float32BufferAttribute(col, 3));
  g.setAttribute('uv', new THREE.Float32BufferAttribute(uv, 2));
  g.setIndex(idx); g.computeBoundingSphere();
  return g;
}

// the rocket in blocks: engine bell, fins, a white hull with orange bands, a glass cabin and a nose cone
function rocketCells() {
  const solid = new Map(), glass = new Map();
  const NOSE = { 16: 4.6, 17: 4.3, 18: 3.8, 19: 3.3, 20: 2.7, 21: 2.1, 22: 1.5, 23: 0.9 };
  for (let iy = 0; iy <= 23; iy++) for (let iz = -9; iz <= 8; iz++) for (let ix = -9; ix <= 8; ix++) {
    const cx = ix + 0.5, cz = iz + 0.5, d = Math.hypot(cx, cz), k = key3(ix, iy, iz);
    const a = Math.atan2(cx, cz);
    // fins on the diagonals
    const diag = Math.abs(Math.abs(cx) - Math.abs(cz)) < 0.8;
    const finOut = [3.2, 3, 2.6, 2, 1.2][iy];
    if (iy <= 4 && diag && d > (iy < 2 ? 2.6 : 4.6) && d <= 4.6 + finOut) { solid.set(k, iy === 0 ? 'dark' : 'orange'); continue; }
    if (iy <= 1) { if (d <= 3) solid.set(k, iy === 0 ? 'dark' : d > 2 ? 'dark' : 'scorch'); continue; }
    if (iy <= 4) { if (d <= 5) solid.set(k, iy === 3 ? 'orange' : iy === 4 && d <= 4 ? 'floor' : 'hull'); continue; }
    if (iy <= 10) {
      if (d > 4 && d <= 5) {
        const door = cz > 0 && Math.abs(cx) < 1 && iy <= 8;
        if (door) continue;
        const pillar = [Math.PI / 4, 3 * Math.PI / 4, -Math.PI / 4, -3 * Math.PI / 4].some(p => Math.abs(Math.atan2(Math.sin(a - p), Math.cos(a - p))) < 0.12);
        if (pillar || iy === 10) solid.set(k, 'hull'); else glass.set(k, 'glass');
      }
      continue;
    }
    if (iy <= 15) { if (d <= 5) solid.set(k, iy === 12 ? 'orange' : 'hull'); continue; }
    const r = NOSE[iy];
    if (d <= r) solid.set(k, iy >= 21 ? 'tip' : iy === 19 ? 'orange' : 'hull');
  }
  // a round porthole band on the upper hull, facing the door
  for (let iy = 13; iy <= 14; iy++) for (const ix of [-1, 0]) { const k = key3(ix, iy, 4); if (solid.has(k)) solid.set(k, 'window'); }
  return { solid, glass };
}
// the pad: a concrete disc with a hazard ring and a scorched middle, plus steel stairs up to the door
function padCells() {
  const solid = new Map();
  for (let iy = -3; iy <= -1; iy++) for (let iz = -12; iz <= 11; iz++) for (let ix = -12; ix <= 11; ix++) {
    const cx = ix + 0.5, cz = iz + 0.5, d = Math.hypot(cx, cz);
    if (d > 11.5) continue;
    let t = 'concrete';
    if (iy === -1 && d > 10.3) t = Math.floor((Math.atan2(cx, cz) + Math.PI) / TAU * 28) % 2 ? 'hzY' : 'hzK';
    else if (iy === -1 && d < 3.4) t = 'scorch';
    solid.set(key3(ix, iy, iz), t);
  }
  for (let s = 1; s <= 5; s++) for (const ix of [-1, 0]) for (let iy = 0; iy < s; iy++) solid.set(key3(ix, iy, 10 - s), 'steel');
  return solid;
}

// ---------------------------------------------------------------- the rocket

export function createRocket(env) {
  const { scene, camera, party, skyU, atmos, sun, hemi, key, audio, world, clouds, mobile, reduceMotion } = env;
  const detail = detailTexture();
  const solidMat = new THREE.MeshLambertMaterial({ vertexColors: true, map: detail });
  const glassMat = new THREE.MeshLambertMaterial({ color: 0xBFE3FF, transparent: true, opacity: 0.13, depthWrite: false, side: THREE.DoubleSide, emissive: 0x10243A, emissiveIntensity: 0.2 });

  // pad (stays) and rocket (flies); both share position and the door's heading (towards the lobby)
  const yaw = Math.atan2(-PAD.x, -PAD.z);
  const pad = new THREE.Group(); pad.position.set(PAD.x, PAD_TOP, PAD.z); pad.rotation.y = yaw; scene.add(pad);
  const pc = padCells();
  const padMesh = new THREE.Mesh(voxGeometry(pc, k => pc.has(k)), solidMat); padMesh.receiveShadow = true; padMesh.castShadow = true; pad.add(padMesh);

  const rocket = new THREE.Group(); rocket.position.copy(pad.position); rocket.rotation.y = yaw; scene.add(rocket);
  const body = new THREE.Group(); rocket.add(body);
  const rc = rocketCells();
  const hull = new THREE.Mesh(voxGeometry(rc.solid, k => rc.solid.has(k)), solidMat); hull.castShadow = true; hull.receiveShadow = true; body.add(hull);
  const glass = new THREE.Mesh(voxGeometry(rc.glass, k => rc.glass.has(k) || rc.solid.has(k)), glassMat); glass.renderOrder = 2; body.add(glass);
  // sliding glass door with a white frame
  const door = new THREE.Group(); door.position.set(0, FLOOR + 1, 2.25); body.add(door);
  const doorGlass = new THREE.Mesh(new THREE.BoxGeometry(0.92, 1.92, 0.2), glassMat); doorGlass.renderOrder = 2; door.add(doorGlass);
  const frameMat = new THREE.MeshLambertMaterial({ color: 0xF6F2EA });
  for (const [w, h, x, y] of [[1, 0.08, 0, 0.96], [1, 0.08, 0, -0.96], [0.08, 2, 0.46, 0], [0.08, 2, -0.46, 0]]) { const f = new THREE.Mesh(new THREE.BoxGeometry(w, h, 0.24), frameMat); f.position.set(x, y, 0); f.castShadow = true; door.add(f); }
  const cabin = new THREE.Group(); cabin.position.y = FLOOR; body.add(cabin);
  const cabinLight = new THREE.PointLight(0xFFD7A6, 7, 7, 1.6); cabinLight.position.set(0, 2.7, 0); cabin.add(cabinLight);

  // engine: square flame cones, a hot core and a glow on whatever is below
  const flame = new THREE.Group(); body.add(flame);
  const flameOut = new THREE.Mesh(new THREE.ConeGeometry(1.15, 4.2, 4, 1, true), new THREE.MeshBasicMaterial({ color: new THREE.Color(2.4, 1.0, 0.32), transparent: true, opacity: 0.8, blending: THREE.AdditiveBlending, depthWrite: false, side: THREE.DoubleSide, fog: false }));
  flameOut.rotation.set(Math.PI, Math.PI / 4, 0); flameOut.position.y = -2.1;
  const flameIn = new THREE.Mesh(new THREE.ConeGeometry(0.6, 2.4, 4, 1, true), new THREE.MeshBasicMaterial({ color: new THREE.Color(3, 2.5, 1.4), transparent: true, opacity: 0.95, blending: THREE.AdditiveBlending, depthWrite: false, side: THREE.DoubleSide, fog: false }));
  flameIn.rotation.set(Math.PI, Math.PI / 4, 0); flameIn.position.y = -1.2;
  flame.add(flameOut, flameIn); flame.visible = false;
  const engineLight = new THREE.PointLight(0xFF8A3A, 0, 18, 1.5); engineLight.position.y = -0.6; body.add(engineLight);

  // smoke: chunky cubes that billow out over the pad and trail behind in the air
  const SMOKE = 180;
  const smoke = new THREE.InstancedMesh(new THREE.BoxGeometry(1, 1, 1), new THREE.MeshLambertMaterial({ color: 0xffffff }), SMOKE);
  smoke.frustumCulled = false; smoke.instanceMatrix.setUsage(THREE.DynamicDrawUsage); scene.add(smoke);
  const puffs = Array.from({ length: SMOKE }, () => ({ life: 0, age: 1, p: V(), v: V(), s: 1, r: 0 }));
  let puffNext = 0, puffAcc = 0; const smokeCol = new THREE.Color();
  const dummy = new THREE.Object3D(), zero = new THREE.Matrix4().makeScale(0, 0, 0);
  for (let i = 0; i < SMOKE; i++) { smoke.setMatrixAt(i, zero); smoke.setColorAt(i, new THREE.Color(0.9, 0.88, 0.86)); }
  function puff(at, vel, size, life) {
    const i = puffNext, q = puffs[i]; puffNext = (puffNext + 1) % SMOKE;
    q.p.copy(at); q.v.copy(vel); q.s = size; q.life = life; q.age = 0; q.r = Math.random() * TAU;
    const g = 0.78 + Math.random() * 0.18; smoke.setColorAt(i, smokeCol.setRGB(g, g * 0.98, g * 0.96));
    smoke.instanceColor.needsUpdate = true;
  }

  // space: the crescent, the Sun and their glows ride along at a fixed distance from the camera
  const moonTex = moonTexture(), sunTex = sunTexture();
  const spaceMat = (map, col, add) => new THREE.MeshBasicMaterial({ map, color: col, transparent: true, depthWrite: false, fog: false, toneMapped: !add, blending: add ? THREE.AdditiveBlending : THREE.NormalBlending });
  const moon = new THREE.Mesh(new THREE.PlaneGeometry(250, 250), spaceMat(moonTex, new THREE.Color(1.15, 1.15, 1.2), false));
  const moonGlow = new THREE.Mesh(new THREE.PlaneGeometry(620, 620), spaceMat(glowTexture([[0, 'rgba(190,210,255,0.35)'], [0.35, 'rgba(150,175,235,0.12)'], [1, 'rgba(0,0,0,0)']]), new THREE.Color(1, 1, 1), true));
  const sunDisc = new THREE.Mesh(new THREE.PlaneGeometry(230, 230), spaceMat(sunTex, new THREE.Color(2.6, 2.3, 1.9), true));
  const sunGlow = new THREE.Mesh(new THREE.PlaneGeometry(1100, 1100), spaceMat(glowTexture([[0, 'rgba(255,214,140,0.9)'], [0.2, 'rgba(255,170,80,0.38)'], [0.5, 'rgba(255,120,50,0.1)'], [1, 'rgba(0,0,0,0)']]), new THREE.Color(1, 1, 1), true));
  for (const m of [moonGlow, moon, sunGlow, sunDisc]) { m.visible = false; m.frustumCulled = false; scene.add(m); }
  moonGlow.renderOrder = -6; moon.renderOrder = -5; sunGlow.renderOrder = -6; sunDisc.renderOrder = -5;

  // dizzy birds (and a star) for whoever is on the floor
  const birdTex = BIRD.map(birdTexture), starTex = starTexture();
  const halo = party.map(() => {
    const g = new THREE.Group(); cabin.add(g); g.visible = false;
    const birds = [0, 1, 2].map(() => { const s = new THREE.Sprite(new THREE.SpriteMaterial({ map: birdTex[0], transparent: true, depthWrite: false, fog: false })); s.scale.set(0.42, 0.28, 1); g.add(s); return s; });
    const star = new THREE.Sprite(new THREE.SpriteMaterial({ map: starTex, transparent: true, depthWrite: false, fog: false })); star.scale.set(0.12, 0.12, 1); g.add(star);
    return { g, birds, star, amt: 0 };
  });
  function ensureHalo() {
    while (halo.length < party.length) {
      const g = new THREE.Group(); cabin.add(g); g.visible = false;
      const birds = [0, 1, 2].map(() => { const s = new THREE.Sprite(new THREE.SpriteMaterial({ map: birdTex[0], transparent: true, depthWrite: false, fog: false })); s.scale.set(0.42, 0.28, 1); g.add(s); return s; });
      const star = new THREE.Sprite(new THREE.SpriteMaterial({ map: starTex, transparent: true, depthWrite: false, fog: false })); star.scale.set(0.12, 0.12, 1); g.add(star);
      halo.push({ g, birds, star, amt: 0 });
    }
  }

  // ---------------------------------------------------------------- directions

  pad.updateMatrixWorld(true);
  const padW = (x, y, z, out = V()) => pad.localToWorld(out.set(x, y, z));
  const padPos = pad.position.clone();
  const LAUNCH_CAM = padW(-9, 3.2, 19.5);
  const u = LAUNCH_CAM.clone().sub(padPos).setY(0).normalize();     // from the rocket towards where we watch the launch
  const side = V().crossVectors(UP, u).normalize();
  const MOON = u.clone().multiplyScalar(-0.8).addScaledVector(UP, 0.52).addScaledVector(side, 0.55).normalize();
  const SUN = u.clone().multiplyScalar(-0.8).addScaledVector(UP, 0.42).addScaledVector(side, -0.55).normalize();
  const az0 = Math.atan2(-SUN.x, -SUN.z);

  // ---------------------------------------------------------------- state

  let spinS = -1, state = 'pad', t0 = 0, liftT = 0, spinW = 0, h = 0, throttle = 0, shake = 0;
  let camFromP = V(), camFromL = V();
  const recs = [];
  let lastBeat = '', splatted = new Set(), thudded = new Set(), tweetT = 0;
  const tmp = V(), tmp2 = V(), cPos = V(), cLook = V(), aPos = V(), aLook = V();

  function liftoff(now) {
    if (state !== 'pad') return;
    ensureHalo();
    state = 'board'; t0 = now;
    camFromP.copy(camera.position); camFromL.copy(camera.position).add(tmp.set(0, 0, -10).applyQuaternion(camera.quaternion));
    recs.length = 0;
    const n = party.length;
    // spots between the pillars, away from the door (angle 0); where each one ends up lying is set apart so nobody overlaps
    const angles = n === 1 ? [1.57] : n === 2 ? [1.2, 1.95] : n === 3 ? [1.2, 1.95, -1.57] : [1.2, 1.95, -1.2, -1.95];
    const lies = n === 1 ? [1.57] : n === 2 ? [0.75, 2.4] : n === 3 ? [0.6, 2.25, -1.57] : [0.6, 2.25, -0.6, -2.25];
    rocket.updateMatrixWorld(true);
    const order = party.map((m, i) => i).sort((a, b) => party[b].player.root.position.x - party[a].player.root.position.x);
    order.forEach((mi, k) => {
      const m = party[mi], pl = m.player;
      pl.manual = true;
      cabin.attach(pl.root);
      pl.root.rotation.order = 'YXZ';
      const start = pl.root.position.clone();
      const wp = cabin.worldToLocal(V(6.2, 0, -1.6));
      const pts = [start, wp, V(0, -FLOOR, 5.4), V(0, 0, 2.75), V(0, 0, 1.4), V(Math.sin(angles[k]) * SPOT_R, 0, Math.cos(angles[k]) * SPOT_R)];
      const speeds = [3.4, 3.2, 1.9, 2.1, 1.8];
      const segs = []; let tt = 0;
      for (let i = 0; i < pts.length - 1; i++) { const d = pts[i].distanceTo(pts[i + 1]); const dur = d / speeds[i]; segs.push({ a: pts[i], b: pts[i + 1], t0: tt, dur, d }); tt += dur; }
      const sp = pts[pts.length - 1];
      const arc = new THREE.CatmullRomCurve3([start.clone().add(V(0, 1.6, 0)), start.clone().lerp(V(0, 0, 2.8), 0.5).add(V(0, 4.5, 0)), V(0, 1.3, 2.9), V(0, 1.0, 1.6), sp.clone().add(V(0, 0.15, 0))]);
      recs.push({ arc, from: start.clone(), m, pl, angle: angles[k], lie: lies[k], segs, dur: tt, start: 0.6 + k * 0.35, dist: 0, yaw: pl.root.rotation.y, arrived: false, thrown: false, idx: k });
    });
    splatted.clear(); thudded.clear();
    audio.cue('door');
  }

  function reset() {
    state = 'pad'; h = 0; throttle = 0; spinW = 0;
    rocket.position.copy(padPos); body.rotation.set(0, 0, 0);
    door.position.x = 0; flame.visible = false; engineLight.intensity = 0;
    for (const r of recs) {
      const pl = r.pl; scene.attach(pl.root);
      pl.manual = false; pl.root.rotation.set(0, pl.rotY, 0); pl.root.position.copy(pl.target);
      pl.model.scale.setScalar(S); if (pl.tag) pl.tag.visible = true;
    }
    for (const hl of halo) hl.g.visible = false;
    for (const p of pearls) p.visible = false; for (const q of sparks) q.sp.visible = false;
    recs.length = 0;
    for (const q of puffs) q.age = q.life = 0;
    for (let i = 0; i < SMOKE; i++) smoke.setMatrixAt(i, zero); smoke.instanceMatrix.needsUpdate = true;
    for (const m of [moonGlow, moon, sunGlow, sunDisc]) m.visible = false;
    skyU.space.value = 0; atmos.uniforms.uRays.value = 0.55;
    world.group.visible = true; clouds.mesh.visible = true;
    audio.epi({ active: false });
  }

  // ---------------------------------------------------------------- poses

  function basePose(pl) {
    const j = pl.j;
    for (const g of Object.values(j)) g.rotation.set(0, 0, 0);
    j.hips.position.y = 12; pl.model.scale.setScalar(S); pl.model.position.set(0, 0, 0);
    pl.root.rotation.x = 0; pl.root.rotation.z = 0;
  }
  function idle(pl, t, amt = 1) {
    const j = pl.j, ph = t + pl.seed;
    j.rArm.rotation.z = -0.06 - Math.sin(ph * 1.4) * 0.03 * amt; j.lArm.rotation.z = 0.06 + Math.sin(ph * 1.4) * 0.03 * amt;
    j.head.rotation.y = Math.sin(ph * 0.5) * 0.35 * amt; j.head.rotation.x = -0.12 + Math.sin(ph * 0.7) * 0.05;
  }
  function walk(pl, phase, amt = 1) {
    const j = pl.j, s = Math.sin(phase);
    j.rLeg.rotation.x = s * 0.7 * amt; j.lLeg.rotation.x = -s * 0.7 * amt;
    j.rArm.rotation.x = -s * 0.55 * amt; j.lArm.rotation.x = s * 0.55 * amt;
    j.rArm.rotation.z = -0.05; j.lArm.rotation.z = 0.05;
    return Math.abs(Math.cos(phase)) * 0.05 * amt;
  }
  const angDiff = (a, b) => Math.atan2(Math.sin(b - a), Math.cos(b - a));
  function face(r, target, k) { r.yaw += angDiff(r.yaw, target) * k; r.pl.root.rotation.y = r.yaw; }

  // walking up into the rocket
  // ender pearls: a pixel pearl sprite per member, and purple teleport sparkles
  const pearlTex = (() => {
    const c = canvas(6, 6), x = c.getContext('2d');
    const px = ['..aa..', '.abba.', 'abccba', 'abccba', '.abba.', '..aa..'], col = { a: '#0B3B36', b: '#1F7A6A', c: '#7FE3C8' };
    px.forEach((row, j) => [...row].forEach((ch, i) => { if (col[ch]) { x.fillStyle = col[ch]; x.fillRect(i, j, 1, 1); } }));
    return pixTex(c);
  })();
  const pearls = [];
  const pearlFor = r => { if (!r.pearl) { r.pearl = new THREE.Sprite(new THREE.SpriteMaterial({ map: pearlTex, transparent: true, depthWrite: false, fog: false })); r.pearl.scale.setScalar(0.24); cabin.add(r.pearl); pearls.push(r.pearl); } return r.pearl; };
  const sparkMat = new THREE.SpriteMaterial({ color: new THREE.Color(1.6, 0.5, 2.4), transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, fog: false });
  const sparks = Array.from({ length: 90 }, () => { const sp = new THREE.Sprite(sparkMat); sp.visible = false; cabin.add(sp); return { sp, v: V(), age: 1, life: 0 }; });
  let sparkNext = 0;
  function poof(at) {
    for (let i = 0; i < 18; i++) {
      const q = sparks[sparkNext]; sparkNext = (sparkNext + 1) % sparks.length;
      q.sp.position.copy(at).add(V((Math.random() - 0.5) * 0.6, Math.random() * 1.9, (Math.random() - 0.5) * 0.6));
      q.v.set((Math.random() - 0.5) * 1.2, (Math.random() - 0.3) * 1.4, (Math.random() - 0.5) * 1.2);
      q.age = 0; q.life = 0.5 + Math.random() * 0.5; q.sp.visible = true;
    }
  }
  function updateSparks(dt) {
    for (const q of sparks) {
      if (!q.sp.visible) continue;
      q.age += dt; if (q.age >= q.life) { q.sp.visible = false; continue; }
      q.sp.position.addScaledVector(q.v, dt); q.v.multiplyScalar(Math.exp(-dt * 2));
      q.sp.scale.setScalar(0.09 * (1 - q.age / q.life));
    }
  }

  // boarding: wind up, throw an ender pearl through the open door, then teleport to your spot
  const THROW = 0.32, LAND = 1.0;
  function board(r, now, dt) {
    const pl = r.pl, root = pl.root, j = pl.j;
    basePose(pl);
    const e = now - t0 - r.start;
    const pearl = pearlFor(r);
    if (e >= LAND) {
      if (!r.arrived) { r.arrived = true; poof(r.from); poof(r.segs[r.segs.length - 1].b); pearl.visible = false; audio.cue('teleport'); if (pl.tag) pl.tag.visible = false; }
      root.position.copy(r.segs[r.segs.length - 1].b);
      face(r, r.angle, 1 - Math.exp(-dt * 6)); idle(pl, now);
      const pop = Math.max(0, 1 - (e - LAND) / 0.25); pl.model.scale.set(S * (1 - pop * 0.3), S * (1 + pop * 0.2), S * (1 - pop * 0.3));
      return;
    }
    root.position.copy(r.from);
    face(r, Math.atan2(-r.from.x, 2.8 - r.from.z), 1 - Math.exp(-dt * 12));
    if (e <= 0) { idle(pl, now); pearl.visible = false; return; }
    // right arm: back over the shoulder, then whip forward
    const w = clamp(e / THROW, 0, 1);
    j.rArm.rotation.x = e < THROW ? lerp(0, -2.9, easeIO(w)) : lerp(-2.9, -1.2, clamp((e - THROW) / 0.12, 0, 1));
    j.upper.rotation.y = e < THROW ? -0.3 * w : 0.25; j.head.rotation.x = -0.15;
    if (e >= THROW) {
      if (!r.thrown) { r.thrown = true; audio.cue('whoosh'); }
      pearl.visible = true;
      r.arc.getPoint(clamp((e - THROW) / (LAND - THROW), 0, 1), pearl.position);
    } else pearl.visible = false;
  }

  const out = V(), T = V(), feet = V();
  // inside, during the flight; u = this member's progress through the spin (0..1), -1 before it
  function ride(r, now, dt, u, rumble) {
    const pl = r.pl, j = pl.j, root = pl.root, a = r.angle;
    basePose(pl);
    out.set(Math.sin(a), 0, Math.cos(a));
    const la = r.lie; T.set(Math.cos(la), 0, -Math.sin(la));
    feet.set(Math.sin(la), 0, Math.cos(la)).multiplyScalar(1.5).addScaledVector(T, -0.94);
    const spot = tmp.copy(out).multiplyScalar(SPOT_R);
    let yaw = a, y = 0, bird = 0;
    root.position.copy(spot);
    if (u < 0.1) {
      idle(pl, now);
      const w = Math.max(0, u) / 0.1;
      j.upper.rotation.z = Math.sin(now * 6 + r.idx) * 0.12 * w;
      j.rArm.rotation.z -= 0.4 * w; j.lArm.rotation.z += 0.4 * w;
      if (rumble > 0) { root.position.x += (Math.random() - 0.5) * 0.02 * rumble; root.position.z += (Math.random() - 0.5) * 0.02 * rumble; j.rArm.rotation.z -= 0.25 * rumble; j.lArm.rotation.z += 0.25 * rumble; }
    } else if (u < 0.22) {
      // losing their balance: arms windmilling, feet scrambling, drifting outwards
      const k = (u - 0.1) / 0.12;
      root.position.copy(out).multiplyScalar(lerp(SPOT_R, 1.45, k * k));
      j.rArm.rotation.x = -now * 13; j.lArm.rotation.x = -now * 13 + Math.PI;
      j.rArm.rotation.z = -0.35; j.lArm.rotation.z = 0.35;
      j.upper.rotation.x = -0.25 + Math.sin(now * 9 + r.idx) * 0.15;
      j.upper.rotation.z = Math.sin(now * 7 + r.idx * 2) * 0.22;
      j.rLeg.rotation.x = Math.sin(now * 14) * 0.6; j.lLeg.rotation.x = -Math.sin(now * 14) * 0.6;
      j.head.rotation.z = Math.sin(now * 5) * 0.3;
      yaw = a + Math.sin(now * 6 + r.idx) * 0.5;
      y = Math.abs(Math.sin(now * 14)) * 0.05;
    } else if (u < 0.27) {
      // thrown at the glass
      const k = easeIn((u - 0.22) / 0.05);
      root.position.copy(out).multiplyScalar(lerp(1.45, 1.86, k));
      y = Math.sin(k * Math.PI) * 0.25 + k * 0.38;
      j.rArm.rotation.z = lerp(-0.4, -2.3, k); j.lArm.rotation.z = lerp(0.4, 2.3, k);
      j.rLeg.rotation.z = -0.35 * k; j.lLeg.rotation.z = 0.35 * k;
      pl.model.scale.set(S, S, S * lerp(1, 0.55, k));
    } else if (u < 0.52) {
      // splat: flattened against the glass, limbs spread, sliding slowly down
      const k = (u - 0.27) / 0.25;
      if (!splatted.has(r.idx)) { splatted.add(r.idx); audio.cue('splat'); }
      root.position.copy(out).multiplyScalar(1.86);
      const hit = Math.max(0, 1 - k / 0.08);
      y = 0.38 * Math.pow(1 - k, 1.6);
      const q = Math.sin(now * 30 + r.idx) * 0.015;
      pl.model.scale.set(S * (1.16 + hit * 0.14 + q), S * (1.03 - hit * 0.06), S * (0.5 - hit * 0.08));
      j.rArm.rotation.z = -2.3 + Math.sin(now * 3) * 0.05; j.lArm.rotation.z = 2.3 - Math.sin(now * 3.2) * 0.05;
      j.rLeg.rotation.z = -0.38; j.lLeg.rotation.z = 0.38;
      j.head.rotation.z = Math.sin(r.idx * 2.1) * 0.12;
    } else if (u < 0.6) {
      // peel off and topple over backwards
      const k = (u - 0.52) / 0.08;
      const k1 = sm(0, 0.4, k), k2 = easeIn(clamp((k - 0.4) / 0.6, 0, 1));
      root.position.copy(out).multiplyScalar(1.86).lerp(feet, k1);
      yaw = a + angDiff(a, r.lie - Math.PI / 2) * k1;
      pl.model.scale.set(S * lerp(1.16, 1, k1), S, S * lerp(0.5, 1, k1));
      root.rotation.x = -Math.PI / 2 * k2;
      y = 0.135 * k2;
      j.rArm.rotation.z = lerp(-2.3, -2.8, k2); j.lArm.rotation.z = lerp(2.3, 2.8, k2);
      if (k2 > 0.95 && !thudded.has(r.idx)) { thudded.add(r.idx); audio.cue('thud'); }
    } else if (u < 0.86) {
      // flat on the floor, seeing birds
      root.position.copy(feet); yaw = r.lie - Math.PI / 2;
      root.rotation.x = -Math.PI / 2; y = 0.135;
      j.rArm.rotation.z = -0.55; j.lArm.rotation.z = 0.55;
      const tw = Math.max(0, Math.sin(now * 1.3 + r.idx * 2)) ** 8;
      j.rLeg.rotation.x = Math.sin(now * 24) * 0.25 * tw; j.lArm.rotation.x = Math.sin(now * 20) * 0.2 * tw;
      j.head.rotation.y = Math.sin(now * 2.2 + r.idx) * 0.35;
      bird = sm(0.6, 0.64, u) * (1 - sm(0.82, 0.86, u));
    } else if (u < 1) {
      // back up, a bit wobbly
      const k = (u - 0.86) / 0.14;
      const k1 = easeIO(clamp(k / 0.5, 0, 1)), k2 = sm(0.5, 1, k);
      root.position.copy(feet).lerp(spot, k2);
      yaw = a + angDiff(a, r.lie - Math.PI / 2) * (1 - k2);
      root.rotation.x = -Math.PI / 2 * (1 - k1);
      y = 0.135 * (1 - k1);
      j.upper.rotation.z = Math.sin(now * 6 + r.idx) * 0.25 * (1 - k2 * 0.6);
      j.head.rotation.z = Math.sin(now * 4) * 0.2;
      j.rArm.rotation.z = -0.5; j.lArm.rotation.z = 0.5;
      if (k2 > 0 && k2 < 1) root.position.y += walk(pl, now * 7, 0.6);
    } else {
      idle(pl, now);
      j.upper.rotation.z = Math.sin(now * 3 + r.idx) * 0.06;
    }
    root.position.y += y;
    if (u < 0) r.yaw += angDiff(r.yaw, yaw) * (1 - Math.exp(-dt * 5)); else r.yaw = yaw;
    root.rotation.y = r.yaw;
    return bird;
  }

  const headP = V();
  function updateHalo(i, r, amt, now) {
    const hl = halo[i]; if (!hl) return;
    hl.amt = amt;
    hl.g.visible = amt > 0.01;
    if (!hl.g.visible) return;
    r.pl.root.updateMatrixWorld(true);
    r.pl.j.head.localToWorld(headP.set(0, 4, 0)); cabin.worldToLocal(headP);
    hl.g.position.copy(headP); hl.g.position.y += 0.42;
    const sc = amt;
    hl.birds.forEach((b, k) => {
      const a = now * 3.1 + k * TAU / 3;
      b.position.set(Math.cos(a) * 0.44, Math.sin(now * 6 + k) * 0.05, Math.sin(a) * 0.44);
      b.material.map = birdTex[Math.floor(now * 8 + k) % 2];
      b.scale.set(0.42 * sc * (Math.sin(a) > 0 ? -1 : 1), 0.28 * sc, 1);
    });
    const sa = -now * 2.3;
    hl.star.position.set(Math.cos(sa) * 0.3, 0.08, Math.sin(sa) * 0.3); hl.star.scale.setScalar(0.16 * sc);
    if (amt > 0.5 && now > tweetT) { tweetT = now + 0.45 + Math.random() * 0.5; audio.cue('tweet'); }
  }

  // ---------------------------------------------------------------- cameras

  const C = V(), Cc = V();
  const right = V();
  function aimShot(dir, dist, sideOff, down, shift, outP, outL) {
    right.crossVectors(dir, UP).normalize();
    outP.copy(C).addScaledVector(dir, -dist).addScaledVector(right, -sideOff).addScaledVector(UP, -down);
    outL.copy(outP).addScaledVector(dir, 50).addScaledVector(right, -shift);
  }
  function hoverShot(outP, outL) {
    outP.copy(C).addScaledVector(u, 16).addScaledVector(UP, -4).addScaledVector(side, 2);
    outL.copy(C).addScaledVector(UP, 1.2);
  }
  function spinShot(outP, outL) {
    const az = az0 + spinW, r = mobile ? 13 : 10;
    tmp2.set(Math.sin(az), 0, Math.cos(az));
    // down at floor level while they're lying there, so you see them side on with the birds over their heads
    const lie = sm(0.55, 0.62, spinS) * (1 - sm(0.86, 0.93, spinS));
    outP.copy(Cc).addScaledVector(tmp2, r - lie * 2.8).addScaledVector(UP, 0.7 - lie * 0.95);
    right.crossVectors(tmp2.clone().negate(), UP).normalize();
    outL.copy(Cc).addScaledVector(UP, (mobile ? 1.2 : -0.1) - lie * 0.75).addScaledVector(right, mobile ? 0 : -3.4);
  }
  // how far the rocket has turned (against the camera) through the spin: it turns to show the front pair pressed
  // to the glass, then the back pair, then slowly round while everyone lies on the floor
  function relAt(x) {
    const n = recs.length; if (!n) return 0;
    const base = az0 - yaw, front = base - (n === 1 ? recs[0].angle : (recs[0].angle + recs[1].angle) / 2), back = n < 3 ? front : base - (n === 3 ? recs[2].angle : (recs[2].angle + recs[3].angle) / 2);
    const keys = [[0, 0], [0.16, front], [n > 2 ? 0.34 : 0.5, front]];
    if (n > 2) keys.push([0.42, back], [0.54, back]);
    for (let i = 1; i < keys.length; i++) { const p = keys[i - 1][1]; keys[i][1] = p + angDiff(p, keys[i][1]); }
    const last = keys[keys.length - 1][1];
    keys.push([0.62, last + 0.6], [0.86, last + 0.6 + Math.PI], [1, last + 0.8 + Math.PI]);
    let i = 1; while (i < keys.length - 1 && x > keys[i][0]) i++;
    const [t0, a0] = keys[i - 1], [t1, a1] = keys[i];
    return lerp(a0, a1, easeIO(clamp((x - t0) / (t1 - t0), 0, 1)));
  }
  const blend = (p, l, p2, l2, w) => { p.lerp(p2, w); l.lerp(l2, w); };

  // ---------------------------------------------------------------- frame

  const sunCol = new THREE.Color();
  function update(dt, now, F) {
    const res = { cam: false, ready: false, count: null, moon: 0, sun: 0, card: -1, cta: false, shake: 0, away: state !== 'pad', flying: false };
    if (state === 'pad') return res;
    const e = now - t0;
    let doorOpen = 0, rumble = 0;
    C.copy(rocket.position).addScaledVector(UP, 5.5);

    // boarding, countdown and the launch run on their own clock
    const boarded = recs.every(r => r.arrived);
    if (state === 'board') {
      doorOpen = sm(0.1, 0.6, e);
      if (boarded) { state = 'close'; t0 = now; audio.cue('door'); }
    }
    if (state === 'close') { doorOpen = 1 - sm(0, 0.7, e); if (e > 0.8) { state = 'count'; t0 = now; } }
    if (state === 'count') {
      const n = Math.floor(e);
      res.count = n < 3 ? String(3 - n) : 'LIFTOFF';
      const beat = res.count; if (beat !== lastBeat) { lastBeat = beat; audio.cue(beat === 'LIFTOFF' ? 'go' : 'beep'); if (beat === '1') audio.cue('ignite'); }
      throttle = sm(2, 3, e) * 0.55; rumble = throttle;
      if (e > 3.9) { state = 'lift'; t0 = now; liftT = 0; }
    }
    if (state === 'lift') {
      res.count = e < 0.9 ? 'LIFTOFF' : null;
      liftT = e;
      h = HOVER * (1 - Math.cos(Math.PI * clamp(e / 5.5, 0, 1))) / 2;
      throttle = 1 - 0.25 * sm(4.5, 5.5, e); rumble = 1 - sm(2, 5, e) * 0.7;
      if (e > 5.6) { state = 'air'; }
    }
    if (state === 'air') {
      res.ready = true; res.flying = true;
      h = HOVER + 560 * Math.pow(clamp(F / FQ.space, 0, 1), 1.8) + 520 * Math.max(0, F - FQ.space);
      throttle = F < 0.01 ? 0.72 : F < FQ.space ? 1 : F < FQ.spin[0] ? 0.6 : F < FQ.end ? 0.3 : 0.85;
      rumble = F < FQ.space ? 0.4 * sm(0, 0.03, F) : 0;
    }
    if (state !== 'air') res.flying = false;
    rocket.position.y = PAD_TOP + h;
    door.position.x = doorOpen * 1.05;
    C.copy(rocket.position).addScaledVector(UP, 5.5);
    Cc.copy(rocket.position).addScaledVector(UP, FLOOR + 1.35);

    // spin: the relative turn follows the scroll, the whirl against the stars runs on time
    const sL = state === 'air' ? (F - FQ.spin[0]) / (FQ.spin[1] - FQ.spin[0]) : -1; spinS = sL;
    const whirl = reduceMotion ? 0 : 1.5 * sm(0, 0.12, sL) * (1 - sm(0.48, 0.58, sL));
    if (sL < -0.05) spinW = 0; else spinW += whirl * dt;
    const rel = relAt(clamp(sL, 0, 1));
    body.rotation.y = rel + spinW;
    body.rotation.z = Math.sin(now * 1.7) * 0.012 * throttle + Math.sin(now * 2.3) * 0.04 * whirl / 1.5;
    rocket.updateMatrixWorld(true);

    // the party
    recs.forEach((r, i) => {
      let bird = 0;
      if (state === 'board' && !r.arrived) board(r, now, dt);
      else bird = ride(r, now, dt, sL - i * 0.025, state === 'count' || state === 'lift' ? rumble : 0);
      updateHalo(party.indexOf(r.m), r, bird, now);
    });

    updateSparks(dt);
    // engine, flame, smoke
    flame.visible = throttle > 0.02;
    const fl = throttle * (0.86 + Math.random() * 0.28);
    flame.scale.set(0.8 + 0.25 * throttle, fl * (h > 0.2 ? 1.25 : 0.9), 0.8 + 0.25 * throttle);
    engineLight.intensity = throttle * 26 * (0.85 + Math.random() * 0.3);
    const nozzle = tmp.set(0, -0.3, 0); body.localToWorld(nozzle);
    if (throttle > 0.05 && nozzle.y < 220) {
      puffAcc += dt * (h < 10 ? 70 : 26) * throttle;
      while (puffAcc > 1) {
        puffAcc -= 1;
        if (h < 10) {
          const a = Math.random() * TAU, sp = 3 + Math.random() * 5;
          puff(V(nozzle.x, PAD_TOP + 0.4, nozzle.z), V(Math.cos(a) * sp, 0.3 + Math.random() * 1.2, Math.sin(a) * sp), 0.7 + Math.random() * 0.8, 2.4 + Math.random() * 1.6);
        } else puff(nozzle.clone().add(V((Math.random() - 0.5) * 1.2, -1.5 - Math.random() * 2, (Math.random() - 0.5) * 1.2)), V((Math.random() - 0.5) * 1.5, -2 - Math.random() * 2, (Math.random() - 0.5) * 1.5), 1 + Math.random() * 1.2, 3 + Math.random() * 2);
      }
    }
    for (let i = 0; i < SMOKE; i++) {
      const q = puffs[i];
      if (q.age >= q.life) { if (q.life) { smoke.setMatrixAt(i, zero); q.life = 0; } continue; }
      q.age += dt; q.p.addScaledVector(q.v, dt); q.v.multiplyScalar(Math.exp(-dt * 1.1)); q.v.y += dt * 0.35;
      const k = q.age / q.life, sz = q.s * (1 + k * 2.6) * Math.min(1, (1 - k) * 4) * Math.min(1, q.age * 6);
      dummy.position.copy(q.p); dummy.rotation.set(q.r, q.r * 1.3, 0); dummy.scale.setScalar(Math.max(0.001, sz)); dummy.updateMatrix();
      smoke.setMatrixAt(i, dummy.matrix);
    }
    smoke.instanceMatrix.needsUpdate = true;

    // cameras
    if (state === 'board' || state === 'close') {
      aPos.set(-4.5, 3.6, 8.5); aLook.set(3.8, 2.2, -5);
      const w = easeIO(clamp(e / 0.9, 0, 1));
      cPos.lerpVectors(camFromP, aPos, state === 'board' ? w : 1); cLook.lerpVectors(camFromL, aLook, state === 'board' ? w : 1);
    } else if (state === 'count') {
      cPos.set(-4.5, 3.6, 8.5); cLook.set(3.8, 2.2, -5);
      aPos.copy(LAUNCH_CAM); aLook.copy(C);
      blend(cPos, cLook, aPos, aLook, easeIO(clamp(e / 2.2, 0, 1)));
    } else if (state === 'lift') {
      cPos.copy(LAUNCH_CAM); cPos.y += Math.max(0, h - 3) * 0.72; cLook.copy(C).addScaledVector(UP, 1);
      hoverShot(aPos, aLook); blend(cPos, cLook, aPos, aLook, sm(3, 5.6, e));
    } else {
      hoverShot(cPos, cLook);
      aimShot(MOON, mobile ? 40 : 34, mobile ? 6 : 7, 5, mobile ? 2 : 12, aPos, aLook); blend(cPos, cLook, aPos, aLook, sm(0.06, 0.27, F));
      aimShot(SUN, mobile ? 40 : 34, mobile ? 6 : 7, 5, mobile ? 2 : 12, aPos, aLook); blend(cPos, cLook, aPos, aLook, sm(0.41, 0.5, F));
      spinShot(aPos, aLook); blend(cPos, cLook, aPos, aLook, sm(0.555, 0.615, F));
      aimShot(SUN, 30, mobile ? 0 : 7, 4, mobile ? 0 : 10, aPos, aLook); blend(cPos, cLook, aPos, aLook, sm(0.935, 0.985, F));
    }
    camera.position.copy(cPos); camera.up.set(0, 1, 0); camera.lookAt(cLook);
    res.cam = true;
    shake = (state === 'count' ? throttle * 0.5 : state === 'lift' ? rumble * 0.9 : state === 'air' ? rumble * 0.5 + whirl * 0.06 : 0);
    res.shake = shake;

    // sky: up through the clouds into space
    const alt = camera.position.y;
    const sp = sm(140, 380, alt);
    skyU.space.value = sp;
    const A = atmos.uniforms;
    A.uMist.value *= 1 - sm(40, 120, alt);
    A.uRays.value = 0.55 * (1 - sm(100, 200, alt));
    A.uAmb.value.multiplyScalar(1 - sp * 0.92); A.uHor.value.multiplyScalar(1 - sp * 0.95);
    world.group.visible = alt < 330; clouds.mesh.visible = alt < 460;
    // light: the lobby sun swings round to the Sun we fly to
    tmp2.copy(sun.position).normalize().lerp(SUN, sp).normalize();
    sun.target.position.copy(rocket.position);
    sun.position.copy(rocket.position).addScaledVector(tmp2, 160);
    const sc = sun.shadow.camera;
    if (sc.right !== 14) { sc.left = -14; sc.right = 14; sc.top = 14; sc.bottom = -14; sc.updateProjectionMatrix(); }
    sunCol.setRGB(1, 0.9, 0.76);
    sun.color.lerp(sunCol, sp); sun.intensity = lerp(sun.intensity, 3.4, sp);
    hemi.intensity = lerp(hemi.intensity, 0.55, sp); hemi.color.lerp(sunCol.setRGB(0.55, 0.62, 0.85), sp);
    key.intensity = 0.9; key.position.copy(camera.position).addScaledVector(UP, 2); key.target.position.copy(Cc);
    cabinLight.intensity = 6 + 2 * sp;

    // the moon and the Sun
    const space = sp > 0.02;
    for (const m of [moonGlow, moon, sunGlow, sunDisc]) m.visible = space;
    if (space) {
      moon.position.copy(camera.position).addScaledVector(MOON, 900); moonGlow.position.copy(camera.position).addScaledVector(MOON, 905);
      sunDisc.position.copy(camera.position).addScaledVector(SUN, 900); sunGlow.position.copy(camera.position).addScaledVector(SUN, 905);
      for (const m of [moonGlow, moon, sunGlow, sunDisc]) m.lookAt(camera.position);
      moon.material.opacity = sp; moonGlow.material.opacity = sp;
      const sv = sp * sm(0.3, 0.44, F);
      sunDisc.material.opacity = sv; sunGlow.material.opacity = sv * (0.85 + Math.sin(now * 1.3) * 0.08);
    }

    // words and cards
    if (state === 'air') {
      res.moon = sm(FQ.moon[0], FQ.moon[0] + 0.03, F) * (1 - sm(FQ.moon[1] - 0.03, FQ.moon[1], F));
      res.sun = sm(FQ.sun[0], FQ.sun[0] + 0.03, F) * (1 - sm(FQ.sun[1] - 0.03, FQ.sun[1], F));
      if (sL >= 0.02 && sL < 0.985) res.card = Math.min(FEATURES - 1, Math.floor((sL - 0.02) / 0.965 * FEATURES));
      res.cta = F >= FQ.end;
      const beat = res.moon > 0.5 ? 'moon' : res.sun > 0.5 ? 'sun' : res.cta ? 'cta' : sL > 0 && sL < 1 ? 'spin' : '';
      if (beat !== lastBeat) { if (beat === 'moon') audio.cue('chime'); if (beat === 'sun') audio.cue('sunrise'); if (beat === 'spin') audio.cue('whoosh'); if (beat === 'cta') audio.cue('summit'); lastBeat = beat; }
    }

    audio.epi({ active: true, under: rumble * 0.9, speed: 25 * Math.max(rumble, throttle * 0.4), roar: throttle * (1 - sp * 0.85), void: sp * 0.7, rise: state === 'air' ? clamp(F / FQ.space, 0, 1) * (1 - sp) : 0 });
    return res;
  }

  return { liftoff, reset, update, get state() { return state; }, rocket, pad, MOON, SUN };
}
