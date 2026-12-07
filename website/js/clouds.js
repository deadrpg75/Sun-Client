// Block clouds: a sea of flat, stacked cloud blocks over a noise map. Each column keeps its bottom layer
// and its top three, shaded from dusky purple underneath to peach on top, drifting slowly with the wind.
// Blocks dissolve as the camera reaches them, so the dive passes through instead of hitting walls.
import * as THREE from 'three';

function hash(x, z) { const s = Math.sin(x * 127.1 + z * 311.7) * 43758.5453; return s - Math.floor(s); }
function noise(x, z) {
  const xi = Math.floor(x), zi = Math.floor(z), xf = x - xi, zf = z - zi;
  const u = xf * xf * (3 - 2 * xf), v = zf * zf * (3 - 2 * zf);
  const a = hash(xi, zi), b = hash(xi + 1, zi), c = hash(xi, zi + 1), d = hash(xi + 1, zi + 1);
  return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v;
}
function fbm(x, z) { let s = 0, a = 0.5, f = 1; for (let o = 0; o < 4; o++) { s += a * noise(x * f, z * f); f *= 2; a *= 0.5; } return s / 0.9375; }

export function createBlockClouds({ bottom, top, mobile }) {
  const S = mobile ? 10 : 8;                         // block footprint
  const LH = (top - bottom) / 8;                     // layer height (8 layers fill the slab)
  const EXT = 840, CX = -20, CZ = 60;                // field size and centre: reaches the sunrise horizon
  const N = Math.round(EXT / S);
  const cells = [], solid = new Set();
  for (let i = 0; i < N; i++) for (let j = 0; j < N; j++) {
    const x = CX + (i - N / 2) * S, z = CZ + (j - N / 2) * S;
    // stretched noise gives long cloud banks; thins out towards the field's edge
    const edge = Math.min(1, (EXT / 2 - Math.hypot(x - CX, z - CZ)) / 120);
    // a clearing over the valley: its blocks are there from above and dissolve once the camera is in the
    // cloud layer, so the dive comes out under open sky
    const open = 1 - Math.min(1, Math.max(0, (Math.hypot(x, z - 10) - 75) / 45));
    const n = fbm(x * 0.0094 + 3, z * 0.0125 + 9) - (1 - Math.max(edge, 0)) * 0.5;
    const layers = Math.min(8, Math.floor((n - 0.38) * 22));
    for (let l = 0; l < layers; l++) { solid.add(i + ',' + l + ',' + j); if (l === 0 || l >= layers - 3) cells.push([x, l, z, n, open]); }
  }

  const geo = new THREE.BoxGeometry(S, LH, S);
  // flat per-face shading like block clouds (top brightest, bottom darkest), so they glow at dawn
  const mat = new THREE.MeshBasicMaterial({ color: '#fff0e8' });
  const U = { uCam: { value: new THREE.Vector3() }, uOpen: { value: 0 } };
  mat.onBeforeCompile = sh => {
    Object.assign(sh.uniforms, U);
    sh.vertexShader = sh.vertexShader
      .replace('#include <common>', '#include <common>\nattribute float aOpen; varying vec3 vCloudW; varying float vFace; varying float vGone; uniform float uOpen;')
      .replace('#include <worldpos_vertex>', '#include <worldpos_vertex>\nvCloudW = (modelMatrix * instanceMatrix * vec4(transformed, 1.0)).xyz;\nvGone = step(fract(sin(float(gl_InstanceID) * 12.9898) * 43758.5453), aOpen * uOpen);\nvFace = normal.y > 0.5 ? 1.0 : normal.y < -0.5 ? 0.62 : abs(normal.x) > 0.5 ? 0.84 : 0.9;');
    sh.fragmentShader = sh.fragmentShader
      .replace('#include <common>', '#include <common>\nvarying vec3 vCloudW; varying float vFace; varying float vGone; uniform vec3 uCam;\nfloat cHash(vec2 p){ return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }')
      .replace('#include <clipping_planes_fragment>', '#include <clipping_planes_fragment>\n  if (vGone > 0.5) discard;\n  // dissolve close to the lens\n  float cd = distance(vCloudW, uCam);\n  if (cHash(floor(gl_FragCoord.xy)) > smoothstep(3.0, 9.0, cd)) discard;')
      .replace('#include <color_fragment>', '#include <color_fragment>\n  diffuseColor.rgb *= vFace;');
  };
  const mesh = new THREE.InstancedMesh(geo, mat, cells.length);
  const M = new THREE.Matrix4(), col = new THREE.Color(), lo = new THREE.Color('#5c4388'), hi = new THREE.Color('#ffe0c8');
  const aOpen = new Float32Array(cells.length);
  cells.forEach(([x, l, z, n, o], k) => {
    aOpen[k] = o;
    M.makeTranslation(x, bottom + (l + 0.5) * LH, z); mesh.setMatrixAt(k, M);
    const t = Math.min(1, Math.max(0, l / 7 + (n - 0.5) * 0.8 + (hash(x, z) - 0.5) * 0.08));
    col.copy(lo).lerp(hi, t); mesh.setColorAt(k, col);
  });
  geo.setAttribute('aOpen', new THREE.InstancedBufferAttribute(aOpen, 1));
  mesh.frustumCulled = false;   // one wide field; bounds would always intersect anyway
  mesh.castShadow = mesh.receiveShadow = false;

  function update(t, camera) {
    mesh.position.set(t * 0.6, 0, t * 0.25);    // the wind carries them
    U.uCam.value.copy(camera.position);
    const y = camera.position.y, a = top - 10, b = bottom + 5;
    const k = Math.min(1, Math.max(0, (a - y) / (a - b)));
    U.uOpen.value = k * k * (3 - 2 * k);
  }
  // 0..1: how deep inside the cloud a point is (the camera's white-out)
  function inside(pos) {
    const fx = (pos.x - mesh.position.x - CX) / S + N / 2 + 0.5, fz = (pos.z - mesh.position.z - CZ) / S + N / 2 + 0.5;
    const fy = (pos.y - bottom) / LH;
    if (fy < -1.5 || fy > 9.5) return 0;
    let n = 0;
    for (let dl = -1; dl <= 1; dl++) for (let dj = -1; dj <= 1; dj++) for (let di = -1; di <= 1; di++)
      if (solid.has(Math.floor(fx + di * 0.6) + ',' + Math.floor(fy + dl * 0.6) + ',' + Math.floor(fz + dj * 0.6))) n++;
    return n / 27;
  }
  return { mesh, update, inside, count: cells.length };
}
