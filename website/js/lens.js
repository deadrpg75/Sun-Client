// Rustling through a crown: blossoms, petals and leaves whoosh past the lens (sharp in the middle distance,
// blurred as they brush the glass), a leafy vignette with dappled light closes in, and main.js shakes the
// camera by the same amount. Nothing sticks. Drawn on a 2D canvas over the scene, so photos never include it.
import { rand } from './lensart.js?v=9053ec3';

// kind, render size, variant (leaf 1 = young bronze leaf, petal/blossom = pink tone)
const KINDS = [['blossom', 900, 0], ['petal', 640, 0], ['leaf', 1024, 0], ['blossom', 900, 1], ['petal', 640, 2],
  ['leaf', 1024, 0], ['blossom', 900, 2], ['petal', 640, 1], ['leaf', 1024, 1]];
const SPR = 320;            // sprite size the pieces are kept at
const BLURS = [0, 7, 18];   // px at SPR: in focus, soft, brushing the lens

export function createLens(canvas, atlas) {
  const ctx = canvas.getContext('2d');
  const r = rand(91);
  let W = 1, H = 1, dpr = 1, clock = 0, amt = 0, vig = 0;
  const pieces = [];   // { kind, img: [sharp, soft, blurred] }, filled in as the worker finishes them
  const fly = [];
  const MAX = 22;

  // sharp + two blurred copies at a fixed sprite size, made once per piece
  function sprites(src) {
    return BLURS.map(b => {
      const c = document.createElement('canvas'); c.width = c.height = SPR;
      const g = c.getContext('2d');
      const pad = b * 1.6, d = SPR - pad * 2;
      if (b) g.filter = `blur(${b}px)`;
      g.drawImage(src, pad, pad, d, d);
      return c;
    });
  }

  // Pieces (and the lit canopy texture) are rendered per pixel in lensart.js, in a worker so the
  // scroll story never stutters.
  let built = 0;
  const done = (i, img) => { pieces[i] = { kind: KINDS[i][0], img: sprites(img) }; built++; };
  const onMain = async () => {
    const { renderPiece } = await import('./lensart.js?v=9053ec3');
    const idle = window.requestIdleCallback || (f => setTimeout(f, 50));
    let i = 0; const next = () => { if (i < KINDS.length) { const [k, S, v] = KINDS[i]; done(i, renderPiece(k, S, 1000 + i * 77, v)); i++; idle(next); } };
    idle(next);
  };
  setTimeout(() => {
    try {
      const wk = new Worker(new URL('./lensart.js?v=9053ec3', import.meta.url), { type: 'module' });
      let failed = false;
      wk.onmessage = e => {
        if (e.data.type === 'atlas') {
          // the lit canopy texture replaces the quick one drawn at load
          if (!e.data.error && atlas && e.data.W === atlas.size[0] && e.data.H === atlas.size[1]) { atlas.tex.image.data = new Uint8Array(e.data.buf); atlas.tex.needsUpdate = true; }
          return;
        }
        if (e.data.error) { if (!failed) { failed = true; wk.terminate(); onMain(); } return; }
        done(e.data.id, e.data.bmp);
        if (built === KINDS.length) wk.terminate();
      };
      wk.onerror = () => { if (!failed) { failed = true; wk.terminate(); onMain(); } };
      if (atlas) wk.postMessage({ type: 'atlas', T: atlas.size[0] / 4 });
      KINDS.forEach(([kind, S, variant], id) => wk.postMessage({ id, kind, S, seed: 1000 + id * 77, variant }));
    } catch { onMain(); }
  }, 900);

  function resize() {
    dpr = Math.min(window.devicePixelRatio || 1, 2);
    W = Math.round(innerWidth * dpr); H = Math.round(innerHeight * dpr);
    canvas.width = W; canvas.height = H;
  }
  resize(); addEventListener('resize', resize);

  // a piece starts deep in the frame and rushes out past the edge (or, flying backwards, the other way)
  function spawn(back) {
    const ready = pieces.filter(Boolean);
    if (!ready.length || fly.length >= MAX) return;
    const pc = ready[Math.floor(r() * ready.length)];
    const a = r() * 6.283, off = 0.12 + r() * 0.5;
    const base = pc.kind === 'leaf' ? 0.2 + r() * 0.08 : pc.kind === 'blossom' ? 0.15 + r() * 0.05 : 0.08 + r() * 0.04;
    fly.push({ pc, ax: Math.cos(a) * off, ay: Math.sin(a) * off * 0.8, base, z: back ? 0.14 : 1.6 + r() * 0.8,
      rot: r() * 6.283, vr: (r() - 0.5) * 5, flut: r() * 6.283, back, life: 0 });
  }

  // every frame. leafiness 0..1 (smoothed), speed = camera units/s, dir = +1 forward / -1 backward
  let acc = 0;
  function update(dt, leafiness, speed, dir) {
    clock += dt;
    amt += (leafiness - amt) * (1 - Math.exp(-dt * 5));
    const moving = Math.min(1, speed / 2.5);
    vig += (amt * (0.55 + 0.45 * moving) - vig) * (1 - Math.exp(-dt * 4));
    if (amt > 0.04 && moving > 0.05) {
      acc += dt * amt * (5 + 22 * moving);
      while (acc >= 1) { acc -= 1; spawn(dir < 0); }
    } else acc = 0;

    ctx.clearRect(0, 0, W, H);
    if (!fly.length && vig < 0.004) return;
    const cx = W / 2, cy = H / 2, m = Math.min(W, H), R = Math.hypot(W, H) / 2;
    const rush = 1.4 + 2.6 * moving;

    // flying pieces, far ones first
    fly.sort((p, q) => q.z - p.z);
    for (let i = fly.length - 1; i >= 0; i--) {
      const f = fly[i];
      f.life += dt;
      f.z *= Math.exp((f.back ? 1 : -1) * dt * rush);
      f.rot += f.vr * dt;
      if ((!f.back && f.z < 0.12) || (f.back && f.z > 2.6)) { fly.splice(i, 1); continue; }
    }
    for (const f of fly) {
      const s = 1 / f.z;
      const x = cx + f.ax * R * s, y = cy + f.ay * R * s;
      const d = f.base * m * s;
      if (x + d < 0 || x - d > W || y + d < 0 || y - d > H) { f.z = f.back ? 9 : 0; continue; }
      // in focus around z≈1, blurring as it closes on the lens
      const lvl = f.z > 0.55 ? 0 : f.z > 0.28 ? 1 : 2;
      const fadeIn = Math.min(1, f.life / 0.12), far = Math.min(1, (2.6 - f.z) / 0.8);
      ctx.save();
      ctx.globalAlpha = fadeIn * far * (lvl === 2 ? 0.85 : 1);
      ctx.translate(x, y); ctx.rotate(f.rot);
      ctx.scale(1, 0.75 + 0.25 * Math.cos(clock * 7 + f.flut));   // flutters as it tumbles
      ctx.drawImage(f.pc.img[lvl], -d / 2, -d / 2, d, d);
      ctx.restore();
    }

    if (vig > 0.004) {
      // leafy vignette: deep green shade closing in from the edges, breathing with the branches
      const br = 0.5 + 0.5 * Math.sin(clock * 1.7) * Math.sin(clock * 0.9 + 1);
      const inner = R * (0.62 - 0.22 * vig - 0.04 * br);
      let g = ctx.createRadialGradient(cx, cy, inner, cx, cy, R * 1.02);
      g.addColorStop(0, 'rgba(14,22,12,0)');
      g.addColorStop(0.55, `rgba(16,26,14,${0.38 * vig})`);
      g.addColorStop(1, `rgba(8,12,7,${0.82 * vig})`);
      ctx.fillStyle = g; ctx.fillRect(0, 0, W, H);
      // pink glow where the blossoms catch the sun, drifting round the frame
      const la = clock * 0.35, lx = cx + Math.cos(la) * W * 0.42, ly = cy + Math.sin(la * 1.3) * H * 0.4;
      g = ctx.createRadialGradient(lx, ly, 0, lx, ly, m * 0.55);
      g.addColorStop(0, `rgba(255,190,205,${0.22 * vig})`);
      g.addColorStop(1, 'rgba(255,190,205,0)');
      ctx.globalCompositeOperation = 'screen';
      ctx.fillStyle = g; ctx.fillRect(0, 0, W, H);
      // dappled sun flickering through gaps in the crown
      const fx = cx - Math.sin(la * 0.7) * W * 0.3, fy = cy * 0.6;
      const flick = Math.max(0, Math.sin(clock * 5.3) * Math.sin(clock * 3.1 + 2));
      g = ctx.createRadialGradient(fx, fy, 0, fx, fy, m * 0.35);
      g.addColorStop(0, `rgba(255,236,190,${0.16 * vig * flick})`);
      g.addColorStop(1, 'rgba(255,236,190,0)');
      ctx.fillStyle = g; ctx.fillRect(0, 0, W, H);
      ctx.globalCompositeOperation = 'source-over';
    }
  }

  function clear() { fly.length = 0; amt = vig = 0; ctx.clearRect(0, 0, W, H); }

  return { update, clear, resize, get amount() { return amt; }, get ready() { return built; }, get count() { return fly.length; } };
}
