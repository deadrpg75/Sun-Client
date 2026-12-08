import * as THREE from 'three';
import { buildWorld } from './world.js?v=69e24c3';
import { Player, loadSkin, solSkin, headIcon, EMOTES } from './player.js?v=69e24c3';
import { capture, download } from './photo.js?v=69e24c3';
import { createAtmosphere, CLOUD_BOTTOM, CLOUD_TOP } from './atmosphere.js?v=69e24c3';
import { createLeafFX } from './leaves.js?v=69e24c3';
import { createLens } from './lens.js?v=69e24c3';
import { createBlockClouds } from './clouds.js?v=69e24c3';
import { createAudio } from './audio.js?v=69e24c3';
import { createBeyond } from './beyond.js?v=69e24c3';

const clamp = (v, a, b) => Math.min(b, Math.max(a, v));
const smooth = (a, b, x) => { const t = clamp((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t); };
const easeIO = t => t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2;
const $ = s => document.querySelector(s);
const reduceMotion = matchMedia('(prefers-reduced-motion: reduce)').matches;

// ---------------------------------------------------------------- renderer

const canvas = $('#scene');
const renderer = new THREE.WebGLRenderer({ canvas, antialias: true, alpha: true, powerPreference: 'high-performance' });
const mobile = matchMedia('(max-width: 980px)').matches;
renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, mobile ? 1.5 : 2));
renderer.outputColorSpace = THREE.SRGBColorSpace;
renderer.shadowMap.enabled = true;
renderer.shadowMap.type = THREE.PCFSoftShadowMap;
renderer.toneMapping = THREE.ACESFilmicToneMapping;
renderer.toneMappingExposure = 1.15;

const scene = new THREE.Scene();
const camera = new THREE.PerspectiveCamera(50, 1, 0.1, 2000);

// ---------------------------------------------------------------- sky

const skyU = {
  sunDir: { value: new THREE.Vector3(0, 0, 1) }, zen: { value: new THREE.Vector3() }, hor: { value: new THREE.Vector3() },
  glowCol: { value: new THREE.Vector3() }, sunCol: { value: new THREE.Vector3() }, glowAmt: { value: 1 }, stars: { value: 1 },
};
const sky = new THREE.Mesh(new THREE.SphereGeometry(1500, 64, 32), new THREE.ShaderMaterial({
  uniforms: skyU, side: THREE.BackSide, depthWrite: false, depthTest: false, fog: false, toneMapped: false,
  vertexShader: `varying vec3 vDir; void main(){ vDir = position; gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0); }`,
  fragmentShader: `
    uniform vec3 sunDir, zen, hor, glowCol, sunCol; uniform float glowAmt, stars; varying vec3 vDir;
    float hash(vec3 p){ p = fract(p * 0.3183099 + 0.1); p *= 17.0; return fract(p.x * p.y * p.z * (p.x + p.y + p.z)); }
    void main(){
      vec3 d = normalize(vDir); float y = d.y;
      vec3 col = mix(hor, zen, pow(clamp(y, 0.0, 1.0), 0.45));
      if (y < 0.0) col = mix(hor, hor * 0.62, clamp(-y * 3.0, 0.0, 1.0));
      float g = max(dot(d, sunDir), 0.0);
      vec2 sh = normalize(sunDir.xz + 1e-5); float az = max(dot(normalize(d.xz + 1e-5), sh), 0.0);
      col += glowCol * glowAmt * (pow(g, 6.0) * 0.5 + pow(az, 3.0) * exp(-abs(y - sunDir.y * 0.4) * 7.0) * 0.45);
      col += sunCol * pow(g, 180.0) * 0.55;
      vec3 up = abs(sunDir.y) > 0.99 ? vec3(1.0, 0.0, 0.0) : vec3(0.0, 1.0, 0.0);
      vec3 tx = normalize(cross(up, sunDir)), ty = cross(sunDir, tx);
      float dd = dot(d, sunDir), m = 0.0;
      if (dd > 0.0 && y > -0.02) {
        vec2 q = vec2(dot(d, tx), dot(d, ty)) / dd;
        float s = 0.06, aa = fwidth(q.x) * 1.2;
        m = (1.0 - smoothstep(s - aa, s + aa, abs(q.x))) * (1.0 - smoothstep(s - aa, s + aa, abs(q.y)));
        float m2 = (1.0 - smoothstep(s * 0.62 - aa, s * 0.62 + aa, abs(q.x))) * (1.0 - smoothstep(s * 0.62 - aa, s * 0.62 + aa, abs(q.y)));
        col = mix(col, mix(sunCol, vec3(1.0, 0.97, 0.88), 0.55 + 0.4 * m2), m);
      }
      if (stars > 0.001 && y > 0.0) {
        vec3 cell = floor(d * 220.0); float h = hash(cell);
        col += vec3(step(0.9968, h) * stars * smoothstep(0.0, 0.3, y) * (0.55 + 0.45 * hash(cell + 3.0)));
      }
      vec3 lin = pow(max(col, 0.0), vec3(2.2)) + sunCol * m * 3.0;
      gl_FragColor = vec4(lin, 1.0);
    }`,
}));
sky.renderOrder = -10; sky.frustumCulled = false; scene.add(sky);

