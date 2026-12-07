// Close-up foliage for the lens, rendered per pixel: each piece gets a height field (blade curl,
// midrib, sunken veins, a fine vein net, creases) that is lit with soft diffuse light, a waxy or
// silky highlight and light passing through the tissue. Runs in a worker when it can.

export function rand(seed) {
  let s = (seed >>> 0) || 1;
  return () => { s ^= s << 13; s >>>= 0; s ^= s >>> 17; s ^= s << 5; s >>>= 0; return s / 4294967296; };
}
const clamp01 = x => x < 0 ? 0 : x > 1 ? 1 : x;
const sstep = (a, b, x) => { const t = clamp01((x - a) / (b - a)); return t * t * (3 - 2 * t); };
const mix3 = (a, b, t) => [a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t];
const mk = (w, h) => typeof OffscreenCanvas !== 'undefined' ? new OffscreenCanvas(w, h) : Object.assign(document.createElement('canvas'), { width: w, height: h });

function noiseGen(seed) {
  const r = rand(seed), T = new Float32Array(65536);
  for (let i = 0; i < T.length; i++) T[i] = r();
  const n = (x, y) => {
    const xi = Math.floor(x), yi = Math.floor(y), fx = x - xi, fy = y - yi;
    const u = fx * fx * (3 - 2 * fx), v = fy * fy * (3 - 2 * fy);
    const x0 = xi & 255, y0 = yi & 255, x1 = (x0 + 1) & 255, y1 = (y0 + 1) & 255;
    const a = T[(y0 << 8) | x0], b = T[(y0 << 8) | x1], c = T[(y1 << 8) | x0], d = T[(y1 << 8) | x1];
    return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v;
  };
  const fbm = (x, y, o = 4) => { let s = 0, a = 0.5, f = 1, t = 0; for (let i = 0; i < o; i++) { s += a * n(x * f + i * 17, y * f + i * 31); t += a; a *= 0.5; f *= 2.03; } return s / t; };
  // cell edges (F2 - F1 of a jittered grid): the polygon mesh of a leaf's finest veins
  const cells = (x, y) => {
    const xi = Math.floor(x), yi = Math.floor(y);
    let f1 = 9, f2 = 9;
    for (let j = -1; j <= 1; j++) for (let i = -1; i <= 1; i++) {
      const cx = xi + i, cy = yi + j, h = ((cy & 255) << 8) | (cx & 255);
      const px = cx + T[h] * 0.9, py = cy + T[(h * 7 + 13) & 65535] * 0.9;
      const d = (px - x) * (px - x) + (py - y) * (py - y);
      if (d < f1) { f2 = f1; f1 = d; } else if (d < f2) f2 = d;
    }
    return Math.sqrt(f2) - Math.sqrt(f1);
  };
  return { n, fbm, cells };
}

// Light the height field H (pixels) with colours C (0..1 per channel) and coverage A.
function shade(S, H, C, A, V, o) {
  const out = new Uint8ClampedArray(S * S * 4);
  let lx = -0.48, ly = -0.62, lz = 0.62; const ll = Math.hypot(lx, ly, lz); lx /= ll; ly /= ll; lz /= ll;
  let hx = lx, hy = ly, hz = lz + 1; const hl = Math.hypot(hx, hy, hz); hx /= hl; hy /= hl; hz /= hl;
  for (let y = 1; y < S - 1; y++) for (let x = 1; x < S - 1; x++) {
    const i = y * S + x, a = A[i]; if (a <= 0) continue;
    const h = H[i];
    const hl_ = A[i - 1] > 0 ? H[i - 1] : h, hr = A[i + 1] > 0 ? H[i + 1] : h, hu = A[i - S] > 0 ? H[i - S] : h, hd = A[i + S] > 0 ? H[i + S] : h;
    let nx = -(hr - hl_) * 0.5, ny = -(hd - hu) * 0.5, nz = 1; const nl = Math.hypot(nx, ny, nz); nx /= nl; ny /= nl; nz /= nl;
    const ndl = nx * lx + ny * ly + nz * lz;
    const diff = o.wrap ? Math.pow(clamp01(ndl * 0.5 + 0.5), 1.4) : Math.max(0, ndl);
    const spec = Math.pow(Math.max(0, nx * hx + ny * hy + nz * hz), o.specPow) * o.spec * (1 - V[i] * 0.5);
    const tr = o.trans * (1 - o.transVein * V[i]);
    // edge: tissue is thinner and catches less light right at the rim
    const edge = A[i - 1] < 1 || A[i + 1] < 1 || A[i - S] < 1 || A[i + S] < 1 ? o.rim : 1;
    const k = i * 3, j = i * 4;
    for (let c = 0; c < 3; c++) {
      const base = C[k + c];
      const v = base * (o.amb + o.diff * diff) * edge + base * o.transCol[c] * tr + spec * o.specCol[c];
      out[j + c] = Math.round(255 * Math.pow(clamp01(v), 1 / 1.08));
    }
    out[j + 3] = Math.round(255 * a * o.alpha);
  }
  const cv = mk(S, S); cv.getContext('2d').putImageData(new ImageData(out, S, S), 0, 0);
  return cv;
}

