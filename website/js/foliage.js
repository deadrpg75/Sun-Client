// Cherry blossom foliage drawn in code: five-petal blossoms with stamens, serrated leaves with
// veins, single petals. Packed into one mipmapped texture for the canopies, and drawn large for
// the leaves that land on the lens.
import * as THREE from 'three';

export function rand(seed) {
  let s = (seed >>> 0) || 1;
  return () => { s ^= s << 13; s >>>= 0; s ^= s >>> 17; s ^= s << 5; s >>>= 0; return s / 4294967296; };
}
const lerp = (a, b, t) => a + (b - a) * t;

// ------------------------------------------------------------------ petals and blossoms

const TONES = [
  { base: '#c23a70', mid: '#ea7fa6', light: '#f6b3ca', edge: '#fde2eb', vein: 'rgba(196,64,116,0.24)' },
  { base: '#cc4f82', mid: '#ef95b5', light: '#f9c5d6', edge: '#fff0f5', vein: 'rgba(200,82,128,0.2)' },
  { base: '#b02f64', mid: '#e3739d', light: '#f3a8c2', edge: '#fbd8e4', vein: 'rgba(180,50,100,0.26)' },
];

function petalPath(ctx, L, W, notch, r) {
  const w = W * L, a = 1 + (r() - 0.5) * 0.12, b = 1 + (r() - 0.5) * 0.12, n = -L * (1 - notch);
  ctx.beginPath();
  ctx.moveTo(0, 0);
  ctx.bezierCurveTo(w * 0.22 * a, -L * 0.12, w * 1.02 * a, -L * 0.34, w * 0.98 * a, -L * 0.68);
  ctx.bezierCurveTo(w * 0.95 * a, -L * 0.93, w * 0.55, -L * 1.01, w * 0.2, -L * 0.99);
  ctx.quadraticCurveTo(w * 0.05, -L * 0.985, 0, n);
  ctx.quadraticCurveTo(-w * 0.05, -L * 0.985, -w * 0.2, -L * 0.99);
  ctx.bezierCurveTo(-w * 0.55, -L * 1.01, -w * 0.95 * b, -L * 0.93, -w * 0.98 * b, -L * 0.68);
  ctx.bezierCurveTo(-w * 1.02 * b, -L * 0.34, -w * 0.22 * b, -L * 0.12, 0, 0);
  ctx.closePath();
}

// one petal, base at the origin, pointing up (-y)
export function drawPetal(ctx, L, r, tone = TONES[0], opts = {}) {
  const W = opts.width ?? 0.44 + r() * 0.08, notch = opts.notch ?? 0.04 + r() * 0.05;
  ctx.save();
  petalPath(ctx, L, W, notch, r);
  if (opts.shadow !== false) {
    ctx.shadowColor = 'rgba(105,25,60,0.30)'; ctx.shadowBlur = L * 0.07; ctx.shadowOffsetY = L * 0.025;
  }
  const g = ctx.createRadialGradient(0, L * 0.05, 0, 0, -L * 0.25, L * 1.08);
  g.addColorStop(0, tone.base); g.addColorStop(0.2, tone.mid); g.addColorStop(0.6, tone.light); g.addColorStop(1, tone.edge);
  ctx.fillStyle = g; ctx.fill();
  ctx.shadowColor = 'transparent';
  ctx.clip();
  // fine veins fanning out from the base
  ctx.lineCap = 'round';
  const nv = 15;
  ctx.globalAlpha = 0.75;
  for (let i = 0; i < nv; i++) {
    const a = (i / (nv - 1) - 0.5) * 1.7 + (r() - 0.5) * 0.08, reach = 0.7 + r() * 0.2;
    const vg = ctx.createLinearGradient(0, 0, 0, -L);
    vg.addColorStop(0, tone.vein); vg.addColorStop(reach, 'rgba(255,255,255,0)');
    ctx.strokeStyle = vg; ctx.lineWidth = L * (0.004 + r() * 0.003);
    ctx.beginPath(); ctx.moveTo(0, -L * 0.03);
    ctx.quadraticCurveTo(Math.sin(a) * L * 0.18, -L * 0.45, Math.sin(a) * L * W * 0.95, -L * (0.95 - Math.abs(a) * 0.15));
    ctx.stroke();
  }
  ctx.globalAlpha = 1;
  // silky texture, a lit side and a soft fold
  for (let k = 0; k < 90; k++) {
    ctx.fillStyle = r() < 0.5 ? 'rgba(255,255,255,0.05)' : 'rgba(190,70,115,0.035)';
    ctx.beginPath(); ctx.ellipse((r() - 0.5) * L * W * 1.6, -r() * L, L * (0.01 + r() * 0.03), L * (0.004 + r() * 0.012), r() * 3, 0, 7); ctx.fill();
  }
  const s = ctx.createLinearGradient(-L * W, 0, L * W, 0);
  s.addColorStop(0, 'rgba(120,30,70,0.10)'); s.addColorStop(0.45, 'rgba(255,255,255,0)'); s.addColorStop(0.7, 'rgba(255,255,255,0.16)'); s.addColorStop(1, 'rgba(255,255,255,0.02)');
  ctx.fillStyle = s; ctx.fillRect(-L, -L * 1.1, L * 2, L * 1.2);
  ctx.restore();
}