const STOPS = [
  [-0.20, '#060A1C', '#18204A', '#5E3462', 0.25, 1.0],
  [-0.07, '#121A44', '#55356A', '#E07558', 0.85, 0.65],
  [0.02, '#273874', '#EE8656', '#FFAA66', 1.0, 0.0],
  [0.14, '#5A8AD0', '#FFC197', '#FFD08A', 0.85, 0],
  [0.36, '#6CA4E4', '#FFE4C8', '#FFE2A8', 0.5, 0],
];
const rgb = h => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16) / 255);
function skyAt(e) {
  let i = 0; while (i < STOPS.length - 2 && e > STOPS[i + 1][0]) i++;
  const a = STOPS[i], b = STOPS[i + 1], t = clamp((e - a[0]) / (b[0] - a[0]), 0, 1);
  const m = k => { const x = rgb(a[k]), y = rgb(b[k]); return x.map((v, j) => v + (y[j] - v) * t); };
  return { zen: m(1), hor: m(2), glow: m(3), amt: a[4] + (b[4] - a[4]) * t, stars: a[5] + (b[5] - a[5]) * t };
}

// ---------------------------------------------------------------- lights + world

const hemi = new THREE.HemisphereLight(0xffffff, 0x4a3d32, 1);
const sun = new THREE.DirectionalLight(0xffffff, 3);
sun.castShadow = true;
sun.shadow.mapSize.set(4096, 4096);
sun.shadow.bias = -0.0004; sun.shadow.normalBias = 0.035;
Object.assign(sun.shadow.camera, { near: 1, far: 500 });
// lobby key light: soft, no shadows, from just above and beside the camera so the outfits read
const key = new THREE.DirectionalLight(0xfff1e2, 0);
scene.add(hemi, sun, sun.target, key, key.target);

// camera path: above the clouds facing the sun, down through them, through an old cherry, into the lobby
const V = a => new THREE.Vector3(...a);
const camPath = new THREE.CatmullRomCurve3([[-26, 132, -175], [-34, 66, -100], [-38, 22, -34], [-40, 20, 2], [-8, 24, 30], [2, 6.2, 16], [0.3, 1.4, 4.7]].map(V), false, 'centripetal');
const lookPath = new THREE.CatmullRomCurve3([[0, 96, 120], [-8, 30, 0], [14, 6, 40], [12, 4, -14], [0, -1, -8], [-2, 0.8, -3], [0, 0.95, 0]].map(V), false, 'centripetal');
// the last cherry stands right on the path: the camera dives through its crown into the lobby
let HERO_P = 0.9;
for (let q = 0.84; q < 1; q += 0.002) if (camPath.getPoint(q).z < 11.6) { HERO_P = q; break; }
const atmos = createAtmosphere(renderer, scene, camera, mobile);
const world = buildWorld({
  hero: camPath.getPoint(HERO_P), density: mobile ? 0.55 : 1, tile: mobile ? 512 : 768,
  aniso: renderer.capabilities.getMaxAnisotropy(), sunDir: atmos.uniforms.uSunDir, sunCol: atmos.uniforms.uSunCol,
});
scene.add(world.group);
const clouds = createBlockClouds({ bottom: CLOUD_BOTTOM, top: CLOUD_TOP, mobile });
scene.add(clouds.mesh);
const leafFX = createLeafFX(scene, world.atlas);
const lens = createLens($('#lens'), world.atlas);
const audio = createAudio();
let beyond = null;
const soundBtn = $('#sound');
const showSound = () => {
  soundBtn.classList.toggle('off', !audio.on);
  soundBtn.classList.toggle('waiting', audio.on && !audio.playing);
  soundBtn.setAttribute('aria-pressed', String(audio.on));
  soundBtn.setAttribute('aria-label', audio.on ? 'Turn sound off' : 'Turn sound on');
};
soundBtn.onclick = () => { if (audio.on && !audio.playing) audio.start(); else audio.toggle(); showSound(); };
addEventListener('pointerdown', () => setTimeout(showSound), true); addEventListener('keydown', () => setTimeout(showSound), true);
showSound();

// first visit: ask once whether to turn sound on (the click counts as the gesture browsers need)
const soundAsk = $('#soundAsk');
const askSeen = (() => { try { return localStorage.getItem('sunclient.soundAsked') === '1'; } catch { return true; } })();
const closeSoundAsk = () => {
  try { localStorage.setItem('sunclient.soundAsked', '1'); } catch {}
  soundAsk.classList.add('leaving');
  setTimeout(() => { soundAsk.hidden = true; }, 380);
};
if (!askSeen) {
  soundAsk.hidden = false;
  $('#soundYes').onclick = () => {
    if (!audio.on) audio.toggle(); else audio.start();
    showSound(); closeSoundAsk();
  };
  $('#soundNo').onclick = () => {
    if (audio.on) audio.toggle();
    showSound(); closeSoundAsk();
  };
} else soundAsk.hidden = true;
const toLin = a => a.map(v => Math.pow(v, 2.2));