// ------------------------------------------------------------------ cherry leaf

export function renderLeaf(S, seed, bronze = false) {
  const r = rand(seed), N = noiseGen(seed * 7 + 1);
  const L = S * 0.84, W = L * (0.2 + r() * 0.04), bx = S * (0.5 + (r() - 0.5) * 0.04), by = S * 0.94;
  const ang = (r() - 0.5) * 0.2, ca = Math.cos(ang), sa = Math.sin(ang);
  const bendA = (r() - 0.5) * 0.1 * L, teeth = 40 + Math.floor(r() * 14), ph = [r(), r()];
  const f = t => t <= 0 || t >= 1 ? 0 : W * Math.pow(Math.sin(Math.PI * Math.pow(t, 0.66)), 1 + 0.8 * t);
  const NV = 10 + Math.floor(r() * 3);
  const pal = bronze
    ? { d: [0.36, 0.22, 0.12], l: [0.62, 0.44, 0.22], v: [0.80, 0.66, 0.42], y: [0.66, 0.46, 0.20] }
    : { d: [0.13, 0.30, 0.08], l: [0.36, 0.56, 0.16], v: [0.62, 0.76, 0.36], y: [0.58, 0.60, 0.18] };
  const H = new Float32Array(S * S), A = new Float32Array(S * S), C = new Float32Array(S * S * 3), V = new Float32Array(S * S);
  const stalkW = L * 0.011, hs = S * 0.022;
  for (let py = 0; py < S; py++) for (let px = 0; px < S; px++) {
    const dx = px + 0.5 - bx, dy = py + 0.5 - by;
    const t = (dx * sa - dy * ca) / L, across = dx * ca + dy * sa;
    if (t < -0.2 || t > 1.01) continue;
    const b = bendA * Math.sin(Math.PI * clamp01(t)), xr = across - b, ax = Math.abs(xr);
    let cov = 0, stalk = false;
    if (t > 0) {
      const u = (t * teeth + ph[xr > 0 ? 0 : 1]) % 1;
      const serr = t > 0.05 && t < 0.96 ? W * 0.024 * Math.pow(u, 1.8) : 0;
      cov = clamp01(f(t) + serr - ax + 0.5);
    }
    if (t < 0.04 && t > -0.17) { const c2 = clamp01(stalkW * (1 - Math.max(0, -t) * 1.5) - ax + 0.5); if (c2 > cov) { cov = c2; stalk = true; } }
    if (cov <= 0) continue;
    const i = py * S + px, k = i * 3; A[i] = cov;
    if (stalk) {
      const q = clamp01(ax / stalkW);
      H[i] = Math.sqrt(1 - q * q) * stalkW * 0.9;
      const c = mix3([0.52, 0.22, 0.16], [0.36, 0.42, 0.14], clamp01(t * 6 + 1));
      C[k] = c[0]; C[k + 1] = c[1]; C[k + 2] = c[2]; V[i] = 1;
      continue;
    }
    const fw = Math.max(f(t), 1e-3), q = Math.min(1, ax / fw);
    const mw = L * (0.0062 * (1 - 0.75 * t) + 0.0016);
    const mid = 1 - sstep(mw * 0.45, mw, ax);
    const pv = (t - 0.2 * Math.pow(q, 0.8)) * NV + (xr > 0 ? 0 : 0.37);
    const fr = pv - Math.floor(pv), dist = Math.min(fr, 1 - fr), vw = 0.045 - 0.028 * q;
    let sv = 1 - sstep(vw * 0.3, vw, dist);
    sv *= sstep(0.97, 0.8, q) * sstep(0.03, 0.09, t) * sstep(0.97, 0.88, t) * sstep(0, 0.06, q);
    const wx = px + (N.n(px * 0.01, py * 0.01) - 0.5) * 30, wy = py + (N.n(px * 0.01 + 50, py * 0.01) - 0.5) * 30;
    const e1 = N.cells(wx / (S * 0.028), wy / (S * 0.028)), e2 = N.cells(wx / (S * 0.011) + 9, wy / (S * 0.011) + 3);
    const tv = Math.max(1 - sstep(0.02, 0.09, e1), 0.55 * (1 - sstep(0.02, 0.1, e2))) * (1 - sv) * (1 - mid) * sstep(0.99, 0.9, q);
    const vein = Math.max(mid, sv * 0.85, tv * 0.32);
    V[i] = vein;
    const pucker = N.fbm(px * 0.025, py * 0.025, 3);
    H[i] = (-0.55 * q * q + 0.25 * Math.sin(Math.PI * t) - 0.16 * sv - 0.035 * tv - 0.05 * mid + 0.1 * pucker) * hs;
    const mott = N.fbm(px * 0.005 + 3, py * 0.005 + 5, 4);
    let c = mix3(pal.d, pal.l, clamp01(0.18 + 0.62 * mott + 0.18 * (1 - q)));
    c = mix3(c, pal.v, vein * 0.72);
    c = mix3(c, pal.y, sstep(0.86, 1, q) * 0.22);
    const grain = (N.n(px * 0.6, py * 0.6) - 0.5) * 0.05;
    C[k] = c[0] + grain; C[k + 1] = c[1] + grain; C[k + 2] = c[2] + grain * 0.5;
  }
  return shade(S, H, C, A, V, {
    amb: 0.5, diff: 0.75, wrap: false, spec: 0.42, specPow: 55, specCol: [0.95, 1, 0.9],
    trans: 0.32, transVein: 0.55, transCol: [0.95, 1.15, 0.5], rim: 0.82, alpha: 1,
  });
}

