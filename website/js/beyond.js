// The epilogue after the lobby, driven by scroll (q = 0..1 through #beyond): the camera twirls down into
// the ground, falls through the shaft past caves, ores and a lava lake, splashes into a flooded cave just
// above bedrock, swims out along a dark flooded tunnel that comes up under a spruce cliff into the plunge
// pool of a waterfall, breaks the surface, rises up beside the falls and over the lip, and swings round to
// settle behind Alex and her dog, where the last scene plays on its own clock.
import * as THREE from 'three';
import { buildDepths, SHAFT, EDGE_Z, CAVES, WL, SHORE, WC, TUN_A, TUN_B, FALLS } from './depths.js?v=9053ec3';
import { buildOcean } from './ocean.js?v=9053ec3';
import { createCast } from './cast.js?v=9053ec3';

const clamp = (v, a, b) => Math.min(b, Math.max(a, v));
const sm = (a, b, x) => { const t = clamp((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t); };
const lerp = (a, b, t) => a + (b - a) * t;
const easeIO = t => t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2;
const TAU = Math.PI * 2;
const near = (a, ref) => a + TAU * Math.round((ref - a) / TAU);
const V = (x, y, z) => new THREE.Vector3(x, y, z);

// scroll beats
export const Q = { twirl: 0.08, desc: 0.36, cut: 0.5, surface: 0.665, bob: 0.705, climb: 0.93, seq: 0.94 };
const SUN_E = 0.048;                                  // sunset elevation (radians)

export function createBeyond(env) {
  const { renderer, scene, camera, world, clouds, party, skyU, atmos, sun, hemi, key, applySun, audio, flash, mobile } = env;
  let D = null, cast = null, O = null;

  // ---------------------------------------------------------------- paths

  const SX = SHAFT.x, SZ = SHAFT.y;
  const dirAngles = d => [Math.atan2(-d.x, -d.z), Math.asin(clamp(d.y / d.length(), -1, 1))];
  // the flooded cave: sink under the surface, turn, and swim off down the tunnel into the dark
  const tunA = x => V(x, TUN_A.y + Math.sin(x * 0.21) * 0.8, TUN_A.z + Math.sin(x * 0.13 + 1) * 2.2);
  const caveC = CAVES[2].c;
  const caveP = new THREE.CatmullRomCurve3([V(SX, WC + 0.4, SZ), V(SX + 0.1, WC - 1.4, SZ + 0.6), V(caveC[0] - 0.5, -95.2, caveC[2] + 0.8), tunA(-3), tunA(-10), tunA(-17), tunA(-24), tunA(-30)], false, 'centripetal');
  const caveL = new THREE.CatmullRomCurve3([V(SX, WC - 6, SZ + 0.4), V(SX + 0.2, -97, SZ + 2.5), tunA(-4), tunA(-11), tunA(-18), tunA(-25), tunA(-31), tunA(-35)], false, 'centripetal');
  // under the cliff: along the tunnel towards the light, up into the plunge pool, out under the falls
  const tunB = z => V(TUN_B.x + Math.sin(z * 0.17 + 2) * 0.9, TUN_B.y + Math.sin(z * 0.25) * 0.6, z);
  const swimPos = new THREE.CatmullRomCurve3([tunB(EDGE_Z - 25), tunB(EDGE_Z - 18), tunB(EDGE_Z - 11), tunB(EDGE_Z - 4), V(FALLS.x + 0.6, -5.2, EDGE_Z + 3), V(FALLS.x + 1.3, -2.2, EDGE_Z + 6.5), V(FALLS.x + 1.6, WL - 0.6, EDGE_Z + 9), V(FALLS.x + 1.6, WL + 0.8, EDGE_Z + 9.6)], false, 'centripetal');
  const swimLook = new THREE.CatmullRomCurve3([tunB(EDGE_Z - 20), tunB(EDGE_Z - 13), tunB(EDGE_Z - 6), V(FALLS.x, -5, EDGE_Z + 5), V(FALLS.x + 1, 1, EDGE_Z + 12), V(FALLS.x + 0.8, WL + 3, EDGE_Z + 6), V(FALLS.x, 5, EDGE_Z + 1), V(FALLS.x - 0.6, 6.8, EDGE_Z)], false, 'centripetal');
  // from the pool up beside the falls, over the lip, and round behind the three of them
  const climbPos = new THREE.CatmullRomCurve3([V(FALLS.x + 1.6, WL + 0.8, EDGE_Z + 9.6), V(FALLS.x + 2.6, 4.6, EDGE_Z + 7.2), V(FALLS.x + 2.7, 8.4, EDGE_Z + 5), V(FALLS.x + 1.6, 11.9, EDGE_Z + 2.8), V(FALLS.x - 1.2, 13.1, EDGE_Z - 2.2), V(-168.3, 13.2, 20.6), V(-170.8, 12.6, 20.7), V(-171.55, 12.35, 21.3)], false, 'centripetal');
  const climbLook = new THREE.CatmullRomCurve3([V(FALLS.x - 0.6, 6.8, EDGE_Z), V(FALLS.x - 0.4, 7.8, EDGE_Z + 0.4), V(FALLS.x - 0.2, 10.2, EDGE_Z + 0.3), V(FALLS.x - 0.4, 10.6, EDGE_Z - 4), V(-167.5, 11, 25), V(-171.6, 10.6, 28.8), V(-172.0, 10.3, 31.2), V(-172.15, 10.2, 32)], false, 'centripetal');
  const NS = 800;
  const angles = (P, L) => {
    const Y = new Float32Array(NS + 1), Pt = new Float32Array(NS + 1); let prev = null; const a = new THREE.Vector3(), b = new THREE.Vector3();
    for (let i = 0; i <= NS; i++) { P.getPoint(i / NS, a); L.getPoint(i / NS, b); const [y, p] = dirAngles(b.sub(a)); prev = prev === null ? y : near(y, prev); Y[i] = prev; Pt[i] = p; }
    return [Y, Pt];
  };
  const [caveYaw, cavePitch] = angles(caveP, caveL);
  const [swimYaw, swimPitch] = angles(swimPos, swimLook);
  const [climbYaw, climbPitch] = angles(climbPos, climbLook);
  { const off = TAU * Math.round((swimYaw[NS] - climbYaw[0]) / TAU); climbYaw.forEach((v, i) => { climbYaw[i] = v + off; }); }
  const sample = (arr, t) => { const f = clamp(t, 0, 1) * NS, i = Math.min(NS - 1, Math.floor(f)); return lerp(arr[i], arr[i + 1], f - i); };

  // ---------------------------------------------------------------- state

  const eul = new THREE.Euler(0, 0, 0, 'YXZ');
  const tgtS = V(SHAFT.x, 0, SHAFT.y);
  const P0 = new THREE.Vector3(), pos = new THREE.Vector3(), tmp = new THREE.Vector3();
  let prevQ = 0, prevY = 1, shake = 0, flashA = 0, flashCol = '0,0,0', active = false, burst = 0, caveYaw0 = 0;
  const FALLS_AT = V(FALLS.x, (FALLS.top + WL) / 2, FALLS.lip + 1);
  const FOG_A = new THREE.Vector3(0.008, 0.045, 0.06), FOG_B = new THREE.Vector3(0.03, 0.15, 0.17);
  const fired = new Set();
  const cue = (name, cond) => { if (cond && !fired.has(name)) { fired.add(name); audio.cue(name); return true; } return false; };

  function prepare() {
    if (D) return;
    D = buildDepths({ heightAt: world.heightAt, mobile });
    D.groupA.visible = D.groupB.visible = D.motes.visible = false;
    scene.add(D.groupA, D.groupB, D.motes);
    O = buildOcean({ WL, skyU, sunDir: atmos.uniforms.uSunDir, sunCol: atmos.uniforms.uSunCol, island: [-220, -70, -124, SHORE], mobile });
    O.group.visible = false; scene.add(O.group, O.vol);
    cast = createCast({ scene });
  }

  function hideWorld(h) {
    world.group.visible = !h; clouds.mesh.visible = !h;
    for (const m of party) m.player.root.visible = !h;
  }

  function aim(yaw, pitch, roll) { camera.rotation.order = 'YXZ'; camera.rotation.set(pitch, yaw, roll); }

  // ---------------------------------------------------------------- frame

  function update(q, dt, t) {
    if (q <= 0.0005 || !D) {
      if (active) {
        active = false; hideWorld(false);
        if (D) { D.groupA.visible = D.groupB.visible = D.motes.visible = false; cast.group.visible = false; cast.reset(); O.group.visible = O.vol.visible = false; O.U.uWL.value = WL; }
        atmos.uniforms.uRays.value = 0.55; fired.clear(); flash.style.opacity = 0; renderer.toneMappingExposure = 1.15;
      }
      audio.epi({ active: false });
      prevQ = q; prevY = camera.position.y; return { active: false };
    }
    active = true;
    const U = D.U;

    // ------------------------------------------------ camera
    P0.copy(camera.position); eul.setFromQuaternion(camera.quaternion, 'YXZ');
    const yaw0 = eul.y, pitch0 = eul.x;
    let yaw, pitch, roll = 0;
    const thStart = Math.atan2(P0.x - SX, P0.z - SZ);
    const TURN = TAU * 0.9;
    if (q < Q.twirl) {
      // twirl round the hole in front of the party, rising, then dive in looking straight down
      const u = q / Q.twirl, e = easeIO(u);
      const r0 = Math.hypot(P0.x - SX, P0.z - SZ), th = thStart + e * TURN;
      const r = r0 * (1 - sm(0.2, 0.97, u));
      const y = lerp(P0.y, -1.6, sm(0.7, 1, u)) + Math.sin(Math.PI * sm(0, 0.75, u)) * 2.6;
      pos.set(SX + r * Math.sin(th), y, SZ + r * Math.cos(th));
      // keep the party in frame while circling, then turn down into the hole
      tmp.set(0, 0.9, 0).lerp(tgtS, sm(0.25, 0.8, u)).sub(pos);
      const [yt, pt] = dirAngles(tmp);
      const yIn = lerp(near(yt, th), th, sm(0.55, 0.85, u));
      yaw = lerp(near(yaw0, yIn), yIn, sm(0, 0.15, u));
      pitch = lerp(lerp(pitch0, pt, sm(0, 0.15, u)), -Math.PI / 2 + 1e-4, sm(0.7, 0.95, u));
    } else if (q < Q.desc) {
      // down the shaft, turning slowly; looks out a little more where it opens into a cave
      const u = (q - Q.twirl) / (Q.desc - Q.twirl);
      const y = lerp(-1.6, WC + 0.4, u);
      const sway = 0.3 * sm(0, 0.04, u) * (1 - sm(0.9, 1, u));
      pos.set(SX + Math.sin(u * 31) * sway, y, SZ + Math.cos(u * 23) * sway);
      yaw = thStart + TURN + u * TAU * 1.1;
      let lift = 0;
      for (const C of CAVES) lift = Math.max(lift, sm(C.c[1] + C.r[1] + 3, C.c[1] + C.r[1] - 1, y) * (1 - sm(C.floor + 1, C.floor - 2, y)) * (C.water ? 1 - sm(0.88, 1, u) : 1));
      pitch = lerp(-Math.PI / 2 + 1e-4, -1.18, sm(0, 0.06, u)) + 0.5 * lift;
      caveYaw0 = yaw;
    } else if (q < Q.cut) {
      // into the water: sink, level out, swim off along the flooded tunnel as the light runs out
      const u = (q - Q.desc) / (Q.cut - Q.desc), s = easeIO(u) * 0.6 + u * 0.4;
      caveP.getPoint(s, pos);
      const yw = sample(caveYaw, s);
      yaw = lerp(near(thStart + TURN + TAU * 1.1, yw), yw, sm(0, 0.22, u));
      pitch = lerp(-1.18, sample(cavePitch, s), sm(0, 0.18, u)) + Math.sin(t * 0.8) * 0.01;
      roll = Math.sin(t * 0.6) * 0.03 * sm(0.1, 0.3, u);
    } else if (q < Q.surface) {
      // under the cliff: along the tunnel towards the light, up into the pool under the falls
      const u = (q - Q.cut) / (Q.surface - Q.cut), s = easeIO(u) * 0.5 + u * 0.5;
      swimPos.getPoint(s, pos);
      yaw = sample(swimYaw, s); pitch = sample(swimPitch, s) + Math.sin(t * 0.9) * 0.01 * (1 - u);
      roll = Math.sin(t * 0.7) * 0.03 * (1 - u);
    } else if (q < Q.bob) {
      // bobbing in the pool, the falls roaring down in front, Alex up on the edge to the left
      swimPos.getPoint(1, pos); pos.y += Math.sin(t * 1.3) * 0.12 + Math.sin(t * 2.1) * 0.05;
      yaw = swimYaw[NS]; pitch = swimPitch[NS] + Math.sin(t * 1.3 + 0.6) * 0.01;
      roll = Math.sin(t * 0.9) * 0.025;
    } else if (q < Q.climb) {
      // up beside the falls, over the lip and round behind them
      const u = (q - Q.bob) / (Q.climb - Q.bob);
      const s = easeIO(u) * 0.8 + u * 0.2;
      climbPos.getPoint(s, pos);
      if (s < 0.05) pos.y += (Math.sin(t * 1.3) * 0.12) * (1 - s / 0.05);
      yaw = sample(climbYaw, s); pitch = sample(climbPitch, s);
      roll = -0.12 * Math.sin(Math.PI * sm(0.35, 0.85, s));
    } else {
      climbPos.getPoint(1, pos);
      yaw = climbYaw[NS] + Math.sin(t * 0.21) * 0.006; pitch = climbPitch[NS] + Math.sin(t * 0.17) * 0.004;
    }
    camera.position.copy(pos); aim(yaw, pitch, roll);

    // ------------------------------------------------ what's shown
    const cy = camera.position.y;
    const below = cy < 0.03 || q >= Q.twirl;
    hideWorld(below);
    const sea = q >= Q.cut;
    const wl = sea ? WL : WC;                              // the water the camera is in: the cave's, then the sea's
    const uw = q >= Q.desc - 0.01 ? sm(wl + 0.15, wl - 0.25, cy) : 0;   // how far under the water the camera is
    D.groupA.visible = below && !sea;
    D.groupB.visible = sea;
    O.group.visible = uw > 0 || sea; O.plane.visible = sea; O.U.uWL.value = wl;
    O.U.uFog.value.copy(sea ? FOG_B : FOG_A); D.U.uWaterFog.value.copy(sea ? FOG_B : FOG_A);
    cast.group.visible = sea;
    D.motes.visible = below && !sea;
    O.vol.visible = uw > 0.5; O.vol.position.copy(camera.position);
    O.bubbles.visible = uw > 0; O.shafts.visible = sea && uw > 0;
    O.shafts.position.set(FALLS.x, WL, FALLS.lip + 6);
    const inRock = below && !sea;

    // ------------------------------------------------ light + sky
    const sunset = q > Q.twirl + 0.08;
    if (sunset) {
      applySun(SUN_E, 0);
      skyU.glowAmt.value *= 0.6;
      atmos.uniforms.uMist.value = 0;
      atmos.uniforms.uRays.value = 0.3;
    } else {
      atmos.uniforms.uRays.value = inRock ? 0 : 0.55;
    }
    if (inRock && cy < -6) { atmos.uniforms.uHor.value.set(0, 0, 0); atmos.uniforms.uMist.value = 0; atmos.uniforms.uRays.value = 0; }
    if (uw > 0) { atmos.uniforms.uHor.value.lerp(tmp.set(0.006, 0.035, 0.045), uw); atmos.uniforms.uRays.value *= 1 - uw; }

    // block light: daylight copied from the atmosphere, tinted purple in the void
    const A = atmos.uniforms;
    U.uSunDir.value.copy(A.uSunDir.value);
    U.uSunCol.value.copy(A.uSunCol.value).multiplyScalar(sunset ? 1.15 : 1.0);
    // by the sea the low sun is softer and the sky fills the shade
    if (sea) { U.uSunCol.value.multiplyScalar(0.3); U.uAmb.value.set(0.74, 0.72, 0.76); }
    else U.uAmb.value.copy(A.uAmb.value).multiplyScalar(1.1);
    U.uCam.value.copy(camera.position);
    U.uTime.value = t;
    // a lantern on the camera underground; cold and dimmer once under water, gone as the pool's light takes over
    const lantern = inRock ? sm(0.2, -3, cy) : sea ? uw * (1 - sm(EDGE_Z - 6, EDGE_Z + 2, camera.position.z)) * 0.7 : 0;
    U.uLanternCol.value.set(lerp(1.0, 0.55, uw), lerp(0.8, 0.85, uw), lerp(0.6, 1.0, uw)).multiplyScalar(1.7 * lantern);
    U.uOre.value = 1;
    U.uUW.value = uw;
    // the sea: its clock, the camera, how far down we are; bubbles rise faster while we swim up
    O.U.uTime.value = t; O.U.uCam.value.copy(camera.position); O.U.uUW.value = uw;
    O.U.uExp.value = renderer.toneMappingExposure / 1.15;
    burst *= Math.exp(-dt * 0.9);
    O.BU.uRise.value += dt * (1.1 + 3.5 * burst + (q > Q.cut && q < Q.surface && q > prevQ ? 1.2 : 0));
    O.BU.uAlpha.value = uw * (0.55 + 0.45 * burst); O.BU.uPR.value = env.pixelRatio();
    D.torches.forEach((tr, i) => { const f = 0.85 + 0.1 * Math.sin(t * 13 + tr.ph) + 0.05 * Math.sin(t * 29 + tr.ph * 2); U.uTorch.value[i].set(tr.pos.x, tr.pos.y + 0.1, tr.pos.z, 2.8 * f); });
    U.uLava.value.set(D.lavaPos.x, D.lavaPos.y, D.lavaPos.z, 2.4 * (0.92 + 0.08 * Math.sin(t * 1.7)));

    // dust falling up past the camera in the shaft; specks drifting in the flooded cave
    const falling = inRock && uw < 0.5 ? 1 : 0;
    D.PU.uOff.value.y += dt * (falling ? 9 : 0.25); D.PU.uOff.value.x += dt * 0.3;
    D.PU.uCol.value.setRGB(falling ? 1.0 : 0.45, falling ? 0.82 : 0.75, falling ? 0.6 : 0.85);
    D.PU.uAlpha.value = falling ? 0.5 * lantern : 0.35 * uw;
    D.PU.uSize.value = falling ? 0.6 : 0.8;
    D.PU.uPR.value = env.pixelRatio();

    // the cliff: sun just above the horizon, Alex, Steve and the dog lit warm from behind
    if (sea) {
      const fc = cast.focus;
      sun.target.position.copy(fc); sun.position.copy(fc).addScaledVector(A.uSunDir.value, 60);
      const sc = sun.shadow.camera;
      if (sc.right !== 5) { sc.left = -5; sc.right = 5; sc.top = 5; sc.bottom = -5; sc.updateProjectionMatrix(); }
      key.intensity = 0.75; key.position.copy(camera.position).add(tmp.set(1.5, 2.5, -2)); key.target.position.copy(fc);
      hemi.intensity = 0.9;
    }

    renderer.toneMappingExposure = lerp(1.15, 0.74, sm(Q.climb - 0.08, Q.climb, q));

    // ------------------------------------------------ the last scene (its own clock)
    if (q > Q.seq) cast.start(t);
    if (q < Q.climb - 0.04 && cast.started) { cast.reset(); }
    const cs = cast.update(t);
    for (const ev of cs.events) audio.cue(ev.startsWith('step') ? 'step' : ev);

    // ------------------------------------------------ moments: sound, shake, flashes
    const fwd = q > prevQ;
    if (fwd) {
      if (prevY >= 0 && cy < 0 && q < Q.twirl + 0.01) { audio.cue('dig'); shake = Math.max(shake, 0.6); flashA = 0.85; flashCol = '24,14,8'; }
      for (const C of CAVES) if (prevY > C.c[1] + C.r[1] && cy <= C.c[1] + C.r[1] && q < Q.desc) { audio.cue('cave'); shake = Math.max(shake, 0.35); }
      if (prevY > -56 && cy <= -56 && q < Q.desc) audio.cue('deep');
      if (!sea && prevY > WC && cy <= WC) { audio.cue('plunge'); burst = 1; shake = Math.max(shake, 0.5); flashA = 0.5; flashCol = '200,230,255'; }
      if (prevQ < Q.cut + 0.015 && q >= Q.cut + 0.015) audio.cue('reveal');
      if (sea && prevY < WL && cy >= WL) { audio.cue('surface'); shake = Math.max(shake, 0.25); }
      if (prevQ < Q.bob + 0.01 && q >= Q.bob + 0.01) audio.cue('whoosh');
      if (prevQ < Q.bob + 0.12 && q >= Q.bob + 0.12) audio.cue('whoosh');
      if (prevQ < Q.climb - 0.05 && q >= Q.climb - 0.05) audio.cue('summit');
    }
    if (shake > 0.002 && !env.reduceMotion) {
      const a = shake, n = (f, o) => Math.sin(t * f + o) * 0.6 + Math.sin(t * f * 1.7 + o * 3) * 0.4;
      camera.position.add(tmp.set(n(31, 1) * 0.09 * a, n(37, 4) * 0.09 * a, 0).applyQuaternion(camera.quaternion));
      camera.rotateZ(n(23, 7) * 0.02 * a);
    }
    shake *= Math.exp(-dt * 2.6);
    flashA *= Math.exp(-dt * 3.2);
    // passing through the ground itself: dark for a moment
    const groundDark = q < Q.twirl + 0.01 ? 1 - sm(0.0, 0.9, Math.abs(cy - 0.1)) : 0;
    // the tunnel running out of light, then the light at the end of the other one
    const dive = sm(Q.desc + (Q.cut - Q.desc) * 0.62, Q.cut, q) * (1 - sm(Q.cut, Q.cut + 0.018, q));
    const fo = Math.max(flashA, groundDark * 0.9, dive);
    flash.style.opacity = fo.toFixed(3);
    flash.style.background = dive >= Math.max(flashA, groundDark * 0.9) ? 'rgb(1,6,10)' : groundDark > flashA ? 'rgb(18,11,6)' : `rgb(${flashCol})`;

    // continuous sound beds
    const speed = dt > 0 ? Math.abs(cy - prevY) / dt : 0;
    const fallsNear = sea ? Math.pow(clamp(1 - camera.position.distanceTo(FALLS_AT) / 32, 0, 1), 1.4) : 0;
    audio.epi({ under: inRock && uw < 0.5 ? 1 : 0, speed: inRock && uw < 0.5 ? speed : 0, falls: fallsNear, fallsUnder: uw, water: uw, swim: uw * (q > prevQ ? 1 : 0.4), sea: sea ? (1 - uw) * (1 - 0.6 * sm(Q.bob, Q.climb, q)) : 0,
      rise: q > Q.bob && q < Q.climb ? sm(Q.bob, Q.climb - 0.03, q) : 0, cliff: sm(Q.climb - 0.06, Q.climb, q), active: true });

    prevQ = q; prevY = cy;
    return { active: true, below, text: cs.text && q > Q.seq, cine: q > 0.004 && !(cs.text && q > Q.seq) };
  }

  return { prepare, update, get ready() { return !!D; }, get cast() { return cast; } };
}