const AZ = 0.35;
const sunDir = new THREE.Vector3();
const tmpColor = new THREE.Color();

function applySun(e, az = AZ) {
  sunDir.set(Math.sin(az) * Math.cos(e), Math.sin(e), Math.cos(az) * Math.cos(e));
  const s = skyAt(Math.sin(e));
  skyU.sunDir.value.copy(sunDir);
  skyU.zen.value.set(...s.zen); skyU.hor.value.set(...s.hor); skyU.glowCol.value.set(...s.glow);
  skyU.glowAmt.value = s.amt; skyU.stars.value = s.stars;
  const warm = smooth(-0.06, 0.32, e);
  const sc = [1, 0.54 + 0.4 * warm, 0.3 + 0.55 * warm];
  skyU.sunCol.value.set(...sc);
  const A = atmos.uniforms;
  A.uSunDir.value.copy(sunDir);
  const sl = toLin(sc), si = 1.7 * smooth(-0.04, 0.1, e);
  A.uSunCol.value.set(sl[0] * si, sl[1] * si, sl[2] * si);
  A.uAmb.value.set(...toLin(s.zen)); A.uHor.value.set(...toLin(s.hor.map((v, i) => v * 0.85 + s.zen[i] * 0.15)));
  sun.color.setRGB(sc[0], sc[1] * 0.95 + 0.05, sc[2] * 0.9 + 0.1, THREE.SRGBColorSpace);
  sun.intensity = 3.1 * smooth(-0.03, 0.14, e);
  hemi.color.setRGB(s.zen[0] * 0.5 + s.hor[0] * 0.5, s.zen[1] * 0.5 + s.hor[1] * 0.5, s.zen[2] * 0.5 + s.hor[2] * 0.5, THREE.SRGBColorSpace);
  hemi.intensity = 0.55 + 1.15 * smooth(-0.18, 0.3, e);
  tmpColor.setRGB(0.22 + s.hor[0] * 0.25, 0.48 + s.hor[1] * 0.15, 0.78, THREE.SRGBColorSpace);
  world.waterMat.color.copy(tmpColor);
}

// ---------------------------------------------------------------- camera path


let p = 0, pTarget = 0;
const scrollP = () => { const end = Math.min(document.getElementById('lobby').offsetTop, document.documentElement.scrollHeight - innerHeight); return end > 0 ? clamp(scrollY / end, 0, 1) : 0; };
addEventListener('scroll', () => { pTarget = scrollP(); }, { passive: true });

// beyond the lobby: q = 0..1 through #beyond, which starts where the lobby fills the screen
const beyondEl = $('#beyond');
const qStart = () => beyondEl.offsetTop - innerHeight;
const scrollQ = () => { const a = qStart(), b = document.documentElement.scrollHeight - innerHeight; return b > a ? clamp((scrollY - a) / (b - a), 0, 1) : 0; };
let q = 0, qTarget = 0;
// arriving at the lobby from above holds the page still for a moment, then asks you to keep going
const keepCue = $('#keepCue');
let lockUntil = 0, lastY = scrollY, atLobbySince = 0;
const locked = () => performance.now() < lockUntil;
const jump = y => scrollTo({ top: y, behavior: 'instant' });
addEventListener('scroll', () => {
  const s = qStart(), y = scrollY;
  if (locked()) { if (Math.abs(y - s) > 1) jump(s); }
  else if (lastY < s - 1 && y >= s - 1 && !mobile) { lockUntil = performance.now() + 1200; jump(s); }
  else if (photo.on && y > s + 2) jump(s);
  lastY = scrollY; qTarget = scrollQ();
}, { passive: true });
for (const ev of ['wheel', 'touchmove']) addEventListener(ev, e => { if (locked()) e.preventDefault(); }, { passive: false });
addEventListener('keydown', e => {
  if (locked() && [' ', 'PageDown', 'PageUp', 'ArrowDown', 'ArrowUp', 'End', 'Home'].includes(e.key) && !e.target.closest('input, select, textarea')) e.preventDefault();
}, { passive: false });
$('#backLobby').onclick = () => scrollTo({ top: qStart(), behavior: 'smooth' });

const orbit = { yaw: 0, pitch: 0, zoom: 1, yawT: 0, pitchT: 0, zoomT: 1 };
const pos = new THREE.Vector3(), tgt = new THREE.Vector3(), rel = new THREE.Vector3();