// ------------------------------------------------------------------ sakura petal

const PETAL_TONES = [
  { base: [0.74, 0.22, 0.44], mid: [0.93, 0.58, 0.71], light: [0.97, 0.76, 0.83], tip: [0.99, 0.87, 0.91], vein: [0.86, 0.48, 0.62] },
  { base: [0.80, 0.30, 0.52], mid: [0.95, 0.66, 0.77], light: [0.98, 0.82, 0.87], tip: [1, 0.91, 0.94], vein: [0.89, 0.55, 0.68] },
  { base: [0.66, 0.15, 0.37], mid: [0.90, 0.48, 0.63], light: [0.95, 0.68, 0.77], tip: [0.98, 0.82, 0.87], vein: [0.82, 0.40, 0.55] },
];

// petal with its base at the bottom centre (x = S/2, y = 0.96 S), pointing up
export function renderPetal(S, seed, tone = PETAL_TONES[0]) {
  const r = rand(seed), N = noiseGen(seed * 13 + 5);
  const L = S * 0.9, W = L * (0.34 + r() * 0.05), bx = S / 2, by = S * 0.96;
  const skew = (r() - 0.5) * 0.12 * L, nd = 0.05 + r() * 0.05;
  const w = t => {
    if (t <= 0) return 0;
    if (t < 0.68) return W * (0.12 + 0.88 * Math.pow(Math.sin(Math.PI / 2 * t / 0.68), 0.8));
    const u = (t - 0.68) / 0.32; return W * Math.sqrt(Math.max(0, 1 - u * u * u * 0.9 - u * u * 0.1));
  };
  const H = new Float32Array(S * S), A = new Float32Array(S * S), C = new Float32Array(S * S * 3), V = new Float32Array(S * S);
  const hs = S * 0.03;
  for (let py = 0; py < S; py++) for (let px = 0; px < S; px++) {
    const t = (by - (py + 0.5)) / L; if (t <= 0 || t > 1.02) continue;
    const x = px + 0.5 - bx - skew * t * t, ww = w(Math.min(t, 1)), ax = Math.abs(x);
    const nq = Math.min(1, ax / (0.26 * W)), top = 1 - nd * (1 - nq * nq) * (1 - nq * nq);
    const cov = clamp01(Math.min(ww - ax, (top - t) * L) + 0.5);
    if (cov <= 0) continue;
    const i = py * S + px, k = i * 3; A[i] = cov;
    const q = ww > 1 ? x / ww : 0, aq = Math.abs(q);
    // veins fan out from the base and fork further up
    const nv = 5 + 6 * sstep(0.2, 0.8, t);
    const pv = q * nv + 0.6 * (N.fbm(px * 0.012, py * 0.006, 3) - 0.5);
    const fr = pv - Math.floor(pv), dist = Math.min(fr, 1 - fr);
    const vein = (1 - sstep(0.03, 0.1, dist)) * sstep(0.02, 0.15, t) * sstep(0.95, 0.55, t) * (0.55 + 0.45 * N.n(px * 0.05, py * 0.01));
    V[i] = vein;
    const crease = 1 - Math.abs(N.n(px * 0.012 + 7, py * 0.004) * 2 - 1);
    H[i] = (0.5 * q * q + 0.3 * Math.sin(Math.PI * t * 0.9) - 0.03 * vein + 0.12 * sstep(0.7, 1, crease) + 0.08 * N.fbm(px * 0.02, py * 0.02, 3)) * hs;
    let c = t < 0.18 ? mix3(tone.base, tone.mid, sstep(0, 0.18, t))
      : t < 0.55 ? mix3(tone.mid, tone.light, sstep(0.18, 0.55, t)) : mix3(tone.light, tone.tip, sstep(0.55, 1, t));
    c = mix3(c, tone.mid, sstep(0.82, 1, aq) * 0.28);
    c = mix3(c, tone.vein, vein * 0.16);
    const silk = (N.n(px * 0.35, py * 0.08) - 0.5) * 0.035;
    C[k] = c[0] + silk; C[k + 1] = c[1] + silk; C[k + 2] = c[2] + silk;
  }
  return shade(S, H, C, A, V, {
    amb: 0.62, diff: 0.42, wrap: true, spec: 0.12, specPow: 14, specCol: [1, 0.97, 0.98],
    trans: 0.26, transVein: 0.3, transCol: [1.0, 0.82, 0.86], rim: 0.93, alpha: 0.97,
  });
}