export function drawBlossom(ctx, x, y, R, rot, tilt, r, tone = TONES[0]) {
  ctx.save(); ctx.translate(x, y); ctx.rotate(rot); ctx.scale(1, tilt);
  const start = r() * 6.28;
  for (let i = 0; i < 5; i++) {
    ctx.save(); ctx.rotate(start + i * Math.PI * 2 / 5 + (r() - 0.5) * 0.22);
    drawPetal(ctx, R * (0.9 + r() * 0.18), r, tone);
    ctx.restore();
  }
  // the cup and the green-red eye
  const cg = ctx.createRadialGradient(0, 0, 0, 0, 0, R * 0.26);
  cg.addColorStop(0, '#7d8a2c'); cg.addColorStop(0.25, '#a8355e'); cg.addColorStop(0.6, 'rgba(214,86,128,0.55)'); cg.addColorStop(1, 'rgba(240,150,180,0)');
  ctx.fillStyle = cg; ctx.beginPath(); ctx.arc(0, 0, R * 0.26, 0, 7); ctx.fill();
  // stamens: pale filaments with golden anthers
  const n = 24 + Math.floor(r() * 10);
  ctx.lineCap = 'round';
  for (let k = 0; k < n; k++) {
    const a = r() * 6.283, len = R * (0.24 + r() * 0.24), bend = (r() - 0.5) * 0.5;
    const ex = Math.cos(a) * len, ey = Math.sin(a) * len;
    ctx.strokeStyle = r() < 0.7 ? 'rgba(255,238,244,0.95)' : 'rgba(236,150,180,0.9)';
    ctx.lineWidth = R * 0.011;
    ctx.beginPath(); ctx.moveTo(Math.cos(a) * R * 0.05, Math.sin(a) * R * 0.05);
    ctx.quadraticCurveTo(Math.cos(a + bend) * len * 0.6, Math.sin(a + bend) * len * 0.6, ex, ey); ctx.stroke();
    ctx.fillStyle = '#b9782a'; ctx.beginPath(); ctx.arc(ex, ey + R * 0.006, R * 0.026, 0, 7); ctx.fill();
    ctx.fillStyle = r() < 0.5 ? '#f5c94f' : '#f0b53c'; ctx.beginPath(); ctx.arc(ex, ey, R * 0.022, 0, 7); ctx.fill();
  }
  ctx.strokeStyle = 'rgba(190,210,120,0.95)'; ctx.lineWidth = R * 0.016;
  ctx.beginPath(); ctx.moveTo(0, 0); ctx.lineTo(R * 0.03, -R * 0.2); ctx.stroke();
  ctx.fillStyle = '#d7e08a'; ctx.beginPath(); ctx.arc(R * 0.03, -R * 0.2, R * 0.022, 0, 7); ctx.fill();
  ctx.restore();
}

function drawBud(ctx, x, y, R, rot, r) {
  ctx.save(); ctx.translate(x, y); ctx.rotate(rot);
  const g = ctx.createLinearGradient(0, -R, 0, R);
  g.addColorStop(0, '#f6b4ca'); g.addColorStop(0.6, '#d9618d'); g.addColorStop(1, '#a8355e');
  ctx.fillStyle = g; ctx.beginPath(); ctx.ellipse(0, -R * 0.2, R * 0.55, R * 0.85, 0, 0, 7); ctx.fill();
  ctx.strokeStyle = 'rgba(160,40,90,0.35)'; ctx.lineWidth = R * 0.05;
  ctx.beginPath(); ctx.moveTo(0, R * 0.5); ctx.quadraticCurveTo(R * 0.25, -R * 0.2, 0, -R * 1.0); ctx.stroke();
  ctx.fillStyle = '#6f7d2e';
  for (let i = -1; i <= 1; i++) { ctx.beginPath(); ctx.ellipse(i * R * 0.28, R * 0.5, R * 0.18, R * 0.42, i * 0.5, 0, 7); ctx.fill(); }
  ctx.restore();
}