function placeCamera() {
  camPath.getPoint(p, pos); lookPath.getPoint(p, tgt);
  const k = smooth(0.86, 1, p);
  if (k > 0) {
    rel.copy(pos).sub(tgt);
    const r = rel.length();
    let th = Math.atan2(rel.x, rel.z), ph = Math.asin(rel.y / r);
    th += orbit.yaw * k; ph = clamp(ph + orbit.pitch * k, -0.12, 1.15);
    const fit = camera.aspect < 1.2 ? 1 + (1.2 - camera.aspect) * 1.5 : 1;
    const rr = r * (1 + (orbit.zoom * fit - 1) * k);
    pos.set(tgt.x + rr * Math.cos(ph) * Math.sin(th), tgt.y + rr * Math.sin(ph), tgt.z + rr * Math.cos(ph) * Math.cos(th));
  }
  pos.y = Math.max(pos.y, world.heightAt(pos.x, pos.z) + 0.3);
  camera.position.copy(pos); camera.lookAt(tgt);
  return k;
}

// ---------------------------------------------------------------- party

const SOL = solSkin();
const SOL_ICON = headIcon(SOL);
const party = [];
// first visit: show the two people behind Sun Client (shllok and deadrpg); a visitor's own party replaces it once saved
const DEFAULT_PARTY = { you: 'gay_af_', friends: ['macepace'] };
const store = (() => { try { return JSON.parse(localStorage.getItem('sunclient.party')) || DEFAULT_PARTY; } catch { return DEFAULT_PARTY; } })();
const save = () => { try { localStorage.setItem('sunclient.party', JSON.stringify({ you: party[0]?.name || '', friends: party.slice(1).map(m => m.name) })); } catch {} };
const NAME_RE = /^[A-Za-z0-9_]{1,16}$/;
let clock = 0;

function makeMember(name, you) {
  const pl = new Player();
  pl.setSkin({ canvas: SOL, slim: false });
  pl.setName(you ? (name || 'You') : name, you);
  scene.add(pl.root);
  const m = { name, you, player: pl, status: name ? 'loading' : 'default', icon: SOL_ICON, emote: 'idle' };
  if (name) fetchSkin(m);
  return m;
}
async function fetchSkin(m) {
  m.status = 'loading'; renderMembers();
  const name = m.name;
  try {
    const s = await loadSkin(name);
    if (!party.includes(m) || m.name !== name) return;
    m.player.setSkin(s); m.icon = headIcon(s.canvas); m.status = 'ok';
  } catch { if (m.name === name) m.status = 'failed'; }
  renderMembers();
}
function layout() {
  const n = party.length;
  const order = n === 1 ? [0] : n === 2 ? [0, 1] : n === 3 ? [1, 0, 2] : [1, 0, 2, 3];
  const xs = { 1: [0], 2: [-0.62, 0.62], 3: [-1.2, 0, 1.2], 4: [-1.8, -0.6, 0.6, 1.8] }[n];
  order.forEach((mi, slot) => {
    const m = party[mi], x = xs[slot];
    m.player.target.set(x, 0, -Math.abs(x) * 0.22);
    m.player.rotY = -x * 0.16;
  });
}
function setYou(name) {
  const m = party[0];
  m.name = name; m.player.setName(name || 'You', true);
  if (name) fetchSkin(m); else { m.player.setSkin({ canvas: SOL, slim: false }); m.icon = SOL_ICON; m.status = 'default'; }
  m.player.spawn(clock); save(); renderMembers();
}
function addFriend(name) {
  const m = makeMember(name, false);
  m.player.root.position.set(0, 0, 0);
  party.push(m); layout();
  m.player.root.position.copy(m.player.target);
  m.player.spawn(clock);
  save(); renderMembers();
}
function removeFriend(m) {
  const i = party.indexOf(m); if (i <= 0) return;
  party.splice(i, 1); m.player.leave(clock);
  setTimeout(() => { scene.remove(m.player.root); m.player.dispose(); }, 400);
  layout(); save(); renderMembers();
}

const membersEl = $('#members'), targetEl = $('#emoteTarget');
function renderMembers() {
  $('#partyCount').textContent = party.length;
  membersEl.replaceChildren(...party.map(m => {
    const li = document.createElement('li');
    const img = document.createElement('img'); img.src = m.icon; img.alt = '';
    const nm = document.createElement('div'); nm.className = 'nm';
    const b = document.createElement('b'); b.textContent = m.name || 'You';
    const st = document.createElement('span');
    if (m.status === 'loading') { const sp = document.createElement('i'); sp.className = 'spin'; st.append(sp, 'Finding skin…'); }
    else st.textContent = m.status === 'failed' ? 'Skin not found, wearing Sol' : m.status === 'default' ? 'Wearing Sol, the Sun Client skin' : m.you ? 'Party leader' : 'In your party';
    nm.append(b, st); li.append(img, nm);
    if (m.you) { const t = document.createElement('span'); t.className = 'tag'; t.textContent = 'You'; li.append(t); }
    else { const x = document.createElement('button'); x.className = 'rm'; x.type = 'button'; x.textContent = '×'; x.setAttribute('aria-label', `Remove ${m.name}`); x.onclick = () => removeFriend(m); li.append(x); }
    return li;
  }));
  const keep = targetEl.value;
  targetEl.replaceChildren(new Option('Everyone', 'all'), ...party.map((m, i) => new Option(m.name || 'You', String(i))));
  targetEl.value = [...targetEl.options].some(o => o.value === keep) ? keep : 'all';
  $('#addForm').querySelector('input').disabled = party.length >= 4;
  $('#addForm').querySelector('input').placeholder = party.length >= 4 ? 'Party is full' : "Friend's username";
}

