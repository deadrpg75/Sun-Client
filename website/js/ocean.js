// The sea round the second world: one big plane shaded like a water shader (layered moving waves for the
// normal, Fresnel reflection of the same sky the sky dome draws, a sun glitter path, scattering in the wave
// faces, foam where it meets the cliff), its underside seen from below (Snell's window), a blue volume that
// replaces the sky while the camera is under, and bubbles rising past the camera.
import * as THREE from 'three';
import { rng } from './world.js?v=9053ec3';

export function buildOcean({ WL, skyU, sunDir, sunCol, island, mobile }) {
  const U = {
    uTime: { value: 0 }, uCam: { value: new THREE.Vector3() }, uWL: { value: WL },
    uSunDir: sunDir, uSunCol: sunCol, uZen: skyU.zen, uHor: skyU.hor, uGlow: skyU.glowCol, uGlowAmt: skyU.glowAmt, uSkySun: skyU.sunCol,
    uExp: { value: 1 }, uIsland: { value: new THREE.Vector4(...island) }, uFog: { value: new THREE.Vector3(0.03, 0.15, 0.17) }, uUW: { value: 0 },
  };
  const waves = `
    // a sum of travelling waves; returns the slope (dh/dx, dh/dz). Fine waves fade out with distance.
    vec2 slope(vec2 p, float t, float fade){
      vec2 g = vec2(0.0);
      float a = 0.16, k = 0.22, ang = 0.4;
      for (int i = 0; i < 11; i++){
        vec2 d = vec2(cos(ang), sin(ang));
        float w = sqrt(9.81 * k);
        float ph = dot(d, p) * k - w * t + float(i) * 1.7;
        float att = i < 4 ? 1.0 : fade;
        g += d * (a * k * cos(ph)) * att;
        a *= 0.72; k *= 1.38; ang += 2.399;
      }
      return g;
    }
    vec3 skyCol(vec3 d){
      float y = d.y;
      vec3 col = mix(uHor, uZen, pow(clamp(y, 0.0, 1.0), 0.45));
      float g = max(dot(d, uSunDir), 0.0);
      vec2 sh = normalize(uSunDir.xz + 1e-5); float az = max(dot(normalize(d.xz + 1e-5), sh), 0.0);
      col += uGlow * uGlowAmt * (pow(g, 6.0) * 0.5 + pow(az, 3.0) * exp(-abs(y - uSunDir.y * 0.4) * 7.0) * 0.45);
      return col;
    }`;
  const surfMat = new THREE.ShaderMaterial({
    uniforms: U, side: THREE.DoubleSide, toneMapped: false,
    vertexShader: `varying vec3 vW; void main(){ vec4 w = modelMatrix * vec4(position, 1.0); vW = w.xyz; gl_Position = projectionMatrix * viewMatrix * w; }`,
    fragmentShader: `
      precision highp float;
      uniform float uTime, uWL, uExp, uGlowAmt, uUW; uniform vec3 uCam, uSunDir, uSunCol, uZen, uHor, uGlow, uSkySun, uFog; uniform vec4 uIsland;
      varying vec3 vW;
      float h2(vec2 p){ return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
      float n2(vec2 p){ vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f); return mix(mix(h2(i), h2(i + vec2(1, 0)), f.x), mix(h2(i + vec2(0, 1)), h2(i + 1.0), f.x), f.y); }
      ${waves}
      void main(){
        vec3 toCam = uCam - vW; float dist = length(toCam); vec3 V = toCam / dist;
        float fade = exp(-dist * 0.012);
        vec2 g = slope(vW.xz, uTime, fade);
        // ripples on top of the swell
        vec2 rp = vW.xz * 1.7 + vec2(uTime * 0.6, uTime * 0.4);
        g += (vec2(n2(rp + vec2(0.07, 0.0)), n2(rp + vec2(0.0, 0.07))) - n2(rp)) * 0.35 * fade;
        vec3 N = normalize(vec3(-g.x, 1.0, -g.y));
        if (!gl_FrontFacing) {
          // from below: the sky through a bright circle overhead, the rest a mirror of the deep
          vec3 d = -V, Nd = -N;
          float c = d.y;
          vec3 R = refract(d, Nd, 1.0 / 1.333);
          if (dot(R, R) < 1e-4) R = vec3(d.x, 0.2, d.z);   // past the critical angle: nothing comes through
          float win = smoothstep(0.62, 0.70, c + dot(g, vec2(0.6, 0.4)));
          vec3 above = skyCol(normalize(vec3(R.x, abs(R.y), R.z))) * 1.25 + uSunCol * pow(max(dot(normalize(R), uSunDir), 0.0), 40.0) * 2.0;
          vec3 tir = uFog * (1.5 + 0.8 * smoothstep(0.2, 0.62, c)) + uFog * 0.6 * dot(g, vec2(1.2, 0.8));
          vec3 col = mix(tir, above, win);
          col = mix(col, uFog, 1.0 - exp(-dist * 0.04));
          gl_FragColor = vec4(col * uExp, 1.0); return;
        }
        float F = min(0.02 + 0.98 * pow(1.0 - max(dot(N, V), 0.0), 5.0), 0.85);
        vec3 R = reflect(-V, N); R.y = abs(R.y);
        vec3 refl = skyCol(R);
        // the cliff and its forest mirrored in the water: trace the reflected ray to the cliff's face
        vec3 Rr = reflect(-V, N);
        if (Rr.z < -0.02) {
          float tz = (uIsland.w - vW.z) / Rr.z;
          vec3 hp = vW + Rr * tz;
          float hy = hp.y - uWL;
          float ridge = 8.0 + 9.0 * n2(vec2(hp.x * 0.35, 3.0)) + 3.0 * n2(vec2(hp.x * 1.3, 7.0));
          if (tz > 0.0 && hp.x > uIsland.x && hp.x < uIsland.z && hy < ridge) {
            vec3 lit = 0.55 + 0.45 * uSunCol;
            // the grass terraces climbing away from the shore, then the forest on top
            float stp = fract(hy);
            vec3 cliff = hy < 8.2 ? mix(vec3(0.13, 0.15, 0.07), mix(vec3(0.16, 0.11, 0.07), vec3(0.10, 0.22, 0.07), step(0.75, stp)), 0.3) : vec3(0.03, 0.07, 0.04);
            // broken up by the blocks and stretched by the swell
            cliff *= 0.7 + 0.6 * n2(floor(hp.xy * vec2(1.0, 1.0)) * 0.73 + floor(hp.y));
            cliff *= 0.85 + 0.3 * n2(vec2(hp.x * 0.5, hy * 3.0 + uTime * 0.3));
            refl = mix(refl, cliff * lit, smoothstep(ridge, ridge - 0.6, hy) * 0.92);
          }
        }
        // the sun on the water: one hot core and a glittering path
        float sd = max(dot(R, uSunDir), 0.0);
        vec3 spec = uSkySun * (pow(sd, 900.0) * 60.0 + pow(sd, 120.0) * 3.0);
        float glint = step(0.996, h2(floor(vW.xz * 3.0) + floor(uTime * 6.0))) * pow(sd, 30.0);
        spec += uSkySun * glint * 4.0 * fade;
        // the body of the water: dark teal, lit through the back of the waves facing the sun
        vec3 deep = vec3(0.010, 0.045, 0.060), scat = vec3(0.05, 0.22, 0.20);
        float back = pow(max(dot(V, -uSunDir), 0.0), 3.0) * 0.0 + pow(max(dot(normalize(vec3(-g.x * 3.0, 0.3, -g.y * 3.0)), uSunDir), 0.0), 2.0);
        vec3 body = deep * (0.6 + 0.6 * uSunCol) + scat * back * 0.5 * uSunCol;
        // shallower and greener close under the cliff, with foam where the swell hits it
        vec2 q = vW.xz;
        vec2 dd = max(max(uIsland.xy - q, q - uIsland.zw), 0.0);
        float de = length(dd);
        body = mix(body, vec3(0.04, 0.12, 0.11) * (0.7 + 0.5 * uSunCol), exp(-de * 0.35) * 0.5);
        vec3 col = mix(body, refl, F) + spec;
        float fn = n2(q * 1.6 + vec2(uTime * 0.5, -uTime * 0.3)) * 0.6 + n2(q * 4.0 - uTime * 0.8) * 0.4;
        float foam = smoothstep(0.35, 0.75, fn + 0.55 * sin(de * 4.0 - uTime * 1.8) * exp(-de * 0.6) - de * 0.35) * exp(-de * 0.45);
        foam += smoothstep(0.82, 0.95, fn) * smoothstep(0.05, 0.2, length(g)) * 0.35 * fade;
        col = mix(col, vec3(0.92, 0.9, 0.86) * (0.35 + 0.75 * uSunCol), clamp(foam, 0.0, 1.0));
        gl_FragColor = vec4(col * uExp, 1.0);
      }`,
  });
  const plane = new THREE.Mesh(new THREE.PlaneGeometry(4000, 4000), surfMat);
  plane.rotation.x = -Math.PI / 2; plane.position.y = WL; plane.frustumCulled = false;

  // under the water: a blue room round the camera in place of the sky, brighter towards the surface
  const vol = new THREE.Mesh(new THREE.SphereGeometry(900, 32, 16), new THREE.ShaderMaterial({
    uniforms: U, side: THREE.BackSide, depthWrite: false, depthTest: false, toneMapped: false,
    vertexShader: `varying vec3 vD; void main(){ vD = position; gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0); }`,
    fragmentShader: `uniform vec3 uFog, uSunCol, uSunDir; uniform float uExp, uWL; uniform vec3 uCam; varying vec3 vD;
      void main(){
        vec3 d = normalize(vD);
        float depth = max(uWL - uCam.y, 0.0);
        vec3 col = uFog * (0.35 + 1.3 * smoothstep(-0.4, 0.9, d.y)) * exp(-depth * 0.02);
        col += uSunCol * vec3(0.05, 0.2, 0.2) * pow(max(dot(d, normalize(uSunDir + vec3(0.0, 0.6, 0.0))), 0.0), 8.0) * 0.6;
        gl_FragColor = vec4(col * uExp, 1.0);
      }`,
  }));
  vol.renderOrder = -9; vol.frustumCulled = false; vol.visible = false;

  // light shafts reaching down from the surface: a few long, soft additive slabs
  const shaftMat = new THREE.ShaderMaterial({
    uniforms: U, transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, side: THREE.DoubleSide, toneMapped: false,
    vertexShader: `varying vec2 vUv; varying vec3 vW; void main(){ vUv = uv; vec4 w = modelMatrix * vec4(position, 1.0); vW = w.xyz; gl_Position = projectionMatrix * viewMatrix * w; }`,
    fragmentShader: `uniform float uTime, uUW, uExp; uniform vec3 uSunCol, uCam; varying vec2 vUv; varying vec3 vW;
      void main(){
        float s = sin(vUv.x * 22.0 + uTime * 0.7) * 0.5 + 0.5; s *= sin(vUv.x * 9.0 - uTime * 0.4 + 1.3) * 0.5 + 0.5;
        float a = s * smoothstep(0.0, 0.3, vUv.y) * smoothstep(1.0, 0.8, vUv.y) * smoothstep(0.0, 0.25, vUv.x) * smoothstep(1.0, 0.75, vUv.x);
        a *= 1.0 - smoothstep(10.0, 40.0, length(uCam - vW));
        gl_FragColor = vec4(vec3(0.35, 0.75, 0.7) * uSunCol * a * 0.09 * uUW * uExp, 1.0);
      }`,
  });
  const shafts = new THREE.Group();
  const sr = rng(808);
  for (let i = 0; i < 9; i++) {
    const m = new THREE.Mesh(new THREE.PlaneGeometry(9 + sr() * 6, 30), shaftMat);
    m.position.set((sr() - 0.5) * 30, -15, (sr() - 0.5) * 30);
    m.rotation.set(0.25, sr() * Math.PI, 0.18); m.frustumCulled = false; shafts.add(m);
  }
  shafts.visible = false;

  // bubbles: points in a box that follows the camera, rising and wobbling, drawn as little rings
  const BN = mobile ? 260 : 520, BOX = 14;
  const bp = new Float32Array(BN * 3), br = rng(31);
  for (let i = 0; i < BN * 3; i++) bp[i] = br() * BOX;
  const bgeo = new THREE.BufferGeometry(); bgeo.setAttribute('position', new THREE.Float32BufferAttribute(bp, 3));
  const BU = { uCam: U.uCam, uTime: U.uTime, uRise: { value: 0 }, uAlpha: { value: 0 }, uPR: { value: 1 }, uWL: U.uWL };
  const bubbles = new THREE.Points(bgeo, new THREE.ShaderMaterial({
    uniforms: BU, transparent: true, depthWrite: false, toneMapped: false,
    vertexShader: `uniform vec3 uCam; uniform float uTime, uRise, uPR, uWL; varying float vA;
      void main(){
        float r = fract(position.x * 7.13 + position.z * 3.1);
        vec3 p = position + vec3(sin(uTime * (2.0 + r * 3.0) + position.y) * 0.08, uRise * (0.6 + r * 0.9), cos(uTime * (1.7 + r * 2.0) + position.x) * 0.08);
        p = mod(p - uCam, ${BOX.toFixed(1)}) - ${(BOX / 2).toFixed(1)} + uCam;
        vec4 mv = viewMatrix * vec4(p, 1.0);
        float d = -mv.z;
        vA = smoothstep(0.25, 1.2, d) * (1.0 - smoothstep(${(BOX * 0.25).toFixed(1)}, ${(BOX * 0.5).toFixed(1)}, d)) * step(p.y, uWL - 0.05);
        gl_PointSize = uPR * (0.25 + r * r * 1.1) * 60.0 / max(d, 0.3);
        gl_Position = projectionMatrix * mv;
      }`,
    fragmentShader: `uniform float uAlpha; varying float vA;
      void main(){
        vec2 q = gl_PointCoord - 0.5; float l = length(q);
        if (l > 0.5) discard;
        float ring = smoothstep(0.32, 0.45, l) * (1.0 - smoothstep(0.45, 0.5, l));
        float hi = smoothstep(0.16, 0.0, length(q - vec2(-0.14, -0.14)));
        float a = (ring * 0.8 + hi + 0.08) * uAlpha * vA;
        gl_FragColor = vec4(vec3(0.75, 0.95, 1.0), a);
      }`,
  }));
  bubbles.frustumCulled = false; bubbles.visible = false;

  const group = new THREE.Group(); group.add(plane, shafts, bubbles);
  return { group, vol, U, BU, shafts, bubbles, plane };
}