// ------------------------------------------------------------------ leaves

const LEAF_TONES = [
  { dark: '#2f5a1f', mid: '#4f8a2f', light: '#7fb24a', vein: 'rgba(214,236,160,0.42)', stalk: '#8b4a3a' },
  { dark: '#3a5a22', mid: '#5f8f36', light: '#93bf58', vein: 'rgba(225,240,170,0.40)', stalk: '#93503c' },
  { dark: '#4a3a22', mid: '#7a6234', light: '#a8894a', vein: 'rgba(240,220,170,0.35)', stalk: '#8a3e36' }, // young bronze leaf
];

// a cherry leaf: ovate, drawn-out tip, finely serrated; base at the origin pointing up (-y)
export function drawLeaf(ctx, x, y, L, ang, r, tone = LEAF_TONES[0], opts = {}) {
  ctx.save(); ctx.translate(x, y); ctx.rotate(ang);
  const W = L * (0.22 + r() * 0.05), bendA = (r() - 0.5) * 0.12 * L, teeth = 30 + Math.floor(r() * 10);
  const f = t => W * Math.pow(Math.max(0, Math.sin(Math.PI * Math.pow(t, 0.68))), 1 + 0.9 * t);
  const bend = t => bendA * Math.sin(Math.PI * t);
  const saw = (t, ph) => { const u = (t * teeth + ph) % 1; return Math.pow(u, 1.8); };
  const ph1 = r(), ph2 = r(), STEPS = 180;
  // stalk
  ctx.strokeStyle = tone.stalk; ctx.lineCap = 'round'; ctx.lineWidth = L * 0.022;
  ctx.beginPath(); ctx.moveTo(0, 0); ctx.quadraticCurveTo(L * 0.02, L * 0.08, -L * 0.01, L * 0.17); ctx.stroke();
  const path = () => {
    ctx.beginPath(); ctx.moveTo(0, 0);
    for (let i = 1; i <= STEPS; i++) { const t = i / STEPS, e = f(t) + (t > 0.05 && t < 0.97 ? W * 0.03 * saw(t, ph1) : 0); ctx.lineTo(bend(t) + e, -t * L); }
    for (let i = STEPS; i >= 0; i--) { const t = i / STEPS, e = f(t) + (t > 0.05 && t < 0.97 ? W * 0.03 * saw(t, ph2) : 0); ctx.lineTo(bend(t) - e, -t * L); }
    ctx.closePath();
  };
  path();
  if (opts.shadow !== false) { ctx.shadowColor = 'rgba(10,25,5,0.35)'; ctx.shadowBlur = L * 0.04; ctx.shadowOffsetY = L * 0.015; }
  const g = ctx.createLinearGradient(-W, 0, W, 0);
  g.addColorStop(0, tone.dark); g.addColorStop(0.47, tone.mid); g.addColorStop(0.53, tone.light); g.addColorStop(1, tone.mid);
  ctx.fillStyle = g; ctx.fill();
  ctx.shadowColor = 'transparent';
  ctx.save(); ctx.clip();
  // light through the middle of the blade, darker toward the tip and edges
  const rg = ctx.createRadialGradient(bend(0.4), -L * 0.4, 0, bend(0.4), -L * 0.4, L * 0.6);
  rg.addColorStop(0, 'rgba(200,230,120,0.22)'); rg.addColorStop(1, 'rgba(20,40,10,0.25)');
  ctx.fillStyle = rg; ctx.fillRect(-W * 1.5, -L * 1.05, W * 3, L * 1.1);
  // mottling
  for (let k = 0; k < 260; k++) {
    ctx.fillStyle = r() < 0.5 ? 'rgba(230,255,170,0.045)' : 'rgba(15,35,5,0.05)';
    ctx.beginPath(); ctx.ellipse((r() - 0.5) * W * 2, -r() * L, L * (0.006 + r() * 0.02), L * (0.004 + r() * 0.012), r() * 3, 0, 7); ctx.fill();
  }
  // secondary veins, each with a shadow line for relief, and a faint net between them
  ctx.lineCap = 'round';
  for (let i = 0; i < 10; i++) {
    const t0 = 0.07 + i * 0.085, t1 = Math.min(0.98, t0 + 0.17);
    for (const side of [1, -1]) {
      const x0 = bend(t0), y0 = -t0 * L, x1 = bend(t1) + side * f(t1) * 0.92, y1 = -t1 * L, cx = bend(t0) + side * f(t0) * 0.5, cy = -(t0 + 0.04) * L;
      ctx.strokeStyle = 'rgba(15,35,5,0.20)'; ctx.lineWidth = L * 0.006;
      ctx.beginPath(); ctx.moveTo(x0, y0 + L * 0.004); ctx.quadraticCurveTo(cx, cy + L * 0.004, x1, y1 + L * 0.004); ctx.stroke();
      ctx.strokeStyle = tone.vein; ctx.lineWidth = L * 0.0045;
      ctx.beginPath(); ctx.moveTo(x0, y0); ctx.quadraticCurveTo(cx, cy, x1, y1); ctx.stroke();
    }
  }
  ctx.strokeStyle = 'rgba(220,240,170,0.10)'; ctx.lineWidth = L * 0.002;
  for (let k = 0; k < 120; k++) {
    const t = 0.05 + r() * 0.9, sx = bend(t) + (r() - 0.5) * 2 * f(t) * 0.9, sy = -t * L;
    ctx.beginPath(); ctx.moveTo(sx, sy); ctx.lineTo(sx + (r() - 0.5) * L * 0.05, sy + (r() - 0.5) * L * 0.05); ctx.stroke();
  }
  // waxy sheen
  const sh = ctx.createLinearGradient(-W, -L * 0.8, W, -L * 0.2);
  sh.addColorStop(0, 'rgba(255,255,255,0)'); sh.addColorStop(0.55, 'rgba(255,255,240,0.13)'); sh.addColorStop(0.7, 'rgba(255,255,255,0)');
  ctx.fillStyle = sh; ctx.fillRect(-W * 1.5, -L * 1.05, W * 3, L * 1.1);
  ctx.restore();
  // midrib, tapering
  for (let i = 0; i < 24; i++) {
    const t0 = i / 24 * 0.96, t1 = (i + 1) / 24 * 0.96;
    ctx.strokeStyle = 'rgba(225,238,170,0.8)'; ctx.lineWidth = L * 0.016 * (1 - t0 * 0.85);
    ctx.beginPath(); ctx.moveTo(bend(t0), -t0 * L); ctx.lineTo(bend(t1), -t1 * L); ctx.stroke();
  }
  path(); ctx.strokeStyle = 'rgba(20,40,8,0.45)'; ctx.lineWidth = L * 0.004; ctx.stroke();
  ctx.restore();
}