$('#youForm').addEventListener('submit', e => {
  e.preventDefault();
  const v = $('#you').value.trim(); const err = $('#youErr');
  if (v && !NAME_RE.test(v)) { err.textContent = 'Usernames use letters, numbers and _ (up to 16).'; return; }
  err.textContent = ''; setYou(v);
});
$('#you').addEventListener('input', () => { $('#youErr').textContent = ''; });
$('#addForm').addEventListener('submit', e => {
  e.preventDefault();
  const inp = $('#add'), v = inp.value.trim(), err = $('#addErr');
  if (!v) { err.textContent = 'Type a username first.'; return; }
  if (!NAME_RE.test(v)) { err.textContent = 'Usernames use letters, numbers and _ (up to 16).'; return; }
  if (party.length >= 4) { err.textContent = 'Your party is full (4 players).'; return; }
  if (party.some(m => m.name && m.name.toLowerCase() === v.toLowerCase())) { err.textContent = `${v} is already in your party.`; return; }
  err.textContent = ''; inp.value = ''; addFriend(v);
});
$('#add').addEventListener('input', () => { $('#addErr').textContent = ''; });

// emotes
const emotesEl = $('#emotes');
const LABEL = { idle: 'Idle', wave: 'Wave', clap: 'Clap', bow: 'Bow', cheer: 'Cheer', groove: 'Groove' };
EMOTES.forEach(e => {
  const b = document.createElement('button'); b.type = 'button'; b.textContent = LABEL[e]; b.dataset.e = e;
  if (e === 'idle') b.classList.add('on');
  b.onclick = () => {
    const who = targetEl.value === 'all' ? party : [party[+targetEl.value]].filter(Boolean);
    who.forEach((m, i) => { m.emote = e; m.player.setEmote(e, clock, targetEl.value === 'all' ? i * 0.12 : 0); });
    syncEmoteButtons();
  };
  emotesEl.append(b);
});
function syncEmoteButtons() {
  const who = targetEl.value === 'all' ? party : [party[+targetEl.value]].filter(Boolean);
  const cur = who.every(m => m.emote === who[0]?.emote) ? who[0]?.emote : null;
  emotesEl.querySelectorAll('button').forEach(b => b.classList.toggle('on', b.dataset.e === cur));
}
targetEl.addEventListener('change', syncEmoteButtons);

// ---------------------------------------------------------------- lobby camera input

const lobbyEl = $('#lobby');
let drag = null;
lobbyEl.addEventListener('pointerdown', e => {
  if (e.target.closest('.panel, .side, .lobby-foot, .emote-bar, button, input, select, a')) return;
  drag = { x: e.clientX, y: e.clientY, id: e.pointerId }; lobbyEl.setPointerCapture(e.pointerId);
  $('#dragHint').style.opacity = 0;
});
lobbyEl.addEventListener('pointermove', e => {
  if (!drag || e.pointerId !== drag.id) return;
  orbit.yawT = clamp(orbit.yawT - (e.clientX - drag.x) * 0.006, -1.4, 1.4);
  orbit.pitchT = clamp(orbit.pitchT + (e.clientY - drag.y) * 0.004, -0.25, 0.9);
  drag.x = e.clientX; drag.y = e.clientY;
});
const endDrag = () => { drag = null; };
lobbyEl.addEventListener('pointerup', endDrag); lobbyEl.addEventListener('pointercancel', endDrag);
lobbyEl.addEventListener('dblclick', e => { if (!e.target.closest('.panel, .side')) { orbit.yawT = 0; orbit.pitchT = 0; } });

// ---------------------------------------------------------------- photo mode

