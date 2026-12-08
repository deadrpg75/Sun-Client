// Player model with the standard 64x64 skin layout (base + outer layer, classic or slim arms),
// skin lookup by username, name tags and the lobby emotes.
import * as THREE from 'three';
import { rng } from './world.js?v=9053ec3';

const S = 0.9375 / 16;
const D = Math.PI / 180;

function boxGeo(w, h, d, u, v, inf) {
  const g = new THREE.BoxGeometry(w + inf * 2, h + inf * 2, d + inf * 2);
  const uv = g.attributes.uv;
  const R = (x, y, rw, rh, flip) => {
    const u0 = x / 64, u1 = (x + rw) / 64, vt = 1 - y / 64, vb = 1 - (y + rh) / 64;
    return flip ? [u0, vb, u1, vb, u0, vt, u1, vt] : [u0, vt, u1, vt, u0, vb, u1, vb];
  };
  // BoxGeometry face order: +x (player's left), -x (player's right), +y, -y, +z (front), -z (back)
  const faces = [R(u + d + w, v + d, d, h), R(u, v + d, d, h), R(u + d, v, w, d), R(u + d + w, v, w, d, true), R(u + d, v + d, w, h), R(u + 2 * d + w, v + d, w, h)];
  faces.forEach((f, i) => { for (let k = 0; k < 4; k++) uv.setXY(i * 4 + k, f[k * 2], f[k * 2 + 1]); });
  return g;
}

// ---------------------------------------------------------------- skins

const cache = new Map();
function loadImg(url) {
  return new Promise((res, rej) => {
    const i = new Image(); i.crossOrigin = 'anonymous';
    const timer = setTimeout(() => rej(new Error('timeout')), 9000);
    i.onload = () => { clearTimeout(timer); res(i); };
    i.onerror = () => { clearTimeout(timer); rej(new Error('load')); };
    i.src = url;
  });
}
function normalize(img) {
  if (img.width % 64 || (img.height !== img.width && img.height * 2 !== img.width)) throw new Error('not a skin');
  const legacy = img.height * 2 === img.width;
  const c = document.createElement('canvas'); c.width = c.height = 64;
  const x = c.getContext('2d', { willReadFrequently: true }); x.imageSmoothingEnabled = false;
  x.drawImage(img, 0, 0, 64, legacy ? 32 : 64);
  if (legacy) {
    x.drawImage(c, 0, 16, 16, 16, 16, 48, 16, 16);
    x.drawImage(c, 40, 16, 16, 16, 32, 48, 16, 16);
    const hat = x.getImageData(32, 0, 32, 16).data;
    let solid = true; for (let i = 3; i < hat.length; i += 4) if (hat[i] < 255) { solid = false; break; }
    if (solid) x.clearRect(32, 0, 32, 16);
  }
  const slim = !legacy && x.getImageData(54, 20, 1, 1).data[3] === 0;
  return { canvas: c, slim };
}
export function loadSkin(name) {
  const key = name.toLowerCase();
  if (cache.has(key)) return cache.get(key);
  const p = (async () => {
    const q = encodeURIComponent(name);
    let last;
    for (const url of [`https://mc-heads.net/skin/${q}`, `https://minotar.net/skin/${q}`]) {
      try { return normalize(await loadImg(url)); } catch (e) { last = e; }
    }
    throw last;
  })();
  cache.set(key, p); p.catch(() => cache.delete(key));
  return p;
}

export function headIcon(skin) {
  const c = document.createElement('canvas'); c.width = c.height = 64;
  const x = c.getContext('2d'); x.imageSmoothingEnabled = false;
  x.drawImage(skin, 8, 8, 8, 8, 4, 4, 56, 56);
  x.drawImage(skin, 40, 8, 8, 8, 0, 0, 64, 64);
  return c.toDataURL();
}