// ------------------------------------------------------------------ blossom

export function renderBlossom(S, seed, toneIx = 0) {
  const r = rand(seed), tone = PETAL_TONES[toneIx % 3];
  const cv = mk(S, S), x = cv.getContext('2d');
  const cx = S / 2, cy = S / 2, P = Math.round(S * 0.47);
  const start = r() * 6.283, order = [0, 1, 2, 3, 4].sort(() => r() - 0.5);
  x.save(); x.translate(cx, cy); x.scale(1, 0.86 + r() * 0.14);
  for (const i of order) {
    const petal = renderPetal(P, seed * 31 + i * 7, tone);
    x.save(); x.rotate(start + i * Math.PI * 2 / 5 + (r() - 0.5) * 0.2);
    x.shadowColor = 'rgba(90,20,50,0.32)'; x.shadowBlur = S * 0.018; x.shadowOffsetY = S * 0.004;
    const s = 0.92 + r() * 0.14;
    x.drawImage(petal, -P * s / 2, -P * 0.97 * s - S * 0.015, P * s, P * s);
    x.restore();
  }
  // the cup: olive green deep in the middle, flushing magenta
  const g = x.createRadialGradient(0, 0, 0, 0, 0, S * 0.1);
  g.addColorStop(0, 'rgba(120,130,40,1)'); g.addColorStop(0.35, 'rgba(160,40,80,0.95)'); g.addColorStop(0.75, 'rgba(205,85,125,0.45)'); g.addColorStop(1, 'rgba(230,140,170,0)');
  x.fillStyle = g; x.beginPath(); x.arc(0, 0, S * 0.1, 0, 7); x.fill();
  // stamens: filaments from the cup, anthers as little lit spheres
  const n = 30 + Math.floor(r() * 10);
  const stam = [];
  for (let k = 0; k < n; k++) { const a = r() * 6.283, len = S * (0.12 + r() * 0.11); stam.push([a, len, (r() - 0.5) * 0.5]); }
  stam.sort((a, b) => Math.sin(a[0]) - Math.sin(b[0]));
  x.lineCap = 'round';
  for (const [a, len, bend] of stam) {
    const ex = Math.cos(a) * len, ey = Math.sin(a) * len;
    const lg = x.createLinearGradient(0, 0, ex, ey);
    lg.addColorStop(0, 'rgba(190,60,100,0.95)'); lg.addColorStop(0.45, 'rgba(250,210,225,0.95)'); lg.addColorStop(1, 'rgba(255,246,248,0.95)');
    x.strokeStyle = lg; x.lineWidth = S * 0.0032;
    x.beginPath(); x.moveTo(Math.cos(a) * S * 0.02, Math.sin(a) * S * 0.02);
    x.quadraticCurveTo(Math.cos(a + bend) * len * 0.6, Math.sin(a + bend) * len * 0.6, ex, ey); x.stroke();
  }
  for (const [a, len] of stam) {
    const ex = Math.cos(a) * len, ey = Math.sin(a) * len, rr = S * (0.0065 + r() * 0.004);
    x.fillStyle = 'rgba(80,40,10,0.35)'; x.beginPath(); x.ellipse(ex + rr * 0.25, ey + rr * 0.35, rr * 1.15, rr * 0.95, a, 0, 7); x.fill();
    const ag = x.createRadialGradient(ex - rr * 0.35, ey - rr * 0.4, rr * 0.1, ex, ey, rr * 1.2);
    ag.addColorStop(0, '#fff3b8'); ag.addColorStop(0.35, '#f6c64a'); ag.addColorStop(0.8, '#c98a1c'); ag.addColorStop(1, '#8a5410');
    x.fillStyle = ag; x.beginPath(); x.ellipse(ex, ey, rr * 1.2, rr * 0.9, a, 0, 7); x.fill();
  }
  // pistil
  x.strokeStyle = '#c9d27a'; x.lineWidth = S * 0.006;
  x.beginPath(); x.moveTo(0, 0); x.quadraticCurveTo(S * 0.01, -S * 0.05, S * 0.006, -S * 0.11); x.stroke();
  const pg = x.createRadialGradient(S * 0.004, -S * 0.112, 0, S * 0.006, -S * 0.11, S * 0.012);
  pg.addColorStop(0, '#f4f7c4'); pg.addColorStop(1, '#a9b44e');
  x.fillStyle = pg; x.beginPath(); x.arc(S * 0.006, -S * 0.11, S * 0.011, 0, 7); x.fill();
  x.restore();
  return cv;
}