function twig(ctx, pts, w) {
  // tapering bark: thick at the first point, thin at the last
  ctx.lineCap = 'round';
  for (let i = 0; i < pts.length - 1; i++) {
    const k = i / (pts.length - 1);
    ctx.strokeStyle = '#4a3129'; ctx.lineWidth = w * (1 - k * 0.6);
    ctx.beginPath(); ctx.moveTo(pts[i][0], pts[i][1]); ctx.lineTo(pts[i + 1][0], pts[i + 1][1]); ctx.stroke();
    ctx.strokeStyle = 'rgba(170,130,110,0.4)'; ctx.lineWidth = w * (1 - k * 0.6) * 0.3;
    ctx.beginPath(); ctx.moveTo(pts[i][0], pts[i][1] - w * 0.18); ctx.lineTo(pts[i + 1][0], pts[i + 1][1] - w * 0.18); ctx.stroke();
  }
}
function pedicel(ctx, x0, y0, x1, y1, w) {
  ctx.strokeStyle = '#6f8a36'; ctx.lineWidth = w; ctx.lineCap = 'round';
  ctx.beginPath(); ctx.moveTo(x0, y0); ctx.quadraticCurveTo((x0 + x1) / 2 + (y1 - y0) * 0.15, (y0 + y1) / 2, x1, y1); ctx.stroke();
}