const photo = { aspect: '16:9', long: 3840, tags: true, mark: true, clear: false, freeze: false, on: false };
const guide = $('#guide');
function aspectNum() { const [a, b] = photo.aspect.split(':').map(Number); return a / b; }
function dims() {
  const a = aspectNum();
  return a >= 1 ? [photo.long, Math.round(photo.long / a)] : [Math.round(photo.long * a), photo.long];
}
function guideRect() {
  const W = innerWidth, H = innerHeight, a = aspectNum();
  const margin = 0.92;
  let gw, gh;
  if (a < W / H) { gh = H * margin; gw = gh * a; } else { gw = W * margin; gh = gw / a; }
  return { gw, gh, fovScale: gh / H };
}
function updateGuide() {
  const [w, h] = dims(); $('#dims').textContent = `${w} × ${h} px`;
  const { gw, gh } = guideRect(); guide.style.width = gw + 'px'; guide.style.height = gh + 'px';
}
function setPhoto(on) {
  photo.on = on; $('#photoPanel').hidden = !on; $('#photoBtn').hidden = on; guide.hidden = !on;
  document.body.classList.toggle('photo-on', on); updateGuide();
  if (on && !mobile) lobbyEl.scrollIntoView({ behavior: 'smooth', block: 'end' });
}
$('#photoBtn').onclick = () => { lens.clear(); setPhoto(true); };
$('#photoClose').onclick = () => setPhoto(false);
function seg(id, fn) {
  const el = $(id);
  el.addEventListener('click', e => {
    const b = e.target.closest('button'); if (!b) return;
    el.querySelectorAll('button').forEach(x => x.classList.toggle('on', x === b)); fn(b.dataset.v); updateGuide();
  });
}
seg('#aspect', v => { photo.aspect = v; });
seg('#res', v => { photo.long = +v; });
const SHOTS = { front: [0, 0, 1], hero: [0.18, -0.2, 0.82], wide: [-0.25, 0.22, 1.6], close: [0, 0.03, 0.55] };
seg('#shots', v => { const s = SHOTS[v]; orbit.yawT = s[0]; orbit.pitchT = s[1]; orbit.zoomT = s[2]; $('#zoom').value = s[2]; });
$('#zoom').addEventListener('input', e => { orbit.zoomT = +e.target.value; });
$('#tTags').onchange = e => { photo.tags = e.target.checked; party.forEach(m => m.player.tag && (m.player.tag.visible = photo.tags)); };
$('#tMark').onchange = e => { photo.mark = e.target.checked; };
$('#tClear').onchange = e => { photo.clear = e.target.checked; };
$('#tFreeze').onchange = e => { photo.freeze = e.target.checked; };

$('#shoot').onclick = async () => {
  const btn = $('#shoot'), status = $('#shotStatus');
  const [w, h] = dims();
  btn.disabled = true; status.textContent = `Rendering ${w} × ${h}…`;
  await new Promise(r => setTimeout(r, 60));
  if (photo.freeze === false) party.forEach(m => m.player.update(clock, 0));
  try {
    const res = await capture({
      renderer, scene, camera, w, h, fovScale: guideRect().fovScale,
      background: [sky, world.group], tags: party.map(m => m.player.tag).filter(Boolean), showTags: photo.tags,
      transparent: photo.clear, watermark: photo.mark, sun,
      renderTile: (cam, tw, th, big) => { atmos.setSize(tw, th, 1); atmos.setSamples(big ? 0 : 4); atmos.setGrain(0); atmos.render(cam); },
      restore: () => { atmos.setGrain(1); resize(); },
    });
    const f = document.createElement('div'); f.className = 'flash'; document.body.append(f); setTimeout(() => f.remove(), 600);
    const name = `sun-client-lobby-${res.W}x${res.H}.png`;
    download(res.blob, name);
    status.textContent = res.scaled ? `Saved ${name}. Your browser capped the size at ${res.W} × ${res.H}.` : `Saved ${name} (${(res.blob.size / 1048576).toFixed(1)} MB).`;
  } catch (err) {
    console.error(err);
    status.textContent = 'That size was too big for this browser. Try a smaller one.';
  } finally { btn.disabled = false; }
};

// ---------------------------------------------------------------- story UI

const sections = [...document.querySelectorAll('main section')];
const navLinks = [...document.querySelectorAll('.nav nav a')];
const io = new IntersectionObserver(entries => {
  entries.forEach(en => {
    if (en.isIntersecting) {
      en.target.classList.add('in');
      if (en.target.id === 'speed') countUp(en.target);
      navLinks.forEach(a => a.classList.toggle('on', a.getAttribute('href') === '#' + en.target.id));
    }
  });
}, { threshold: 0.4 });
sections.forEach(s => io.observe(s));

function countUp(root) {
  if (root.dataset.counted) return; root.dataset.counted = 1;
  root.querySelectorAll('.count').forEach(el => {
    const to = +el.dataset.to, t0 = performance.now(), dur = reduceMotion ? 1 : 1600;
    const step = now => { const k = clamp((now - t0) / dur, 0, 1); el.textContent = Math.round(to * (1 - Math.pow(1 - k, 4))).toLocaleString('en-US'); if (k < 1) requestAnimationFrame(step); };
    requestAnimationFrame(step);
  });
}

// HUD demo
const keyEls = Object.fromEntries([...document.querySelectorAll('.keys .k')].map(k => [k.dataset.k, k]));
const PATTERN = ['w', 'w', 'wd', 'wd', 'wl', 'w', 'wa', 'wal', 'w', 's', 'sl', 'd', 'dl', 'wr', 'w'];
let pi = 0, potion = 84, xyz = [128, 64, -312];
setInterval(() => {
  const on = PATTERN[pi++ % PATTERN.length];
  for (const k in keyEls) keyEls[k].classList.toggle('on', on.includes(k));
  $('#hFps').textContent = 1580 + Math.round(Math.random() * 70);
  $('#hCps').textContent = `${10 + Math.round(Math.random() * 4)} | ${7 + Math.round(Math.random() * 4)}`;
  if (on.includes('w')) xyz[2] -= 1; if (on.includes('d')) xyz[0] += 1; if (on.includes('a')) xyz[0] -= 1; if (on.includes('s')) xyz[2] += 1;
  $('#hXyz').textContent = xyz.join(' ');
}, 220);
setInterval(() => { potion = potion > 0 ? potion - 1 : 90; $('#hPot').textContent = `${Math.floor(potion / 60)}:${String(potion % 60).padStart(2, '0')}`; }, 1000);

