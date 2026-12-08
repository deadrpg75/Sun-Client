// The cliff scene: Alex and her dog sit at the edge of the cliff watching the sun go down over the sea; Steve
// walks up from behind the camera, sits on her right and puts his arm around her back; the dog barks once at them, then goes
// back to the sunset. Everything is timed from start(t).
import * as THREE from 'three';
import { Player, loadSkin } from './player.js?v=9053ec3';
import { rng } from './world.js?v=9053ec3';
import { B_TOP, EDGE_Z } from './depths.js?v=9053ec3';

const S = 0.9375 / 16;
const clamp = (v, a, b) => Math.min(b, Math.max(a, v));
const sm = (a, b, x) => { const t = clamp((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t); };
const lerp = (a, b, t) => a + (b - a) * t;

// ---------------------------------------------------------------- fallback skins (used if the lookup fails)

function paintSkin(spec, slim) {
  const c = document.createElement('canvas'); c.width = c.height = 64;
  const x = c.getContext('2d'); const r = rng(spec.seed);
  const vary = h => { const n = parseInt(h.slice(1), 16), f = 1 + (r() - 0.5) * 0.12; const ch = s => clamp(Math.round(((n >> s) & 255) * f), 0, 255); return `rgb(${ch(16)},${ch(8)},${ch(0)})`; };
  const box = (u, v, w, h, d, paint) => {
    const faces = { top: [u + d, v, w, d], bottom: [u + d + w, v, w, d], right: [u, v + d, d, h], front: [u + d, v + d, w, h], left: [u + d + w, v + d, d, h], back: [u + 2 * d + w, v + d, w, h] };
    for (const [f, [X, Y, W, Hh]] of Object.entries(faces)) for (let j = 0; j < Hh; j++) for (let i = 0; i < W; i++) {
      const col = paint(f, i, j, W, Hh); if (col) { x.fillStyle = vary(col); x.fillRect(X + i, Y + j, 1, 1); }
    }
  };
  const { skin, hair, eye, shirt, shirt2, pants, shoe, longHair } = spec;
  box(0, 0, 8, 8, 8, (f, i, j) => {
    if (f === 'top') return hair;
    if (f === 'bottom') return skin;
    if (f === 'back') return hair;
    if (f === 'front') {
      if (j < 2 || (j === 2 && (i === 0 || i === 7))) return hair;
      if (longHair && (i === 0 || i === 7) && j < 7) return hair;
      if (j === 4 && (i === 1 || i === 6)) return '#FFFFFF';
      if (j === 4 && (i === 2 || i === 5)) return eye;
      if (j === 6 && i >= 3 && i <= 4) return longHair ? '#C77F6A' : '#6A4030';
      return skin;
    }
    if (j < (longHair ? 7 : 3) || (f === 'right' && i < 2) || (f === 'left' && i > 5)) return hair;
    return skin;
  });
  box(16, 16, 8, 12, 4, (f, i, j, W, Hh) => {
    if (f === 'top') return shirt;
    if (j >= Hh - 1) return shirt2;
    if (longHair && f === 'back' && j < 3) return hair;
    if (f === 'front' && j === 0 && i >= 3 && i <= 4) return skin;
    return shirt;
  });
  const aw = slim ? 3 : 4;
  const arm = (u, v) => box(u, v, aw, 12, 4, (f, i, j) => f === 'top' ? shirt : f === 'bottom' || j >= 4 ? skin : shirt);
  const leg = (u, v) => box(u, v, 4, 12, 4, (f, i, j) => f === 'top' ? pants : f === 'bottom' || j >= 10 ? shoe : pants);
  arm(40, 16); arm(32, 48); leg(0, 16); leg(16, 48);
  return { canvas: c, slim };
}
const STEVE = { seed: 3, skin: '#B4846D', hair: '#2B1E0D', eye: '#523D89', shirt: '#00A8A8', shirt2: '#008B8B', pants: '#3C3CA0', shoe: '#4A4A4A' };
const ALEX = { seed: 4, skin: '#F3C6A4', hair: '#E5832F', eye: '#3D8B3A', shirt: '#6DA353', shirt2: '#567F42', pants: '#6A4A2E', shoe: '#4B3423', longHair: true };

// ---------------------------------------------------------------- the dog (a tamed wolf, in pixels)

function furTexture(seed) {
  const c = document.createElement('canvas'); c.width = c.height = 8;
  const x = c.getContext('2d'); const r = rng(seed);
  for (let j = 0; j < 8; j++) for (let i = 0; i < 8; i++) { const v = 215 + Math.floor(r() * 40); x.fillStyle = `rgb(${v},${v - 4},${v - 9})`; x.fillRect(i, j, 1, 1); }
  const t = new THREE.CanvasTexture(c); t.magFilter = THREE.NearestFilter; t.minFilter = THREE.NearestFilter; t.generateMipmaps = false; t.colorSpace = THREE.SRGBColorSpace;
  return t;
}
function buildDog() {
  const fur = furTexture(12);
  const M = (hex, map = fur) => new THREE.MeshLambertMaterial({ color: hex, map, emissive: hex, emissiveIntensity: 0.06 });
  const white = M(0xf2ede8), shade = M(0xcfc6be), dark = M(0x2a2420, null), collar = M(0xd02a24, null), tongue = M(0xe87a86, null);
  const root = new THREE.Group();
  const scl = new THREE.Group(); scl.scale.setScalar(1 / 16 * 0.86); root.add(scl);
  const box = (parent, w, h, d, mat, x, y, z) => { const m = new THREE.Mesh(new THREE.BoxGeometry(w, h, d), mat); m.position.set(x, y, z); m.castShadow = m.receiveShadow = true; parent.add(m); return m; };
  // sitting: haunches on the ground, chest up, front legs straight
  const body = new THREE.Group(); body.position.set(0, 3, -2.5); body.rotation.x = -0.85; scl.add(body);
  box(body, 6, 6, 9, white, 0, 3, 3.5);
  box(body, 8, 7, 6, white, 0, 3.6, 8.2);                // mane
  for (const s of [-1, 1]) {
    box(scl, 2, 3, 6, shade, s * 2.6, 1.5, -1.2);        // folded hind legs
    box(scl, 2, 8, 2, white, s * 1.5, 4, 3.2);           // front legs
    box(scl, 2.2, 0.6, 2.2, shade, s * 1.5, 0.3, 3.4);   // paws
  }
  const neck = new THREE.Group(); neck.position.set(0, 11.6, 3.4); scl.add(neck);
  box(neck, 6.8, 1.4, 5, collar, 0, -1.6, -0.6);
  const head = new THREE.Group(); neck.add(head);
  box(head, 6, 6, 4, white, 0, 1.6, 0.6);
  box(head, 3, 3, 4, shade, 0, 0.1, 4.6);                // snout
  box(head, 1.4, 1, 1, dark, 0, 1.3, 6.6);               // nose
  const jaw = box(head, 2.6, 0.8, 3.2, tongue, 0, -1.3, 4.4); jaw.visible = false;
  for (const s of [-1, 1]) {
    box(head, 1, 1, 0.4, dark, s * 1.6, 2.4, 2.65);     // eyes
    const ear = box(head, 2, 2, 1, shade, s * 2, 5.4, -0.2); ear.userData.s = s;
  }
  const tail = new THREE.Group(); tail.position.set(0, 2.2, -5.6); scl.add(tail);
  box(tail, 2, 8, 2, white, 0, -3.6, -0.6).rotation.x = 0;
  tail.rotation.x = 1.25;
  return { root, head, neck, tail, jaw, body };
}

// ---------------------------------------------------------------- poses

function rest(j) { for (const g of Object.values(j)) g.rotation.set(0, 0, 0); j.hips.position.y = 12; }
function sitEdge(pl, t, seed, lean = 0) {
  const j = pl.j; rest(j);
  const sw = Math.sin(t * 1.3 + seed), sw2 = Math.sin(t * 1.3 + seed + 2.1);
  j.rLeg.rotation.x = -0.22 - sw * 0.16; j.lLeg.rotation.x = -0.22 - sw2 * 0.16;
  j.rLeg.rotation.z = 0.03; j.lLeg.rotation.z = -0.03;
  // hands resting on the edge beside the hips
  j.rArm.rotation.set(-0.35, 0, -0.16); j.lArm.rotation.set(-0.35, 0, 0.16);
  j.upper.rotation.x = 0.05 + Math.sin(t * 0.7 + seed) * 0.01;
  j.head.rotation.x = -0.06 + Math.sin(t * 0.5 + seed) * 0.03; j.head.rotation.y = Math.sin(t * 0.31 + seed) * 0.08;
}

export function createCast({ scene }) {
  const group = new THREE.Group(); group.visible = false; scene.add(group);
  const SEAT_Z = EDGE_Z + 0.04, HIP_Y = B_TOP + 0.03 - 12 * S;
  const ALEX_X = -171.7, STEVE_X = ALEX_X - 0.66,    // shoulder to shoulder
  DOG = new THREE.Vector3(ALEX_X + 0.82, B_TOP, EDGE_Z - 0.55);
  const START = new THREE.Vector3(STEVE_X - 2.4, B_TOP, EDGE_Z - 12.5);
  const STAND = new THREE.Vector3(STEVE_X, B_TOP, EDGE_Z - 0.5);

  const alex = new Player(), steve = new Player();
  alex.setSkin(paintSkin(ALEX, true)); steve.setSkin(paintSkin(STEVE, false));
  loadSkin('MHF_Alex').then(s => alex.setSkin(s)).catch(() => {});
  loadSkin('MHF_Steve').then(s => steve.setSkin(s)).catch(() => {});
  group.add(alex.root, steve.root);
  const dog = buildDog(); dog.root.position.copy(DOG); group.add(dog.root);

  let t0 = -1;          // sequence start (seconds), -1 = waiting
  const cues = new Set();
  const events = [];    // sounds / moments for the caller: [name, ...]
  const once = (name, cond) => { if (cond && !cues.has(name)) { cues.add(name); events.push(name); } };

  function start(t) { if (t0 < 0) t0 = t; }
  function reset() { t0 = -1; cues.clear(); }

  function update(t) {
    const u = t0 < 0 ? -1 : t - t0;
    // Alex: at the edge, legs swinging; leans onto Steve once his arm is round her
    const hug = sm(4.9, 5.9, u);
    sitEdge(alex, t, 0.4);
    alex.root.position.set(ALEX_X, HIP_Y, SEAT_Z); alex.root.rotation.y = 0;
    alex.j.head.rotation.z += 0.2 * hug; alex.j.upper.rotation.z += 0.06 * hug;
    alex.j.head.rotation.y = lerp(alex.j.head.rotation.y, -0.18, hug * 0.6);
    // her near hand comes off the edge into her lap as he sits, out of the way of his arm
    const lap = sm(3.6, 4.6, u);
    alex.j.rArm.rotation.set(lerp(-0.35, -0.85, lap), lerp(0, -0.12, lap), lerp(-0.16, 0.3, lap));
    // she glances back when he arrives
    const glance = sm(3.0, 3.6, u) * (1 - sm(4.4, 5.0, u));
    alex.j.head.rotation.y -= glance * 0.75; alex.j.head.rotation.x -= glance * 0.05;

    // Steve: hidden until the sequence starts, walks in from behind the camera, sits, arm around her
    steve.root.visible = u >= 0;
    const j = steve.j;
    if (u >= 0) {
      const W0 = 0.4, W1 = 3.5, S1 = 4.5;
      if (u < W1) {
        const k = sm(W0, W1, u) * 0.94 + clamp((u - W0) / (W1 - W0), 0, 1) * 0.06;
        steve.root.position.lerpVectors(START, STAND, k);
        const d = STAND.clone().sub(START);
        steve.root.rotation.y = Math.atan2(d.x, d.z) * (1 - sm(W1 - 0.5, W1, u));
        rest(j);
        const walking = u > W0 && u < W1 - 0.15 ? 1 : 0;
        const ph = (u - W0) * 7.4, amp = walking * (0.62 * sm(W0, W0 + 0.3, u));
        j.rLeg.rotation.x = Math.sin(ph) * amp; j.lLeg.rotation.x = -Math.sin(ph) * amp;
        j.rArm.rotation.x = -Math.sin(ph) * amp * 0.8; j.lArm.rotation.x = Math.sin(ph) * amp * 0.8;
        j.head.rotation.x = 0.08;
        steve.root.position.y += Math.abs(Math.sin(ph)) * 0.04 * walking;
        if (walking) { const step = Math.floor(ph / Math.PI); once('step' + step, true); }
      } else {
        // lowering himself onto the edge
        const s = sm(W1, S1, u);
        const pos = STAND.clone(); pos.z = lerp(STAND.z, SEAT_Z, s); pos.y = lerp(B_TOP, HIP_Y, s);
        steve.root.position.copy(pos); steve.root.rotation.y = 0;
        sitEdge(steve, t, 1.9);
        j.rLeg.rotation.x *= s; j.lLeg.rotation.x *= s;
        j.upper.rotation.x += Math.sin(s * Math.PI) * 0.25;
        j.rArm.rotation.x = lerp(0, -0.35, s); j.lArm.rotation.x = lerp(0, -0.35, s);
        j.lArm.rotation.z = lerp(0, -0.06, s);          // near hand tucked by his side, clear of hers
        once('sit', u > S1 - 0.3);
        // left arm up and round her shoulders: raised across her upper back, hand on her far shoulder
        const a = sm(4.9, 5.9, u), a1 = sm(4.9, 5.4, u), a2 = sm(5.2, 5.9, u);
        j.lArm.rotation.set(lerp(j.lArm.rotation.x, 0, a1), lerp(0, 0.42, a2), lerp(-0.06, 2.12, a));
        j.upper.rotation.z = -0.1 * a; j.head.rotation.z = -0.12 * a; j.head.rotation.y = lerp(j.head.rotation.y, 0.16, a);
      }
    }

    // the dog: tail going, ears twitching; turns to them, barks once, back to the sunset
    const look = sm(6.5, 6.85, u) * (1 - sm(7.85, 8.35, u));
    const barkT = u - 7.15, bark = barkT > 0 && barkT < 0.32 ? Math.sin(barkT / 0.32 * Math.PI) : 0;
    once('bark', barkT > 0);
    dog.neck.rotation.y = -0.4 - 1.05 * look; dog.neck.rotation.x = -0.12 * look;
    dog.head.rotation.x = -0.35 * bark + Math.sin(t * 0.8) * 0.03;
    dog.head.rotation.z = Math.sin(t * 0.6) * 0.03 * (1 - look);
    dog.jaw.visible = bark > 0.2;
    dog.root.position.y = DOG.y + bark * 0.05;
    dog.root.rotation.y = 0.42 - 0.1 * look;
    const wag = 1 + 2.5 * sm(6.4, 6.8, u) * (1 - sm(9.5, 11, u));
    dog.tail.rotation.z = Math.sin(t * (5 + 4 * (wag - 1))) * 0.35 * wag;
    dog.head.children.forEach(m => { if (m.userData.s) m.rotation.z = (Math.sin(t * 9) > 0.96 ? 0.25 : 0) * m.userData.s; });
    dog.body.rotation.x = -0.85 + Math.sin(t * 1.9) * 0.015;

    const out = events.splice(0);
    return { u, events: out, text: u > 8.9 };
  }
  // where the camera should look: between their heads
  const focus = new THREE.Vector3(ALEX_X - 0.5, B_TOP + 1.0, SEAT_Z);
  return { group, start, reset, update, focus, get started() { return t0 >= 0; } };
}