// ------------------------------------------------------------------ the atlas

// 4 x 2 tiles: 0-4 blossom clusters, 5-6 leaf sprigs, 7 = four singles (petal, blossom, leaf, petal)
export const TILES = { blossoms: [0, 1, 2, 3, 4], sprigs: [5, 6], singles: [8, 9, 10, 11] };

function drawCluster(ctx, T, r, tone) {
  // a twig across the top, blossoms hanging off it on long stalks, a young leaf or two behind
  const y0 = T * (0.12 + r() * 0.08);
  const knot = [T * (0.4 + r() * 0.2), y0 + T * 0.04];
  twig(ctx, [[T * 0.08, y0 - T * 0.02], [T * 0.3, y0 + T * 0.01], knot, [T * 0.88, y0 + T * 0.06 * (r() - 0.3)]], T * 0.018);
  const nLeaves = 1 + Math.floor(r() * 2);
  for (let i = 0; i < nLeaves; i++) drawLeaf(ctx, knot[0] + (r() - 0.5) * T * 0.1, knot[1], T * (0.38 + r() * 0.12), (r() < 0.5 ? -1 : 1) * (0.9 + r() * 0.9) + Math.PI, r, LEAF_TONES[Math.floor(r() * 3)]);
  const n = 4 + Math.floor(r() * 3), spots = [];
  for (let i = 0; i < n; i++) {
    const a = Math.PI * (0.1 + 0.8 * (i + r() * 0.6) / n), d = T * (0.3 + r() * 0.3);
    spots.push([knot[0] + Math.cos(a) * d * 1.05, knot[1] + Math.sin(a) * d]);
  }
  spots.sort((a, b) => a[1] - b[1]);
  for (const [x, y] of spots) pedicel(ctx, knot[0], knot[1], x, y, T * 0.008);
  const buds = r() < 0.6 ? 1 : 0;
  for (let i = 0; i < buds; i++) { const x = knot[0] + (r() - 0.5) * T * 0.5, y = knot[1] + T * 0.18; pedicel(ctx, knot[0], knot[1], x, y, T * 0.007); drawBud(ctx, x, y, T * 0.04, (r() - 0.5), r); }
  for (const [x, y] of spots) {
    const R = T * (0.12 + r() * 0.035);
    drawBlossom(ctx, Math.min(T - R, Math.max(R, x)), Math.min(T - R, y), R, r() * 6.3, 0.62 + r() * 0.38, r, tone);
  }
}
function drawSprig(ctx, T, r) {
  const pts = [[T * 0.08, T * 0.95], [T * 0.35, T * 0.62], [T * 0.6, T * 0.38], [T * 0.92, T * 0.06]];
  twig(ctx, pts, T * 0.016);
  for (let i = 0; i < 5; i++) {
    const k = 0.15 + i * 0.17, x = lerp(pts[0][0], pts[3][0], k), y = lerp(pts[0][1], pts[3][1], k);
    drawLeaf(ctx, x, y, T * (0.34 + r() * 0.12), (i % 2 ? 1 : -1) * (0.7 + r() * 0.5) + 0.75, r, LEAF_TONES[r() < 0.75 ? Math.floor(r() * 2) : 2]);
  }
  if (r() < 0.8) drawBlossom(ctx, T * (0.55 + r() * 0.2), T * (0.55 + r() * 0.2), T * 0.11, r() * 6, 0.8, r, TONES[1]);
}

