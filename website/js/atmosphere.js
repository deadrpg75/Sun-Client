// Atmosphere: volumetric clouds, drifting valley mist, aerial haze, sun rays and grading,
// drawn as a post pass over the rendered scene (using its depth), then bloom and filmic tone mapping.
import * as THREE from 'three';
import { EffectComposer } from 'three/addons/postprocessing/EffectComposer.js';
import { RenderPass } from 'three/addons/postprocessing/RenderPass.js';
import { UnrealBloomPass } from 'three/addons/postprocessing/UnrealBloomPass.js';
import { OutputPass } from 'three/addons/postprocessing/OutputPass.js';
import { Pass, FullScreenQuad } from 'three/addons/postprocessing/Pass.js';
import { rng } from './world.js';

export const CLOUD_BOTTOM = 62, CLOUD_TOP = 94;

// 64^3 tileable noise: r = value-noise fbm, g = inverted worley fbm (puffy cloud shapes)
function noiseTexture() {
  const S = 64, r = rng(424242);
  const data = new Uint8Array(S * S * S * 4);
  const lattice = L => { const a = new Float32Array(L * L * L); for (let i = 0; i < a.length; i++) a[i] = r(); return a; };
  const sm = t => t * t * (3 - 2 * t);
  const octs = [4, 8, 16, 32].map(L => ({ L, a: lattice(L) }));
  const cells = [5, 10].map(C => { const pts = new Float32Array(C * C * C * 3); for (let i = 0; i < pts.length; i++) pts[i] = r(); return { C, pts }; });
  for (let z = 0; z < S; z++) for (let y = 0; y < S; y++) for (let x = 0; x < S; x++) {
    let v = 0, wsum = 0, w = 0.5;
    for (const { L, a } of octs) {
      const fx = x / S * L, fy = y / S * L, fz = z / S * L;
      const x0 = Math.floor(fx), y0 = Math.floor(fy), z0 = Math.floor(fz);
      const tx = sm(fx - x0), ty = sm(fy - y0), tz = sm(fz - z0);
      const g = (i, j, k) => a[(((k % L) + L) % L * L + (((j % L) + L) % L)) * L + (((i % L) + L) % L)];
      const l = (a0, b0, t) => a0 + (b0 - a0) * t;
      v += w * l(l(l(g(x0, y0, z0), g(x0 + 1, y0, z0), tx), l(g(x0, y0 + 1, z0), g(x0 + 1, y0 + 1, z0), tx), ty),
        l(l(g(x0, y0, z0 + 1), g(x0 + 1, y0, z0 + 1), tx), l(g(x0, y0 + 1, z0 + 1), g(x0 + 1, y0 + 1, z0 + 1), tx), ty), tz);
      wsum += w; w *= 0.5;
    }
    v /= wsum;
    let wv = 0;
    cells.forEach(({ C, pts }, oi) => {
      const px = x / S * C, py = y / S * C, pz = z / S * C;
      const cx = Math.floor(px), cy = Math.floor(py), cz = Math.floor(pz);
      let best = 9;
      for (let k = -1; k <= 1; k++) for (let j = -1; j <= 1; j++) for (let i = -1; i <= 1; i++) {
        const ix = cx + i, iy = cy + j, iz = cz + k;
        const wi = ((((iz % C) + C) % C * C + (((iy % C) + C) % C)) * C + (((ix % C) + C) % C)) * 3;
        const dx = ix + pts[wi] - px, dy = iy + pts[wi + 1] - py, dz = iz + pts[wi + 2] - pz;
        const d = dx * dx + dy * dy + dz * dz; if (d < best) best = d;
      }
      wv += (1 - Math.min(1, Math.sqrt(best))) * (oi === 0 ? 0.7 : 0.3);
    });
    const o = ((z * S + y) * S + x) * 4;
    data[o] = Math.max(0, Math.min(255, (v - 0.22) / 0.56 * 255));
    data[o + 1] = Math.max(0, Math.min(255, wv * 255));
    data[o + 2] = 0; data[o + 3] = 255;
  }
  const tex = new THREE.Data3DTexture(data, S, S, S);
  tex.format = THREE.RGBAFormat; tex.type = THREE.UnsignedByteType;
  tex.minFilter = tex.magFilter = THREE.LinearFilter;
  tex.wrapS = tex.wrapT = tex.wrapR = THREE.RepeatWrapping;
  tex.unpackAlignment = 1; tex.needsUpdate = true;
  return tex;
}