// Sol: Sun Client's own default skin (orange hoodie with a sun on the chest)
export function solSkin() {
  const c = document.createElement('canvas'); c.width = c.height = 64;
  const x = c.getContext('2d'); const r = rng(7);
  const vary = (h, amt = 0.07) => { const n = parseInt(h.slice(1), 16), f = 1 + (r() - 0.5) * amt * 2; const ch = s => Math.max(0, Math.min(255, Math.round(((n >> s) & 255) * f))); return `rgb(${ch(16)},${ch(8)},${ch(0)})`; };
  const box = (u, v, w, h, d, paint) => {
    const faces = { top: [u + d, v, w, d], bottom: [u + d + w, v, w, d], right: [u, v + d, d, h], front: [u + d, v + d, w, h], left: [u + d + w, v + d, d, h], back: [u + 2 * d + w, v + d, w, h] };
    for (const [f, [X, Y, W, Hh]] of Object.entries(faces)) for (let j = 0; j < Hh; j++) for (let i = 0; i < W; i++) {
      const col = paint(f, i, j, W, Hh); if (col) { x.fillStyle = vary(col); x.fillRect(X + i, Y + j, 1, 1); }
    }
  };
  const SK = '#E3B08F', HAIR = '#3A2A22', HO = '#F08A24', HOD = '#C86A14', PANTS = '#24304A', SHOE = '#EDEDED', SOLE = '#4E4E4E';
  box(0, 0, 8, 8, 8, (f, i, j) => {
    if (f === 'top' || f === 'back') return HAIR;
    if (f === 'bottom') return SK;
    if (f === 'front') {
      if (j < 2 || (j === 2 && (i === 0 || i === 7))) return HAIR;
      if (j === 4 && (i === 1 || i === 6)) return '#FFFFFF';
      if (j === 4 && (i === 2 || i === 5)) return '#3B6FD8';
      if (j === 6 && (i === 3 || i === 4)) return '#B27A60';
      return SK;
    }
    if (j < 3 || (f === 'right' && i < 3) || (f === 'left' && i > 4)) return HAIR;
    return SK;
  });
  box(16, 16, 8, 12, 4, (f, i, j, W, Hh) => {
    if (f === 'top') return HO;
    if (f === 'bottom' || j >= Hh - 2) return HOD;
    if (f === 'front') {
      if ((i === 2 || i === 5) && j < 4) return '#F6F1EA';
      const dx = i - 3.5, dy = j - 7.6;
      if (j >= 5 && j <= 7 && dx * dx + dy * dy <= 7) return j <= 6 ? '#FFD36B' : '#FFB04D';
      if (j === 8 && i >= 1 && i <= 6) return '#FFF2D0';
    }
    if (f === 'back' && j < 3) return HOD;
    return HO;
  });
  const arm = (u, v) => box(u, v, 4, 12, 4, (f, i, j) => f === 'top' ? HO : f === 'bottom' || j >= 10 ? SK : j === 9 ? HOD : HO);
  const leg = (u, v) => box(u, v, 4, 12, 4, (f, i, j) => f === 'top' ? PANTS : f === 'bottom' || j >= 11 ? SOLE : j >= 9 ? SHOE : PANTS);
  arm(40, 16); arm(32, 48); leg(0, 16); leg(16, 48);
  return c;
}

// ---------------------------------------------------------------- name tags

function tagTexture(text, you) {
  const fs = 56, padX = 22, sun = you ? 64 : 0;
  const c = document.createElement('canvas'); const x = c.getContext('2d');
  x.font = `600 ${fs}px Inter, sans-serif`;
  const tw = Math.ceil(x.measureText(text).width);
  c.width = tw + padX * 2 + sun; c.height = 88;
  x.font = `600 ${fs}px Inter, sans-serif`;
  x.fillStyle = 'rgba(8,12,28,0.45)';
  x.beginPath(); x.roundRect(0, 0, c.width, c.height, 18); x.fill();
  if (you) {
    const cx = padX + 24, cy = 56;
    const g = x.createLinearGradient(0, cy - 26, 0, cy); g.addColorStop(0, '#FFCF6B'); g.addColorStop(1, '#FF9A4D');
    x.fillStyle = g; x.beginPath(); x.arc(cx, cy, 24, Math.PI, 0); x.fill();
    x.fillStyle = '#fff'; x.beginPath(); x.roundRect(cx - 30, cy + 5, 60, 6, 3); x.fill();
  }
  x.fillStyle = '#fff'; x.textBaseline = 'middle'; x.fillText(text, padX + sun, c.height / 2 + 2);
  const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace; t.anisotropy = 8;
  return { tex: t, aspect: c.width / c.height };
}

// ---------------------------------------------------------------- player

const ease = t => t < 0.5 ? 2 * t * t : 1 - Math.pow(-2 * t + 2, 2) / 2;
export const EMOTES = ['idle', 'wave', 'clap', 'bow', 'cheer', 'groove'];