// ---------------------------------------------------------------- loop

function resize() {
  const w = innerWidth, h = innerHeight;
  renderer.setSize(w, h, false);
  atmos.setSize(w, h, renderer.getPixelRatio());
  camera.aspect = w / h; camera.fov = w / h < 1 ? 66 : 50; camera.updateProjectionMatrix();
  updateGuide();
}
addEventListener('resize', resize);

// dynamic resolution: keep it smooth, photos still render at full size
const PR_MAX = Math.min(window.devicePixelRatio || 1, mobile ? 1.5 : 2);
// keep it sharp: on desktop never drop below the screen's own resolution (or 1x), on phones not below 0.75
const PR_MIN = mobile ? 0.75 : Math.min(PR_MAX, Math.max(1, (window.devicePixelRatio || 1) * 0.75));
let prNow = PR_MAX, slow = 0, fast = 0, frameAvg = 1 / 60;
function adaptResolution(rawDt) {
  if (rawDt > 0.25 || document.hidden) return;
  frameAvg += (rawDt - frameAvg) * 0.05;
  if (frameAvg > 1 / 40) { fast = 0; if (++slow > 45 && prNow > PR_MIN) { prNow = Math.max(PR_MIN, prNow - 0.25); slow = 0; frameAvg = 1 / 60; renderer.setPixelRatio(prNow); resize(); } }
  else if (frameAvg < 1 / 100) { slow = 0; if (++fast > 240 && prNow < PR_MAX) { prNow = Math.min(PR_MAX, prNow + 0.25); fast = 0; renderer.setPixelRatio(prNow); resize(); } }
  else { slow = 0; fast = 0; }
}