const vertexShader = `varying vec2 vUv; void main(){ vUv = uv; gl_Position = vec4(position.xy, 0.0, 1.0); }`;
const fragmentShader = `
  precision highp float; precision highp sampler3D;
  uniform sampler2D tDiffuse, tDepth; uniform sampler3D tNoise;
  uniform mat4 uProjInv, uCamWorld; uniform vec3 uCamPos, uSunDir, uSunCol, uAmb, uHor, uSunUV;
  uniform float uTime, uMist, uCov, uSteps, uRays, uAspect;
  varying vec2 vUv;
  const float CB = ${CLOUD_BOTTOM.toFixed(1)}, CT = ${CLOUD_TOP.toFixed(1)};
  float hash(vec2 p){ return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
  float hg(float c, float g){ float g2 = g * g; return (1.0 - g2) / (12.566 * pow(1.0 + g2 - 2.0 * g * c, 1.5)); }
  float cloud(vec3 p){
    float h = (p.y - CB) / (CT - CB); if (h < 0.0 || h > 1.0) return 0.0;
    vec3 w = vec3(uTime * 1.6, 0.0, uTime * 0.7);
    vec4 n = texture(tNoise, (p + w) * 0.0042);
    float base = n.g * 0.62 + n.r * 0.38;
    float shape = smoothstep(0.0, 0.2, h) * smoothstep(1.0, 0.45, h);
    float d = clamp((base - (1.0 - uCov)) / uCov, 0.0, 1.0) * shape;
    if (d <= 0.0) return 0.0;
    float det = texture(tNoise, (p + w * 2.5) * 0.022).g;
    d = clamp(d - det * 0.4 * (1.0 - d), 0.0, 1.0);
    return d * 0.65;
  }
  float mistD(vec3 p){
    float hgt = exp(-max(p.y + 4.0, 0.0) * 0.2);
    float n = texture(tNoise, vec3(p.x * 0.016 + uTime * 0.011, p.y * 0.035, p.z * 0.016 + uTime * 0.006)).r;
    float n2 = texture(tNoise, vec3(p.x * 0.05 - uTime * 0.02, p.y * 0.08, p.z * 0.05)).g;
    return uMist * hgt * (0.25 + 1.4 * n * n + 0.35 * n2);
  }
  void mist(inout vec3 A, inout float TT, vec3 ro, vec3 rd, float dist, float jit, vec3 lit){
    float L = min(dist, 160.0); if (L <= 0.0) return;
    float st = L / 7.0, T = 1.0; vec3 acc = vec3(0.0);
    for (int i = 0; i < 7; i++){
      vec3 p = ro + rd * ((float(i) + jit) * st);
      float a = 1.0 - exp(-mistD(p) * st);
      acc += T * a * lit; T *= 1.0 - a;
    }
    A = A * T + acc; TT *= T;
  }
  void clouds(inout vec3 A, inout float TT, vec3 ro, vec3 rd, float dist, float jit, float mu){
    float t0, t1;
    if (abs(rd.y) < 1e-4){ if (ro.y < CB || ro.y > CT) return; t0 = 0.0; t1 = 3000.0; }
    else { float ta = (CB - ro.y) / rd.y, tb = (CT - ro.y) / rd.y; t0 = max(min(ta, tb), 0.0); t1 = max(ta, tb); }
    t1 = min(t1, min(dist, 3200.0)); if (t1 <= t0) return;
    float N = uSteps, st = (t1 - t0) / N, T = 1.0; vec3 acc = vec3(0.0);
    float ph = mix(hg(mu, 0.55), hg(mu, -0.2), 0.35) * 12.566 * 0.45;
    for (int i = 0; i < 64; i++){
      if (float(i) >= N || T < 0.015) break;
      float t = t0 + (float(i) + jit) * st; vec3 p = ro + rd * t;
      float d = cloud(p); if (d <= 0.0) continue;
      float dl = cloud(p + uSunDir * 8.0) * 4.0 + cloud(p + uSunDir * 22.0) * 5.0;
      float sunT = exp(-dl * 2.2) * 0.85 + exp(-dl * 0.5) * 0.15;
      float h = (p.y - CB) / (CT - CB);
      vec3 amb = mix(uAmb * 0.45 + uHor * 0.1, uAmb * 0.9 + uHor * 0.35, h);
      float powder = 1.0 - exp(-d * 18.0);
      vec3 S = uSunCol * sunT * ph * mix(0.6, 1.0, powder) + amb;
      float fade = exp(-t / 2400.0);
      S = mix(uHor * 1.1, S, fade);
      float a = (1.0 - exp(-d * st)) * (0.3 + 0.7 * fade);
      acc += T * a * S; T *= 1.0 - a;
    }
    A = A * T + acc; TT *= T;
  }
  void main(){
    // everything here is "result = scene * T + A", worked out at half resolution
    float depth = texture2D(tDepth, vUv).r;
    vec4 v = uProjInv * vec4(vUv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0); v /= v.w;
    vec3 wp = (uCamWorld * vec4(v.xyz, 1.0)).xyz;
    vec3 rd = normalize(wp - uCamPos);
    bool sky = depth >= 0.99999;
    float dist = sky ? 1e5 : length(wp - uCamPos);
    float jit = hash(gl_FragCoord.xy + fract(uTime * 7.31) * 97.0);
    float mu = dot(rd, uSunDir);
    vec3 sunScatter = uSunCol * hg(mu, 0.7) * 12.566;
    vec3 A = vec3(0.0); float T = 1.0;
    if (!sky){
      float f = 1.0 - exp(-max(dist - 30.0, 0.0) * 0.0042 * exp(-max(wp.y, 0.0) * 0.015));
      A = (uHor * 0.95 + sunScatter * 0.008) * f; T = 1.0 - f;
    }
    float lum = dot(uHor, vec3(0.3, 0.55, 0.15));
    vec3 mistLit = mix(uHor, vec3(lum), 0.45) * 0.85 + uAmb * 0.2 + sunScatter * 0.015;
    if (uCamPos.y > CT){ mist(A, T, uCamPos, rd, dist, jit, mistLit); clouds(A, T, uCamPos, rd, dist, jit, mu); }
    else { clouds(A, T, uCamPos, rd, dist, jit, mu); mist(A, T, uCamPos, rd, dist, jit, mistLit); }
    float rays = uRays * smoothstep(CT, CB, uCamPos.y);
    if (uSunUV.z > 0.0 && rays > 0.0){
      vec2 dir = uSunUV.xy - vUv; float acc = 0.0, w = 1.0, ws = 0.0;
      for (int i = 0; i < 20; i++){
        vec2 s = vUv + dir * ((float(i) + jit) / 20.0);
        if (s.x >= 0.0 && s.y >= 0.0 && s.x <= 1.0 && s.y <= 1.0) acc += step(0.99999, texture2D(tDepth, s).r) * w;
        ws += w; w *= 0.94;
      }
      float fall = exp(-length(dir * vec2(uAspect, 1.0)) * 2.4);
      A += uSunCol * (acc / ws) * fall * rays * uSunUV.z;
    }
    gl_FragColor = vec4(A, T);
  }`;

