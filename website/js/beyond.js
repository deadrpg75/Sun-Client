// The epilogue after the lobby, driven by scroll (q = 0..1 through #beyond): the camera twirls down into
// the ground, falls through the shaft past caves, ores and a lava lake, breaks through bedrock and drops
// into the void, plunges into a dark sea, rises through it among bubbles and light shafts, breaks the
// surface in front of a spruce-topped cliff where Alex sits watching the horizon, then swings up and round
// to settle behind her and her dog, where the last scene plays on its own clock.
import * as THREE from 'three';
import { buildDepths, BOT, SHAFT, B_TOP, EDGE_Z, CAVES, WL, SHORE } from './depths.js';
import { buildOcean } from './ocean.js';
import { createCast } from './cast.js';

const clamp = (v, a, b) => Math.min(b, Math.max(a, v));
const sm = (a, b, x) => { const t = clamp((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t); };
const lerp = (a, b, t) => a + (b - a) * t;
const easeIO = t => t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2;
const TAU = Math.PI * 2;
const near = (a, ref) => a + TAU * Math.round((ref - a) / TAU);
const V = (x, y, z) => new THREE.Vector3(x, y, z);

// scroll beats
export const Q = { twirl: 0.08, desc: 0.44, plunge: 0.5, surface: 0.775, bob: 0.81, climb: 0.93, seq: 0.94 };
const DIVE = 0.478;                                   // the void starts going dark
const SUN_E = 0.048;                                  // sunset elevation (radians)

export function createBeyond(env) {
  const { renderer, scene, camera, world, clouds, party, skyU, atmos, sun, hemi, key, applySun, audio, flash, mobile } = env;
  let D = null, cast = null, O = null;

  // ---------------------------------------------------------------- paths

  const SX = SHAFT.x, SZ = SHAFT.y;
  const dirAngles = d => [Math.atan2(-d.x, -d.z), Math.asin(clamp(d.y / d.length(), -1, 1))];
  // under the sea: up from the dunes towards the light and the cliff
  const swimPos = new THREE.CatmullRomCurve3([V(-166, -14.5, 92), V(-168.5, -14, 85), V(-170.5, -12, 78), V(-171.2, -5, 72), V(-171.5, WL - 0.7, 67.2), V(-171.5, WL + 1.7, 66.4)], false, 'centripetal');
  const swimLook = new THREE.CatmullRomCurve3([V(-168, -14, 70), V(-170, -2, 60), V(-171, 3, 50), V(-171.4, 4.5, 38), V(-171.6, 6.2, 28), V(-171.7, 6.8, 26)], false, 'centripetal');
  // from the surface up past the cliff and round behind the three of them
  const climbPos = new THREE.CatmullRomCurve3([V(-171.5, WL + 1.7, 66.4), V(-170.8, 5.4, 50), V(-169, 8.6, 38), V(-167.6, 11.2, 30.5), V(-165.7, 12.5, 25.6), V(-167.3, 13.3, 21.9), V(-170.8, 12.6, 20.7), V(-171.55, 12.35, 21.3)], false, 'centripetal');
  const climbLook = new THREE.CatmullRomCurve3([V(-171.7, 6.8, 26), V(-171.7, 9.4, 26), V(-171.7, 10.2, 26), V(-171.65, 10.7, 26), V(-171.5, 10.8, 26.4), V(-171.6, 10.6, 28.8), V(-172.0, 10.3, 31.2), V(-172.15, 10.2, 32)], false, 'centripetal');
  const NS = 800;
  const angles = (P, L) => {
    const Y = new Float32Array(NS + 1), Pt = new Float32Array(NS + 1); let prev = null; const a = new THREE.Vector3(), b = new THREE.Vector3();
    for (let i = 0; i <= NS; i++) { P.getPoint(i / NS, a); L.getPoint(i / NS, b); const [y, p] = dirAngles(b.sub(a)); prev = prev === null ? y : near(y, prev); Y[i] = prev; Pt[i] = p; }
    return [Y, Pt];
  };
  const [swimYaw, swimPitch] = angles(swimPos, swimLook);
  const [climbYaw, climbPitch] = angles(climbPos, climbLook);
  { const off = TAU * Math.round((swimYaw[NS] - climbYaw[0]) / TAU); climbYaw.forEach((v, i) => { climbYaw[i] = v + off; }); }
  const sample = (arr, t) => { const f = clamp(t, 0, 1) * NS, i = Math.min(NS - 1, Math.floor(f)); return lerp(arr[i], arr[i + 1], f - i); };

  // ---------------------------------------------------------------- state

  const eul = new THREE.Euler(0, 0, 0, 'YXZ');
  const tgtS = V(SHAFT.x, 0, SHAFT.y);
  const P0 = new THREE.Vector3(), pos = new THREE.Vector3(), tmp = new THREE.Vector3();
  let prevQ = 0, prevY = 1, shake = 0, flashA = 0, flashCol = '0,0,0', active = false, burst = 0;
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
        if (D) { D.groupA.visible = D.groupB.visible = D.motes.visible = false; cast.group.visible = false; cast.reset(); O.group.visible = O.vol.visible = false; }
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
      const y = lerp(-1.6, BOT - 5, u);
      const sway = 0.3 * sm(0, 0.04, u);
      pos.set(SX + Math.sin(u * 31) * sway, y, SZ + Math.cos(u * 23) * sway);
      yaw = thStart + TURN + u * TAU * 1.1;
      let lift = 0;
      for (const C of CAVES) lift = Math.max(lift, sm(C.c[1] + C.r[1] + 3, C.c[1] + C.r[1] - 1, y) * (1 - sm(C.floor + 1, C.floor - 2, y)));
      pitch = lerp(-Math.PI / 2 + 1e-4, -1.18, sm(0, 0.06, u)) + 0.5 * lift;
    } else if (q < Q.plunge) {
      // out of the bottom into the void, still falling, turning slowly into the dark
      const u = (q - Q.desc) / (Q.plunge - Q.desc);
      pos.set(SX + Math.sin(u * 3) * 0.6, BOT - 5 - 70 * (u * 0.6 + 0.4 * u * u), SZ + Math.cos(u * 2) * 0.6);
      yaw = thStart + TURN + TAU * 1.1 + u * 1.6;
      pitch = lerp(-1.18, -1.42, sm(0, 1, u));
      roll = Math.sin(u * Math.PI) * 0.12;
    } else if (q < Q.surface) {
      // in the sea: rising from the dunes towards the surface, the cliff above
      const u = (q - Q.plunge) / (Q.surface - Q.plunge), s = easeIO(u) * 0.8 + u * 0.2;
      swimPos.getPoint(s, pos);
      yaw = sample(swimYaw, s); pitch = sample(swimPitch, s) + Math.sin(t * 0.9) * 0.01 * (1 - u);
      roll = Math.sin(t * 0.7) * 0.03 * (1 - u);
    } else if (q < Q.bob) {
      // bobbing on the swell, looking up at her on the edge of the cliff
      swimPos.getPoint(1, pos); pos.y += Math.sin(t * 1.3) * 0.12 + Math.sin(t * 2.1) * 0.05;
      yaw = swimYaw[NS]; pitch = swimPitch[NS] + Math.sin(t * 1.3 + 0.6) * 0.01;
      roll = Math.sin(t * 0.9) * 0.025;
    } else if (q < Q.climb) {
      // up out of the water, past the cliff top and round behind them
      const u = (q - Q.bob) / (Q.climb - Q.bob);
      const s = easeIO(u) * 0.85 + u * 0.15;
      climbPos.getPoint(s, pos);
      if (s < 0.05) pos.y += (Math.sin(t * 1.3) * 0.12) * (1 - s / 0.05);
      yaw = sample(climbYaw, s); pitch = sample(climbPitch, s);
      roll = -0.16 * Math.sin(Math.PI * sm(0.25, 0.8, s));
    } else {
      const u = (q - Q.climb) / (1 - Q.climb);
      climbPos.getPoint(1, pos);
      yaw = climbYaw[NS] + Math.sin(t * 0.21) * 0.006; pitch = climbPitch[NS] + Math.sin(t * 0.17) * 0.004 + 0 * u;
    }
    camera.position.copy(pos); aim(yaw, pitch, roll);

    // ------------------------------------------------ what's shown
    const cy = camera.position.y;
    const below = cy < 0.03 || q >= Q.twirl;
    hideWorld(below);
    const sea = q >= Q.plunge;
    const uw = sea ? sm(WL + 0.15, WL - 0.25, cy) : 0;   // how far under the water the camera is
    D.groupA.visible = below && !sea;
    D.groupB.visible = O.group.visible = q > DIVE;
    cast.group.visible = sea;
    D.motes.visible = below && !sea;
    O.vol.visible = uw > 0.5; O.vol.position.copy(camera.position);
    O.shafts.visible = O.bubbles.visible = uw > 0;
    O.shafts.position.set(-171, WL, 76);
    const inRock = below && q < Q.desc + 0.012;

    // ------------------------------------------------ light + sky
    const sunset = q > Q.twirl + 0.08;
    const voidAmt = sunset ? (sea ? 0 : 1) : 0;
    if (sunset) {
      applySun(SUN_E, 0);
      const vz = [0.018, 0.011, 0.04], vh = [0.15, 0.085, 0.2];
      const z = skyU.zen.value, h = skyU.hor.value;
      z.set(lerp(z.x, vz[0], voidAmt), lerp(z.y, vz[1], voidAmt), lerp(z.z, vz[2], voidAmt));
      h.set(lerp(h.x, vh[0], voidAmt * 0.85), lerp(h.y, vh[1], voidAmt * 0.85), lerp(h.z, vh[2], voidAmt * 0.85));
      skyU.stars.value = Math.max(skyU.stars.value, 0.55 * voidAmt);
      skyU.glowAmt.value *= 0.6;
      const A = atmos.uniforms;
      A.uHor.value.lerp(tmp.set(0.012, 0.006, 0.022), voidAmt);
      A.uAmb.value.lerp(tmp.set(0.006, 0.004, 0.012), voidAmt);
      A.uMist.value = 0;
      A.uRays.value = 0.3 * (1 - voidAmt);
    } else {
      atmos.uniforms.uRays.value = inRock ? 0 : 0.55;
    }
    if (inRock && cy < -6) { atmos.uniforms.uHor.value.set(0, 0, 0); atmos.uniforms.uMist.value = 0; atmos.uniforms.uRays.value = 0; }
    if (uw > 0) { atmos.uniforms.uHor.value.lerp(tmp.set(0.006, 0.035, 0.045), uw); atmos.uniforms.uRays.value *= 1 - uw; }

    // block light: daylight copied from the atmosphere, tinted purple in the void
    const A = atmos.uniforms;
    U.uSunDir.value.copy(A.uSunDir.value);
    U.uSunCol.value.copy(A.uSunCol.value).multiplyScalar(sunset ? 1.15 : 1.0);
    if (sunset) U.uAmb.value.set(lerp(0.4, 1.5, voidAmt), lerp(0.36, 1.05, voidAmt), lerp(0.4, 2.0, voidAmt));
    // by the sea the low sun is softer and the sky fills the shade
    if (sea) { U.uSunCol.value.multiplyScalar(0.3); U.uAmb.value.set(0.74, 0.72, 0.76); }
    else U.uAmb.value.copy(A.uAmb.value).multiplyScalar(1.1);
    U.uCam.value.copy(camera.position);
    U.uTime.value = t;
    const lantern = inRock ? sm(0.2, -3, cy) : 0;
    U.uLanternCol.value.set(1.0, 0.8, 0.6).multiplyScalar(1.7 * lantern);
    U.uOre.value = 1 - 0.6 * sm(Q.desc, Q.plunge, q);
    U.uUW.value = uw;
    // the sea: its clock, the camera, how far down we are; bubbles rise faster while we swim up
    O.U.uTime.value = t; O.U.uCam.value.copy(camera.position); O.U.uUW.value = uw;
    O.U.uExp.value = renderer.toneMappingExposure / 1.15;
    burst *= Math.exp(-dt * 0.9);
    O.BU.uRise.value += dt * (1.1 + 3.5 * burst + (q < Q.surface && q > prevQ ? 1.2 : 0));
    O.BU.uAlpha.value = uw * (0.55 + 0.45 * burst); O.BU.uPR.value = env.pixelRatio();
    D.torches.forEach((tr, i) => { const f = 0.85 + 0.1 * Math.sin(t * 13 + tr.ph) + 0.05 * Math.sin(t * 29 + tr.ph * 2); U.uTorch.value[i].set(tr.pos.x, tr.pos.y + 0.1, tr.pos.z, 2.8 * f); });
    U.uLava.value.set(D.lavaPos.x, D.lavaPos.y, D.lavaPos.z, 2.4 * (0.92 + 0.08 * Math.sin(t * 1.7)));

    // dust falling up past the camera in the shaft, slow violet motes in the void
    const falling = inRock ? 1 : 0;
    D.PU.uOff.value.y += dt * (falling ? 9 : 0.4); D.PU.uOff.value.x += dt * 0.3;
    D.PU.uCol.value.setRGB(falling ? 1.0 : 0.62, falling ? 0.82 : 0.45, falling ? 0.6 : 1.0);
    D.PU.uAlpha.value = falling ? 0.5 * lantern : 0.9 * voidAmt * sm(Q.desc - 0.01, Q.desc + 0.03, q);
    D.PU.uSize.value = falling ? 0.6 : 1.4;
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
      if (prevY > BOT + 6 && cy <= BOT + 6 && q < Q.desc) audio.cue('crack');
      if (prevY > BOT && cy <= BOT && q < Q.desc + 0.01) { audio.cue('break'); shake = 1.1; flashA = 0.75; flashCol = '200,170,255'; }
      if (prevQ < Q.plunge && q >= Q.plunge) { audio.cue('plunge'); burst = 1; shake = Math.max(shake, 0.5); }
      if (sea && prevY < WL && cy >= WL) { audio.cue('surface'); shake = Math.max(shake, 0.25); }
      if (prevQ < Q.bob + 0.01 && q >= Q.bob + 0.01) audio.cue('whoosh');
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
    // falling into the dark, then opening our eyes under the sea
    const dive = q < Q.desc ? 0 : sm(DIVE, Q.plunge, q) * (1 - sm(Q.plunge, Q.plunge + 0.022, q));
    const fo = Math.max(flashA, groundDark * 0.9, dive);
    flash.style.opacity = fo.toFixed(3);
    flash.style.background = dive >= Math.max(flashA, groundDark * 0.9) ? (q < Q.plunge ? 'rgb(6,4,14)' : 'rgb(3,16,24)') : groundDark > flashA ? 'rgb(18,11,6)' : `rgb(${flashCol})`;

    // continuous sound beds
    const speed = dt > 0 ? Math.abs(cy - prevY) / dt : 0;
    audio.epi({ under: inRock ? 1 : 0, speed: inRock ? speed : 0, void: q > Q.desc && !sea ? voidAmt : 0, water: uw, swim: uw * (q > prevQ ? 1 : 0.4), sea: sea ? (1 - uw) * (1 - 0.6 * sm(Q.bob, Q.climb, q)) : 0,
      rise: q > Q.bob && q < Q.climb ? sm(Q.bob, Q.climb - 0.03, q) : 0, cliff: sm(Q.climb - 0.06, Q.climb, q), active: true });

    prevQ = q; prevY = cy;
    return { active: true, below, text: cs.text && q > Q.seq, cine: q > 0.004 && !(cs.text && q > Q.seq) };
  }

  return { prepare, update, get ready() { return !!D; }, get cast() { return cast; } };
}