export function buildAtlas(T = 768, seed = 4242) {
  const cols = 4, rows = 2, W = T * cols, H = T * rows, pad = Math.round(T * 0.012);
  const cv = document.createElement('canvas'); cv.width = W; cv.height = H;
  const ctx = cv.getContext('2d');
  const r = rand(seed);
  const box = (i, fn) => {
    const x = (i % cols) * T, y = Math.floor(i / cols) * T;
    ctx.save(); ctx.beginPath(); ctx.rect(x + pad, y + pad, T - pad * 2, T - pad * 2); ctx.clip();
    ctx.translate(x + pad, y + pad); fn(T - pad * 2); ctx.restore();
  };
  for (const i of TILES.blossoms) box(i, t => drawCluster(ctx, t, r, TONES[i % 3]));
  for (const i of TILES.sprigs) box(i, t => drawSprig(ctx, t, r));
  // singles in the last tile, each in a quarter
  const h = T / 2, sx = 3 * T, sy = T;
  const quarter = (qx, qy, fn) => { ctx.save(); ctx.beginPath(); ctx.rect(sx + qx * h + pad, sy + qy * h + pad, h - pad * 2, h - pad * 2); ctx.clip(); ctx.translate(sx + qx * h, sy + qy * h); fn(h); ctx.restore(); };
  quarter(0, 0, q => { ctx.translate(q / 2, q * 0.92); drawPetal(ctx, q * 0.84, r, TONES[0], { shadow: false }); });
  quarter(1, 0, q => drawBlossom(ctx, q / 2, q / 2, q * 0.44, r() * 6, 1, r, TONES[1]));
  quarter(0, 1, q => drawLeaf(ctx, q * 0.5, q * 0.94, q * 0.86, 0.05, r, LEAF_TONES[0], { shadow: false }));
  quarter(1, 1, q => { ctx.translate(q / 2, q * 0.92); drawPetal(ctx, q * 0.84, r, TONES[2], { shadow: false }); });

  // Fill fully transparent pixels with the tile's average colour, so mipmaps don't fringe dark.
  const img = ctx.getImageData(0, 0, W, H), d = img.data;
  const tileRects = [];
  for (let ty = 0; ty < rows; ty++) for (let tx = 0; tx < cols; tx++) tileRects.push([tx * T, ty * T, T, T]);
  for (const [x0, y0, tw, th] of tileRects) {
    let R = 0, G = 0, B = 0, n = 0;
    for (let y = y0; y < y0 + th; y += 3) for (let x = x0; x < x0 + tw; x += 3) { const o = (y * W + x) * 4; if (d[o + 3] > 200) { R += d[o]; G += d[o + 1]; B += d[o + 2]; n++; } }
    if (!n) continue; R /= n; G /= n; B /= n;
    for (let y = y0; y < y0 + th; y++) for (let x = x0; x < x0 + tw; x++) { const o = (y * W + x) * 4; if (d[o + 3] < 10) { d[o] = R; d[o + 1] = G; d[o + 2] = B; } }
  }
  const tex = new THREE.DataTexture(d, W, H, THREE.RGBAFormat);
  tex.colorSpace = THREE.SRGBColorSpace;
  tex.generateMipmaps = true; tex.minFilter = THREE.LinearMipmapLinearFilter; tex.magFilter = THREE.LinearFilter;
  tex.anisotropy = 8; tex.needsUpdate = true;
  // tile rects in texture space (v = 0 is the top row of the drawing)
  const rect = i => {
    if (i < 8) return [(i % cols) / cols, Math.floor(i / cols) / rows, 1 / cols, 1 / rows];
    const q = i - 8; return [(3 + (q % 2) * 0.5) / cols, (1 + Math.floor(q / 2) * 0.5) / rows, 0.5 / cols, 0.5 / rows];
  };
  return { tex, rect, size: [W, H] };
}

// ------------------------------------------------------------------ materials

const UV_REMAP = `#include <uv_vertex>
  vMapUv = vec2(aTile.x + uv.x * aTile.z, aTile.y + (1.0 - uv.y) * aTile.w);`;

// Lambert material whose instances each pick an atlas tile (instanced attribute aTile)
export function tiledMaterial(atlas, extra = {}, Base = THREE.MeshLambertMaterial) {
  const m = new Base({ map: atlas.tex, alphaTest: 0.5, side: THREE.DoubleSide, ...extra });
  m.onBeforeCompile = sh => {
    sh.vertexShader = sh.vertexShader.replace('#include <common>', '#include <common>\nattribute vec4 aTile;').replace('#include <uv_vertex>', UV_REMAP);
  };
  m.customProgramCacheKey = () => 'tiled-' + m.type;
  return m;
}