const compositeShader = `
  uniform sampler2D tDiffuse, tAtmos; uniform float uTime, uAspect, uGrain; varying vec2 vUv;
  float hash(vec2 p){ return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
  void main(){
    vec4 at = texture2D(tAtmos, vUv);
    vec3 col = texture2D(tDiffuse, vUv).rgb * at.a + at.rgb;
    vec2 q = (vUv - 0.5) * vec2(uAspect * 0.6, 1.0);
    col *= 1.0 - dot(q, q) * 0.5;
    col += (hash(gl_FragCoord.xy * 0.731 + uTime) - 0.5) * 0.006 * uGrain;
    gl_FragColor = vec4(max(col, 0.0), 1.0);
  }`;

class AtmospherePass extends Pass {
  constructor(atmosMat, compMat) {
    super();
    this.atmosMat = atmosMat; this.compMat = compMat;
    this.half = new THREE.WebGLRenderTarget(1, 1, { type: THREE.HalfFloatType, depthBuffer: false });
    this.atmosQuad = new FullScreenQuad(atmosMat); this.compQuad = new FullScreenQuad(compMat);
    this.scale = 0.5;
  }
  setSize(w, h) { this.half.setSize(Math.max(1, Math.round(w * this.scale)), Math.max(1, Math.round(h * this.scale))); }
  render(renderer, writeBuffer, readBuffer) {
    this.atmosMat.uniforms.tDepth.value = readBuffer.depthTexture;
    renderer.setRenderTarget(this.half); this.atmosQuad.render(renderer);
    this.compMat.uniforms.tDiffuse.value = readBuffer.texture;
    this.compMat.uniforms.tAtmos.value = this.half.texture;
    renderer.setRenderTarget(this.renderToScreen ? null : writeBuffer);
    this.compQuad.render(renderer);
  }
}