export class Player {
  constructor() {
    this.root = new THREE.Group();
    this.model = new THREE.Group(); this.model.scale.setScalar(S); this.root.add(this.model);
    this.tex = null; this.slim = null;
    this.base = new THREE.MeshLambertMaterial();
    this.over = new THREE.MeshLambertMaterial({ alphaTest: 0.5, side: THREE.DoubleSide });
    this.target = new THREE.Vector3(); this.rotY = 0;
    this.emote = 'idle'; this.emoteStart = 0; this.delay = 0;
    this.spawnAt = -1; this.leaveAt = -1; this.seed = Math.random() * 10;
  }
  part(parent, w, h, d, uvB, uvO, inf, off) {
    const g = new THREE.Group();
    for (const [uv, mat, i] of [[uvB, this.base, 0], [uvO, this.over, inf]]) {
      const m = new THREE.Mesh(boxGeo(w, h, d, uv[0], uv[1], i), mat);
      m.position.set(...off); m.castShadow = true; m.receiveShadow = true; g.add(m);
    }
    parent.add(g); return g;
  }
  build(slim) {
    this.model.traverse(o => o.geometry && o.geometry.dispose());
    this.model.clear();
    const hips = new THREE.Group(); hips.position.y = 12; this.model.add(hips);
    const upper = new THREE.Group(); hips.add(upper);
    this.part(upper, 8, 12, 4, [16, 16], [16, 32], 0.25, [0, 6, 0]);
    const head = new THREE.Group(); head.position.y = 12; upper.add(head);
    this.part(head, 8, 8, 8, [0, 0], [32, 0], 0.5, [0, 4, 0]);
    const aw = slim ? 3 : 4;
    const rArm = new THREE.Group(); rArm.position.set(-(4 + aw / 2), 10, 0); upper.add(rArm);
    this.part(rArm, aw, 12, 4, [40, 16], [40, 32], 0.25, [0, -4, 0]);
    const lArm = new THREE.Group(); lArm.position.set(4 + aw / 2, 10, 0); upper.add(lArm);
    this.part(lArm, aw, 12, 4, [32, 48], [48, 48], 0.25, [0, -4, 0]);
    const rLeg = new THREE.Group(); rLeg.position.set(-2, 0, 0); hips.add(rLeg);
    this.part(rLeg, 4, 12, 4, [0, 16], [0, 32], 0.25, [0, -6, 0]);
    const lLeg = new THREE.Group(); lLeg.position.set(2, 0, 0); hips.add(lLeg);
    this.part(lLeg, 4, 12, 4, [16, 48], [0, 48], 0.25, [0, -6, 0]);
    this.j = { hips, upper, head, rArm, lArm, rLeg, lLeg };
    this.slim = slim;
  }
  setSkin({ canvas, slim }) {
    if (this.slim !== slim) this.build(slim);
    if (this.tex) this.tex.dispose();
    const c = document.createElement('canvas'); c.width = c.height = 64; c.getContext('2d').drawImage(canvas, 0, 0);
    this.tex = new THREE.CanvasTexture(c);
    this.tex.magFilter = THREE.NearestFilter; this.tex.minFilter = THREE.NearestFilter; this.tex.generateMipmaps = false;
    this.tex.colorSpace = THREE.SRGBColorSpace;
    this.base.map = this.tex; this.over.map = this.tex;
    // a little of the skin's own colour as glow, so dark outfits keep their detail in shade
    for (const m of [this.base, this.over]) { m.emissiveMap = this.tex; m.emissive.setScalar(0.16); }
    this.base.needsUpdate = this.over.needsUpdate = true;
  }
  setName(text, you) {
    const { tex, aspect } = tagTexture(text, you);
    if (!this.tag) {
      this.tag = new THREE.Sprite(new THREE.SpriteMaterial({ map: tex, depthWrite: false, fog: false }));
      this.tag.position.y = 2.18; this.tag.renderOrder = 5; this.root.add(this.tag);
    } else { this.tag.material.map.dispose(); this.tag.material.map = tex; this.tag.material.needsUpdate = true; }
    const h = 0.24; this.tag.scale.set(h * aspect, h, 1);
  }
  setEmote(name, t, delay = 0) { this.emote = name; this.emoteStart = t; this.delay = delay; }
  spawn(t) { this.spawnAt = t; }
  leave(t) { this.leaveAt = t; }