// The canopy: tiles, soft normals pointing out of the crown, wind, light through the petals,
// alpha that holds up in the distance, and cards that dissolve right at the lens.
export function canopyMaterials(atlas, U) {
  const m = new THREE.MeshLambertMaterial({ map: atlas.tex, alphaTest: 0.5, side: THREE.DoubleSide });
  m.onBeforeCompile = sh => {
    Object.assign(sh.uniforms, U);
    sh.vertexShader = sh.vertexShader
      .replace('#include <common>', `#include <common>
        attribute vec4 aTile; attribute vec3 aDir;
        uniform float uTime, uWind;
        varying float vLeafD; varying vec3 vWorld;`)
      .replace('#include <uv_vertex>', UV_REMAP)
      .replace('#include <defaultnormal_vertex>', `#include <defaultnormal_vertex>
        transformedNormal = normalize(mix(normalize(transformedNormal), normalMatrix * aDir, 0.72));`)
      .replace('#include <project_vertex>', `
        vec4 mvPosition = vec4(transformed, 1.0);
        #ifdef USE_INSTANCING
          mvPosition = instanceMatrix * mvPosition;
          vec3 iorg = vec3(instanceMatrix[3]);
        #else
          vec3 iorg = vec3(0.0);
        #endif
        float ph = dot(iorg, vec3(0.43, 0.31, 0.37));
        float tip = 0.35 + 0.65 * (1.0 - uv.y);
        mvPosition.xyz += vec3(sin(uTime * 1.35 + ph) + 0.45 * sin(uTime * 3.7 + ph * 1.7),
                               0.6 * sin(uTime * 2.3 + ph * 1.3),
                               cos(uTime * 1.05 + ph * 0.9) + 0.35 * sin(uTime * 4.1 + ph)) * uWind * tip;
        vWorld = (modelMatrix * mvPosition).xyz;
        mvPosition = modelViewMatrix * mvPosition;
        gl_Position = projectionMatrix * mvPosition;
        vLeafD = length(mvPosition.xyz);`);
    sh.fragmentShader = sh.fragmentShader
      .replace('#include <common>', `#include <common>
        uniform vec3 uSunDir, uSunCol; uniform vec2 uAtlas;
        varying float vLeafD; varying vec3 vWorld;`)
      .replace('#include <alphatest_fragment>', `
        vec2 tdx = dFdx(vMapUv * uAtlas), tdy = dFdy(vMapUv * uAtlas);
        float lod = max(0.0, 0.5 * log2(max(dot(tdx, tdx), dot(tdy, tdy))));
        diffuseColor.a = clamp(diffuseColor.a * (1.0 + lod * 0.3), 0.0, 1.0);
        if (diffuseColor.a < 0.5) discard;
        float leafN = fract(sin(dot(floor(gl_FragCoord.xy), vec2(12.9898, 78.233))) * 43758.5453);
        if (leafN > smoothstep(0.3, 1.0, vLeafD)) discard;`)
      .replace('#include <normal_fragment_begin>', `
        float faceDirection = gl_FrontFacing ? 1.0 : -1.0;
        vec3 normal = normalize(vNormal);
        vec3 nonPerturbedNormal = normal;`)
      .replace('#include <opaque_fragment>', `
        vec3 Vd = normalize(vWorld - cameraPosition);
        float back = pow(max(dot(Vd, uSunDir), 0.0), 3.0);
        outgoingLight += diffuseColor.rgb * uSunCol * (0.32 * back + 0.06);
        #include <opaque_fragment>`);
  };
  m.customProgramCacheKey = () => 'canopy';
  const depth = new THREE.MeshDepthMaterial({ depthPacking: THREE.RGBADepthPacking, map: atlas.tex, alphaTest: 0.5 });
  depth.onBeforeCompile = sh => {
    sh.vertexShader = sh.vertexShader.replace('#include <common>', '#include <common>\nattribute vec4 aTile;').replace('#include <uv_vertex>', UV_REMAP);
  };
  depth.customProgramCacheKey = () => 'canopy-depth';
  return { material: m, depth };
}

// ------------------------------------------------------------------ big single pieces for the lens

export function lensPiece(kind, size, seed) {
  const cv = document.createElement('canvas'); cv.width = cv.height = size;
  const ctx = cv.getContext('2d'), r = rand(seed);
  if (kind === 'leaf') drawLeaf(ctx, size * 0.5 + (r() - 0.5) * size * 0.1, size * 0.93, size * 0.84, (r() - 0.5) * 0.3, r, LEAF_TONES[Math.floor(r() * 2)], { shadow: false });
  else if (kind === 'blossom') drawBlossom(ctx, size / 2, size / 2, size * 0.44, r() * 6, 0.85 + r() * 0.15, r, TONES[Math.floor(r() * 3)]);
  else { ctx.translate(size / 2, size * 0.92); drawPetal(ctx, size * 0.84, r, TONES[Math.floor(r() * 3)], { shadow: false }); }
  return cv;
}
