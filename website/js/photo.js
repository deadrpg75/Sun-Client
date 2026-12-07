// High-resolution photo export. The scene is rendered in tiles (camera view offsets), so the
// picture can be far larger than the screen: 4K and 8K work wherever the browser allows a canvas that big.
import * as THREE from 'three';

function canvasOk(w, h) {
  try {
    const c = document.createElement('canvas'); c.width = w; c.height = h;
    const x = c.getContext('2d'); if (!x) return false;
    x.fillStyle = '#fff'; x.fillRect(w - 1, h - 1, 1, 1);
    return x.getImageData(w - 1, h - 1, 1, 1).data[3] !== 0;
  } catch { return false; }
}

function drawMark(ctx, W, H) {
  const s = Math.max(W, H) / 1920, pad = 40 * s, size = 46 * s;
  ctx.save();
  ctx.font = `600 ${Math.round(24 * s)}px Sora, sans-serif`;
  const label = 'S U N   C L I E N T';
  const tw = ctx.measureText(label).width;
  const x0 = W - pad - tw - size - 12 * s, y0 = H - pad - size;
  ctx.shadowColor = 'rgba(0,0,0,0.35)'; ctx.shadowBlur = 14 * s;
  ctx.translate(x0, y0); ctx.scale(size / 24, size / 24);
  ctx.save(); ctx.beginPath(); ctx.rect(0, 0, 24, 14.2); ctx.clip();
  const g = ctx.createLinearGradient(0, 6, 0, 14); g.addColorStop(0, '#FFCF6B'); g.addColorStop(1, '#FF9A4D');
  ctx.fillStyle = g; ctx.beginPath(); ctx.arc(12, 14, 7, 0, Math.PI * 2); ctx.fill(); ctx.restore();
  ctx.fillStyle = '#fff';
  ctx.beginPath(); ctx.roundRect(1.5, 14.6, 21, 1.9, 0.95); ctx.fill();
  ctx.globalAlpha = 0.59; ctx.beginPath(); ctx.roundRect(6, 18.2, 12, 1.5, 0.75); ctx.fill();
  ctx.globalAlpha = 0.31; ctx.beginPath(); ctx.roundRect(9, 21.2, 6, 1.4, 0.7); ctx.fill();
  ctx.restore();
  ctx.save();
  ctx.font = `600 ${Math.round(24 * s)}px Sora, sans-serif`;
  ctx.fillStyle = '#fff'; ctx.textBaseline = 'middle';
  ctx.shadowColor = 'rgba(0,0,0,0.35)'; ctx.shadowBlur = 14 * s;
  ctx.fillText(label, W - pad - tw, y0 + size * 0.62);
  ctx.restore();
}

export async function capture({ renderer, scene, camera, w, h, fovScale, background, tags, showTags, transparent, watermark, sun, renderTile, restore }) {
  let scale = 1;
  while (!canvasOk(Math.round(w * scale), Math.round(h * scale)) && scale > 0.2) scale *= 0.85;
  const W = Math.round(w * scale), H = Math.round(h * scale);
  const gl = renderer.getContext();
  const vp = gl.getParameter(gl.MAX_VIEWPORT_DIMS);
  const tile = Math.min(8192, vp[0], vp[1], gl.getParameter(gl.MAX_RENDERBUFFER_SIZE));

  const out = document.createElement('canvas'); out.width = W; out.height = H;
  const ctx = out.getContext('2d');

  const cam = camera.clone();
  cam.aspect = W / H;
  cam.fov = THREE.MathUtils.radToDeg(2 * Math.atan(Math.tan(THREE.MathUtils.degToRad(camera.fov) / 2) * fovScale));
  cam.updateProjectionMatrix();

  const prev = { size: renderer.getSize(new THREE.Vector2()), pr: renderer.getPixelRatio(), fog: scene.fog, alpha: renderer.getClearAlpha(), map: sun.shadow.mapSize.x };
  const bgVis = background.map(o => o.visible), tagVis = tags.map(o => o.visible);
  if (transparent) { background.forEach(o => o.visible = false); scene.fog = null; renderer.setClearColor(0x000000, 0); }
  if (!showTags) tags.forEach(o => o.visible = false);
  const big = Math.min(8192, renderer.capabilities.maxTextureSize);
  const swapShadow = W * H > 4e6 && big > prev.map;
  if (swapShadow) { sun.shadow.mapSize.set(big, big); if (sun.shadow.map) { sun.shadow.map.dispose(); sun.shadow.map = null; } }

  renderer.setPixelRatio(1);
  try {
    for (let y = 0; y < H; y += tile) for (let x = 0; x < W; x += tile) {
      const tw = Math.min(tile, W - x), th = Math.min(tile, H - y);
      renderer.setSize(tw, th, false);
      cam.setViewOffset(W, H, x, y, tw, th);
      if (transparent || !renderTile) renderer.render(scene, cam);
      else renderTile(cam, tw, th, W * H > 9e6);
      ctx.drawImage(renderer.domElement, 0, 0, tw, th, x, y, tw, th);
    }
  } finally {
    renderer.setPixelRatio(prev.pr);
    renderer.setSize(prev.size.x, prev.size.y, false);
    if (restore) restore();
    background.forEach((o, i) => o.visible = bgVis[i]);
    tags.forEach((o, i) => o.visible = tagVis[i]);
    scene.fog = prev.fog; renderer.setClearColor(0x000000, prev.alpha);
    if (swapShadow) { sun.shadow.mapSize.set(prev.map, prev.map); if (sun.shadow.map) { sun.shadow.map.dispose(); sun.shadow.map = null; } }
  }
  if (watermark) drawMark(ctx, W, H);
  const blob = await new Promise(res => out.toBlob(res, 'image/png'));
  return { blob, W, H, scaled: scale < 1 };
}

export function download(blob, name) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a'); a.href = url; a.download = name;
  document.body.appendChild(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 4000);
}