export function createAtmosphere(renderer, scene, camera, mobile) {
  const depth = new THREE.DepthTexture(1, 1);
  depth.type = THREE.UnsignedIntType;
  const rt = new THREE.WebGLRenderTarget(1, 1, { type: THREE.HalfFloatType, samples: 4, depthTexture: depth });
  const composer = new EffectComposer(renderer, rt);
  const renderPass = new RenderPass(scene, camera);
  const mat = new THREE.ShaderMaterial({
    vertexShader, fragmentShader, depthTest: false, depthWrite: false,
    uniforms: {
      tDepth: { value: null }, tNoise: { value: noiseTexture() },
      uProjInv: { value: new THREE.Matrix4() }, uCamWorld: { value: new THREE.Matrix4() }, uCamPos: { value: new THREE.Vector3() },
      uSunDir: { value: new THREE.Vector3(0, 0, 1) }, uSunCol: { value: new THREE.Vector3(1, 1, 1) }, uAmb: { value: new THREE.Vector3() },
      uHor: { value: new THREE.Vector3() }, uSunUV: { value: new THREE.Vector3() },
      uTime: { value: 0 }, uMist: { value: 0.03 }, uCov: { value: 0.58 }, uSteps: { value: mobile ? 28 : 48 }, uRays: { value: 0.55 }, uAspect: { value: 1 },
    },
  });
  const comp = new THREE.ShaderMaterial({
    vertexShader, fragmentShader: compositeShader, depthTest: false, depthWrite: false,
    uniforms: { tDiffuse: { value: null }, tAtmos: { value: null }, uTime: { value: 0 }, uAspect: { value: 1 }, uGrain: { value: 1 } },
  });
  const pass = new AtmospherePass(mat, comp);
  const bloom = new UnrealBloomPass(new THREE.Vector2(256, 256), 0.32, 0.55, 0.95);
  const bloomSize = bloom.setSize.bind(bloom);
  bloom.setSize = (w, h) => bloomSize(Math.max(1, Math.round(w / 2)), Math.max(1, Math.round(h / 2)));
  composer.addPass(renderPass); composer.addPass(pass); composer.addPass(bloom); composer.addPass(new OutputPass());

  const U = mat.uniforms, tmp = new THREE.Vector3(), fwd = new THREE.Vector3();
  const smooth = (a, b, x) => { const t = Math.min(1, Math.max(0, (x - a) / (b - a))); return t * t * (3 - 2 * t); };

  function setSize(w, h, pr) {
    setSamples(pr >= 1.5 ? 0 : 2);
    composer.setPixelRatio(pr); composer.setSize(w, h);
    U.uAspect.value = comp.uniforms.uAspect.value = w / h;
  }
  function render(cam) {
    cam.updateMatrixWorld();
    renderPass.camera = cam;
    U.uProjInv.value.copy(cam.projectionMatrixInverse);
    U.uCamWorld.value.copy(cam.matrixWorld);
    U.uCamPos.value.setFromMatrixPosition(cam.matrixWorld);
    tmp.copy(U.uSunDir.value).multiplyScalar(1000).add(U.uCamPos.value).project(cam);
    cam.getWorldDirection(fwd);
    U.uSunUV.value.set(tmp.x * 0.5 + 0.5, tmp.y * 0.5 + 0.5, smooth(0.05, 0.35, fwd.dot(U.uSunDir.value)));
    comp.uniforms.uTime.value = U.uTime.value;
    composer.render();
  }
  function setSamples(n) {
    for (const t of [composer.renderTarget1, composer.renderTarget2]) if (t.samples !== n) { t.samples = n; t.dispose(); }
  }
  // film grain is for the live page; photos leave it out (it also triples the PNG size)
  const setGrain = v => { comp.uniforms.uGrain.value = v; };
  return { composer, uniforms: U, setSize, render, setSamples, setGrain };
}