let last = performance.now();
let lastP = 0;
let veilAmt = 0, veilShown = 0;
const cloudVeil = document.getElementById('cloudveil');
const finaleEl = $('#finale');
// branches knocking the camera: layered sines read as handheld jitter, plus a little roll
const shakeV = new THREE.Vector3();
function shakeCamera(a) {
  if (a < 0.002) return;
  const t = clock;
  const n = (f1, f2, f3, o) => Math.sin(t * f1 + o) * 0.5 + Math.sin(t * f2 + o * 2.3) * 0.3 + Math.sin(t * f3 + o * 0.7) * 0.2;
  shakeV.set(n(11, 17.3, 29.1, 0) * 0.045 * a, n(13.7, 19.9, 31.3, 4) * 0.04 * a, 0).applyQuaternion(camera.quaternion);
  camera.position.add(shakeV);
  camera.rotateZ(n(7.1, 12.7, 23.3, 9) * 0.018 * a);
  camera.rotateX(n(9.3, 15.1, 27.7, 2) * 0.008 * a);
}
const lastCam = new THREE.Vector3();
function frame(now) {
  const rawDt = Math.max(0, (now - last) / 1000);
  const dt = Math.min(0.05, rawDt); last = Math.max(last, now);
  adaptResolution(rawDt);
  clock += dt;
  p += (pTarget - p) * (reduceMotion ? 1 : 1 - Math.exp(-dt * 4.5));
  if (Math.abs(pTarget - p) < 1e-5) p = pTarget;

  const ol = 1 - Math.exp(-dt * 7);
  orbit.yaw += (orbit.yawT - orbit.yaw) * ol; orbit.pitch += (orbit.pitchT - orbit.pitch) * ol; orbit.zoom += (orbit.zoomT - orbit.zoom) * ol;

  const e = 0.022 + 0.34 * Math.pow(clamp(p / 0.96, 0, 1), 0.9);
  applySun(e);
  atmos.uniforms.uTime.value = clock;
  atmos.uniforms.uMist.value = 0.032 - 0.022 * smooth(0.55, 1, p);
  const k = placeCamera();
  document.body.classList.toggle('in-lobby', p > 0.93);

  // shadows: whole valley during the story, tight and crisp around the party in the lobby
  const half = 80 - 68 * k;
  const sc = sun.shadow.camera;
  if (sc.right !== half) { sc.left = -half; sc.right = half; sc.top = half; sc.bottom = -half; sc.updateProjectionMatrix(); }
  sun.target.position.set(0, 0, 0);
  // the lobby's shadow frustum is small, so 2048 is plenty there (blossom shadows at 4096 cost ~5 ms)
  const mapWant = k > 0.5 ? 2048 : 4096;
  if (sun.shadow.mapSize.x !== mapWant) { sun.shadow.mapSize.set(mapWant, mapWant); if (sun.shadow.map) { sun.shadow.map.dispose(); sun.shadow.map = null; } }
  sun.position.copy(sunDir).multiplyScalar(160);
  key.intensity = 1.5 * k;
  key.position.copy(camera.position).add(rel.set(-1.6, 2.4, 0).applyQuaternion(camera.quaternion));
  key.target.position.set(0, 0.9, 0);
  hemi.intensity += 0.5 * k;

  // the epilogue takes the camera, lights and sky over once you scroll past the lobby
  q += (qTarget - q) * (reduceMotion ? 1 : 1 - Math.exp(-dt * 4.5));
  if (Math.abs(qTarget - q) < 1e-5) q = qTarget;
  if (q > 0 && !beyond.ready) beyond.prepare();
  const BY = beyond.update(q, dt, clock);
  document.body.classList.toggle('in-beyond', !!BY.active && q > 0.004);
  document.body.classList.toggle('cine', !!BY.cine);
  finaleEl.classList.toggle('on', !!BY.text);
  // the prompt to keep going: after the hold, or after a few seconds in the lobby
  const atLobby = Math.abs(scrollY - qStart()) < 30 && !photo.on;
  if (!atLobby) atLobbySince = 0; else if (!atLobbySince) atLobbySince = now;
  const cueOn = atLobby && !locked() && qTarget < 0.004 && now - atLobbySince > (lockUntil ? 0 : 4000) && p > 0.99;
  keepCue.classList.toggle('show', cueOn); document.body.classList.toggle('keep-on', cueOn);
  // browsers only allow sound after a click or key press; scrolling alone never unlocks it
  const soundWait = cueOn && !audio.playing && audio.on;
  const cueText = keepCue.querySelector('span');
  if (cueText) cueText.textContent = soundWait ? 'Keep scrolling. Click anywhere for sound.' : 'Keep scrolling. The world goes deeper.';

  sky.position.copy(camera.position);
  const still = photo.on && photo.freeze;
  if (world.group.visible) world.update(clock, dt, reduceMotion || still);
  clouds.update(clock, camera);
  // flying through a cloud block whites the view out softly
  veilAmt += ((BY.active ? 0 : clouds.inside(camera.position)) - veilAmt) * (1 - Math.exp(-dt * 8));
  const vo = Math.min(0.92, veilAmt * 1.4);
  if (Math.abs(vo - veilShown) > 0.005) { veilShown = vo; cloudVeil.style.opacity = vo.toFixed(3); }
  const camSpeed = dt > 0 ? camera.position.distanceTo(lastCam) / dt : 0; lastCam.copy(camera.position);
  const camDir = p >= lastP ? 1 : -1; lastP = p;
  if (!still) leafFX.update(camera, dt, clock, p > 0.985 || BY.active ? 0 : world.leafNear(camera.position, 3));
  // inside a crown: pieces rush past the lens, a leafy vignette closes in and the camera shakes
  const leafy = still || photo.on || p > 0.985 || BY.active ? 0 : Math.min(1, world.leafNear(camera.position, 2) * 1.8);
  lens.update(dt, leafy, camSpeed, camDir);
  audio.update(dt, p, lens.amount, camSpeed);
  if (!reduceMotion) shakeCamera(lens.amount * (0.3 + 0.7 * Math.min(1, camSpeed / 2.5)));
  if (!still && !BY.below) party.forEach(m => m.player.update(clock, dt));
  atmos.render(camera);
  requestAnimationFrame(frame);
}

beyond = createBeyond({ renderer, scene, camera, world, clouds, party, skyU, atmos, sun, hemi, key, applySun, audio, mobile, reduceMotion,
  flash: $('#epiflash'), pixelRatio: () => renderer.getPixelRatio() });

if (location.search.includes('debug')) window.__sun = { beyond, setQ: v => { const a = qStart(), b = document.documentElement.scrollHeight - innerHeight; lockUntil = 0; lastY = 1e9; scrollTo({ top: a + v * (b - a), behavior: 'instant' }); }, renderer, scene, camera, world, lens, leafFX, audio, HERO_P, camPath, lookPath, party, photo, sun, atmos, setP: v => { scrollTo(0, v * document.getElementById("lobby").offsetTop); }, step: () => { pTarget = p = scrollP(); qTarget = q = scrollQ(); frame(performance.now()); }, tick: (ms = 33) => frame(last + ms) };

// ---------------------------------------------------------------- start

(async () => {
  await Promise.race([document.fonts.load('600 56px Inter'), new Promise(r => setTimeout(r, 1500))]);
  party.push(makeMember(NAME_RE.test(store.you || '') ? store.you : '', true));
  $('#you').value = party[0].name;
  (store.friends || []).filter(n => NAME_RE.test(n)).slice(0, 3).forEach(n => party.push(makeMember(n, false)));
  layout(); party.forEach(m => m.player.root.position.copy(m.player.target));
  renderMembers();
  resize();
  pTarget = p = scrollP(); qTarget = q = scrollQ();
  last = performance.now(); frame(last);
  // build the world below once the page has settled
  setTimeout(() => (window.requestIdleCallback || (f => f()))(() => beyond.prepare(), { timeout: 3000 }), 2500);
  setTimeout(() => $('#veil').classList.add('gone'), 150);
})();