// ------------------------------------------------------------------ canopy atlas

function twig(ctx, pts, w) {
  ctx.lineCap = 'round';
  for (let i = 0; i < pts.length - 1; i++) {
    const k = i / (pts.length - 1), lw = w * (1 - k * 0.6);
    const g = ctx.createLinearGradient(pts[i][0], pts[i][1] - lw, pts[i][0], pts[i][1] + lw);
    g.addColorStop(0, '#9a7a6a'); g.addColorStop(0.45, '#6a4a3e'); g.addColorStop(1, '#4a3029');
    ctx.strokeStyle = g; ctx.lineWidth = lw;
    ctx.beginPath(); ctx.moveTo(pts[i][0], pts[i][1]); ctx.lineTo(pts[i + 1][0], pts[i + 1][1]); ctx.stroke();
  }
}
function pedicel(ctx, x0, y0, x1, y1, w) {
  ctx.strokeStyle = '#7d9440'; ctx.lineWidth = w; ctx.lineCap = 'round';
  ctx.beginPath(); ctx.moveTo(x0, y0); ctx.quadraticCurveTo((x0 + x1) / 2 + (y1 - y0) * 0.15, (y0 + y1) / 2, x1, y1); ctx.stroke();
}

// Same layout as foliage.js buildAtlas (4 x 2 tiles: 0-4 blossom clusters, 5-6 leaf sprigs,
// 7 = petal / blossom / leaf / petal), drawn with the lit renders. Returns RGBA pixels.
export function renderAtlas(T = 768, seed = 4242) {
  const cols = 4, rows = 2, W = T * cols, H = T * rows, pad = Math.round(T * 0.012);
  const cv = mk(W, H), ctx = cv.getContext('2d'), r = rand(seed);
  let sd = 1;
  const leafAt = (x, y, len, ang, bronze) => {
    const S = Math.ceil(len / 0.84), c = renderLeaf(S, seed + (sd++) * 101, bronze);
    ctx.save(); ctx.translate(x, y); ctx.rotate(ang);
    ctx.shadowColor = 'rgba(10,25,5,0.3)'; ctx.shadowBlur = T * 0.01; ctx.shadowOffsetY = T * 0.004;
    ctx.drawImage(c, -S * 0.5, -S * 0.94); ctx.restore();
  };
  const blossomAt = (x, y, R, tone) => {
    const S = Math.ceil(R / 0.36), c = renderBlossom(S, seed + (sd++) * 131, tone);
    ctx.save(); ctx.translate(x, y); ctx.rotate(r() * 6.283); ctx.scale(1, 0.66 + r() * 0.34);
    ctx.shadowColor = 'rgba(70,20,45,0.28)'; ctx.shadowBlur = T * 0.012; ctx.shadowOffsetY = T * 0.004;
    ctx.drawImage(c, -S / 2, -S / 2); ctx.restore();
  };
  const tile = (i, fn) => {
    const x = (i % cols) * T, y = Math.floor(i / cols) * T;
    ctx.save(); ctx.beginPath(); ctx.rect(x + pad, y + pad, T - pad * 2, T - pad * 2); ctx.clip();
    ctx.translate(x + pad, y + pad); fn(T - pad * 2); ctx.restore();
  };
  for (let i = 0; i < 5; i++) tile(i, t => {
    const y0 = t * (0.12 + r() * 0.08), knot = [t * (0.4 + r() * 0.2), y0 + t * 0.04];
    twig(ctx, [[t * 0.08, y0 - t * 0.02], [t * 0.3, y0 + t * 0.01], knot, [t * 0.88, y0 + t * 0.06 * (r() - 0.3)]], t * 0.02);
    const nl = 1 + Math.floor(r() * 2);
    for (let k = 0; k < nl; k++) leafAt(knot[0] + (r() - 0.5) * t * 0.1, knot[1], t * (0.36 + r() * 0.1), (r() < 0.5 ? -1 : 1) * (0.9 + r() * 0.9) + Math.PI, r() < 0.1);
    const n = 4 + Math.floor(r() * 3), spots = [];
    for (let k = 0; k < n; k++) { const a = Math.PI * (0.1 + 0.8 * (k + r() * 0.6) / n), d = t * (0.3 + r() * 0.3); spots.push([knot[0] + Math.cos(a) * d * 1.05, knot[1] + Math.sin(a) * d]); }
    spots.sort((a, b) => a[1] - b[1]);
    for (const [x, y] of spots) pedicel(ctx, knot[0], knot[1], x, y, t * 0.007);
    for (const [x, y] of spots) { const R = t * (0.12 + r() * 0.035); blossomAt(Math.min(t - R, Math.max(R, x)), Math.min(t - R, y), R, i % 3); }
  });
  for (const i of [5, 6]) tile(i, t => {
    const pts = [[t * 0.08, t * 0.95], [t * 0.35, t * 0.62], [t * 0.6, t * 0.38], [t * 0.92, t * 0.06]];
    twig(ctx, pts, t * 0.016);
    for (let k = 0; k < 5; k++) {
      const u = 0.15 + k * 0.17, x = pts[0][0] + (pts[3][0] - pts[0][0]) * u, y = pts[0][1] + (pts[3][1] - pts[0][1]) * u;
      leafAt(x, y, t * (0.34 + r() * 0.1), (k % 2 ? 1 : -1) * (0.7 + r() * 0.5) + 0.75, r() < 0.08);
    }
    if (r() < 0.8) blossomAt(t * (0.55 + r() * 0.2), t * (0.55 + r() * 0.2), t * 0.11, 1);
  });
  const h = T / 2, sx = 3 * T, sy = T;
  const quarter = (qx, qy, fn) => { ctx.save(); ctx.beginPath(); ctx.rect(sx + qx * h + pad, sy + qy * h + pad, h - pad * 2, h - pad * 2); ctx.clip(); ctx.translate(sx + qx * h, sy + qy * h); fn(h); ctx.restore(); };
  quarter(0, 0, q => ctx.drawImage(renderPetal(Math.round(q * 0.92), seed + 7, PETAL_TONES[0]), q * 0.04, q * 0.02));
  quarter(1, 0, q => { const S = Math.round(q * 0.96); ctx.drawImage(renderBlossom(S, seed + 8, 1), (q - S) / 2, (q - S) / 2); });
  quarter(0, 1, q => { const S = Math.round(q * 0.96); ctx.drawImage(renderLeaf(S, seed + 9, false), (q - S) / 2, (q - S) / 2); });
  quarter(1, 1, q => ctx.drawImage(renderPetal(Math.round(q * 0.92), seed + 10, PETAL_TONES[2]), q * 0.04, q * 0.02));

  // transparent pixels take the tile's average colour, so mipmaps don't fringe dark
  const img = ctx.getImageData(0, 0, W, H), d = img.data;
  for (let ty = 0; ty < rows; ty++) for (let tx = 0; tx < cols; tx++) {
    const x0 = tx * T, y0 = ty * T; let R = 0, G = 0, B = 0, n = 0;
    for (let y = y0; y < y0 + T; y += 3) for (let x = x0; x < x0 + T; x += 3) { const o = (y * W + x) * 4; if (d[o + 3] > 200) { R += d[o]; G += d[o + 1]; B += d[o + 2]; n++; } }
    if (!n) continue; R /= n; G /= n; B /= n;
    for (let y = y0; y < y0 + T; y++) for (let x = x0; x < x0 + T; x++) { const o = (y * W + x) * 4; if (d[o + 3] < 10) { d[o] = R; d[o + 1] = G; d[o + 2] = B; } }
  }
  return { data: d, W, H };
}

export function renderPiece(kind, S, seed, variant = 0) {
  if (kind === 'leaf') return renderLeaf(S, seed, variant === 1);
  if (kind === 'petal') return renderPetal(S, seed, PETAL_TONES[variant % 3]);
  return renderBlossom(S, seed, variant);
}

// worker entry: { id, kind, S, seed, variant } → { id, bmp }; { type: 'atlas', T } → { type, buf, W, H }
if (typeof document === 'undefined' && typeof self !== 'undefined' && typeof self.postMessage === 'function') {
  self.onmessage = e => {
    if (e.data.type === 'atlas') {
      try { const { data, W, H } = renderAtlas(e.data.T); self.postMessage({ type: 'atlas', buf: data.buffer, W, H }, [data.buffer]); }
      catch (err) { self.postMessage({ type: 'atlas', error: String(err) }); }
      return;
    }
    const { id, kind, S, seed, variant } = e.data;
    try {
      const cv = renderPiece(kind, S, seed, variant);
      const bmp = cv.transferToImageBitmap();
      self.postMessage({ id, bmp }, [bmp]);
    } catch (err) { self.postMessage({ id, error: String(err) }); }
  };
}