  update(t, dt) {
    const j = this.j; if (!j || this.manual) return;   // manual: something else (the rocket) poses this player
    const r = this.root;
    const k = 1 - Math.exp(-dt * 6);
    r.position.x += (this.target.x - r.position.x) * k;
    r.position.z += (this.target.z - r.position.z) * k;
    r.rotation.y += (this.rotY - r.rotation.y) * k;
    let y = this.target.y;
    if (this.spawnAt >= 0) {
      const s = Math.min(1, (t - this.spawnAt) / 0.75);
      y += Math.pow(1 - s, 2) * 4.5;
      const land = s >= 1 ? Math.max(0, 1 - (t - this.spawnAt - 0.75) / 0.25) : 0;
      this.model.scale.set(S * (1 + land * 0.12), S * (1 - land * 0.15), S * (1 + land * 0.12));
      if (t - this.spawnAt > 1) { this.spawnAt = -1; this.model.scale.setScalar(S); }
    }
    if (this.leaveAt >= 0) { const s = Math.min(1, (t - this.leaveAt) / 0.35); r.scale.setScalar(1 - ease(s)); }

    for (const g of Object.values(j)) g.rotation.set(0, 0, 0);
    j.hips.position.y = 12;
    const ph = t + this.seed;
    j.rArm.rotation.z = -0.05 - Math.sin(ph * 1.4) * 0.03; j.lArm.rotation.z = 0.05 + Math.sin(ph * 1.4) * 0.03;
    j.rArm.rotation.x = Math.sin(ph * 1.1) * 0.04; j.lArm.rotation.x = -Math.sin(ph * 1.1) * 0.04;
    j.head.rotation.y = Math.sin(ph * 0.35) * 0.18; j.head.rotation.x = Math.sin(ph * 0.5) * 0.04;

    const u = t - this.emoteStart - this.delay;
    if (u >= 0) {
      switch (this.emote) {
        case 'wave':
          j.rArm.rotation.z = -150 * D + Math.sin(u * 9) * 0.35; j.head.rotation.z = Math.sin(u * 4.5) * 0.06; break;
        case 'clap': {
          const c = 0.5 + 0.5 * Math.sin(u * 14);
          j.rArm.rotation.x = j.lArm.rotation.x = -75 * D;
          j.rArm.rotation.z = 0.15 + c * 0.35; j.lArm.rotation.z = -(0.15 + c * 0.35);
          j.head.rotation.x = 0.06 * Math.sin(u * 14); break;
        }
        case 'bow': {
          const q = u % 2.8;
          const b = q < 0.5 ? ease(q / 0.5) : q < 1.7 ? 1 : q < 2.2 ? 1 - ease((q - 1.7) / 0.5) : 0;
          j.upper.rotation.x = 40 * D * b; j.head.rotation.x = 12 * D * b;
          j.rArm.rotation.x = j.lArm.rotation.x = 15 * D * b; j.head.rotation.y = 0; break;
        }
        case 'cheer': {
          const bounce = Math.abs(Math.sin(u * 5));
          j.rArm.rotation.z = -158 * D + Math.sin(u * 10) * 0.12; j.lArm.rotation.z = 158 * D - Math.sin(u * 10) * 0.12;
          y += bounce * 0.32; j.head.rotation.x = -0.15; break;
        }
        case 'groove': {
          const s = Math.sin(u * 4.4);
          y += Math.abs(s) * 0.07;
          j.upper.rotation.z = s * 0.16; j.head.rotation.z = -s * 0.14;
          j.rArm.rotation.x = s * 0.9; j.lArm.rotation.x = -s * 0.9;
          j.rArm.rotation.z = -0.25; j.lArm.rotation.z = 0.25;
          j.rLeg.rotation.x = -Math.max(0, s) * 0.35; j.lLeg.rotation.x = Math.min(0, s) * 0.35;
          r.rotation.y = this.rotY + Math.sin(u * 2.2) * 0.25; break;
        }
      }
    }
    r.position.y = y;
  }
  dispose() {
    this.root.traverse(o => { if (o.geometry) o.geometry.dispose(); });
    if (this.tex) this.tex.dispose();
    if (this.tag) { this.tag.material.map.dispose(); this.tag.material.dispose(); }
    this.base.dispose(); this.over.dispose();
  }
}
