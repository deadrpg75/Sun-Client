// The epilogue after the lobby, driven by scroll (q = 0..1 through #beyond): the camera twirls down into
// the ground, falls through the shaft past caves, ores and a lava lake, breaks through bedrock into the
// void, pulls back to show two worlds ending side by side, swoops under the second one, climbs its cliff
// face and settles behind Alex and her dog at the edge, where the last scene plays on its own clock.
import * as THREE from 'three';
import { buildDepths, BOT, SHAFT, B_TOP, EDGE_Z, CAVES } from './depths.js';
import { createCast } from './cast.js';

const clamp = (v, a, b) => Math.min(b, Math.max(a, v));
const sm = (a, b, x) => { const t = clamp((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t); };
const lerp = (a, b, t) => a + (b - a) * t;
const easeIO = t => t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2;
const TAU = Math.PI * 2;
const near = (a, ref) => a + TAU * Math.round((ref - a) / TAU);
const V = (x, y, z) => new THREE.Vector3(x, y, z);

// scroll beats
export const Q = { twirl: 0.08, desc: 0.46, far: 0.58, hold: 0.64, climb: 0.92, seq: 0.935 };
const SUN_E = 0.048;                                  // sunset elevation (radians)

export function createBeyond(env) {
  const { renderer, scene, camera, world, clouds, party, skyU, atmos, sun, hemi, key, applySun, audio, flash, mobile } = env;
  let D = null, cast = null;

  // ---------------------------------------------------------------- paths

  const SX = SHAFT.x, SZ = SHAFT.y;
  const F = V(-94, BOT - 56, -195), L0 = V(-94, BOT + 14, 0);
  const pull = new THREE.CatmullRomCurve3([V(SX, BOT - 5, SZ), V(SX - 2, BOT - 16, SZ - 9), V(-25, BOT - 42, -95), V(-66, BOT - 50, -150), F], false, 'centripetal');
  const climbPos = new THREE.CatmullRomCurve3([F, V(-128, BOT - 44, -150), V(-182, BOT - 18, -62), V(-207, BOT - 9, 18), V(-197, BOT + 4, 62),
    V(-181, -46, 54), V(-175, -8, 45), V(-170.6, 11.9, 33.6), V(-166.6, 13.7, 26.8), V(-171.0, 12.55, 20.6)], false, 'centripetal');
  const climbLook = new THREE.CatmullRomCurve3([L0, V(-150, BOT + 8, -20), V(-205, BOT + 2, 40), V(-238, BOT + 16, 52), V(-189, BOT + 36, 26),
    V(-176, -26, 26), V(-172, 4, 26), V(-171.9, 10.8, 26), V(-171.9, 10.8, 26), V(-171.8, 10.2, 32)], false, 'centripetal');
  const SETTLE = V(-171.15, 12.35, 21.3);
  const dirAngles = d => [Math.atan2(-d.x, -d.z), Math.asin(clamp(d.y / d.length(), -1, 1))];
  const [yawF0, pitchF] = dirAngles(L0.clone().sub(F));
  // the climb's orientation, sampled and unwrapped so the yaw never jumps
  const NS = 800, climbYaw = new Float32Array(NS + 1), climbPitch = new Float32Array(NS + 1);
  {
    let prev = yawF0; const a = new THREE.Vector3(), b = new THREE.Vector3();
    for (let i = 0; i <= NS; i++) {
      climbPos.getPoint(i / NS, a); climbLook.getPoint(i / NS, b);
      const [y, p] = dirAngles(b.sub(a)); prev = near(y, prev); climbYaw[i] = prev; climbPitch[i] = p;
    }
  }
  const sample = (arr, t) => { const f = clamp(t, 0, 1) * NS, i = Math.min(NS - 1, Math.floor(f)); return lerp(arr[i], arr[i + 1], f - i); };

  // ---------------------------------------------------------------- state

  const eul = new THREE.Euler(0, 0, 0, 'YXZ');
  const tgtS = V(SHAFT.x, 0, SHAFT.y);
  const P0 = new THREE.Vector3(), pos = new THREE.Vector3(), tmp = new THREE.Vector3();
  let prevQ = 0, prevY = 1, shake = 0, flashA = 0, flashCol = '0,0,0', twirlEnd = null, descEndYaw = 0, active = false;
  const fired = new Set();
  const cue = (name, cond) => { if (cond && !fired.has(name)) { fired.add(name); audio.cue(name); return true; } return false; };

  function prepare() {
    if (D) return;
    D = buildDepths({ heightAt: world.heightAt, mobile });
    D.groupA.visible = D.groupB.visible = D.motes.visible = false;
    scene.add(D.groupA, D.groupB, D.motes);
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
        if (D) { D.groupA.visible = D.groupB.visible = D.motes.visible = false; cast.group.visible = false; cast.reset(); }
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
    } else if (q < Q.far) {
      // out of the bottom into the void, turning to look up at the worlds while pulling back
      const u = (q - Q.desc) / (Q.far - Q.desc);
      pull.getPoint(easeIO(u), pos);
      const yd = thStart + TURN + TAU * 1.1, yf = near(yawF0, yd);
      const w = sm(0.08, 0.9, u);
      yaw = lerp(yd, yf, w); pitch = lerp(-1.18, pitchF, w);
      roll = Math.sin(Math.PI * w) * 0.18;
    } else if (q < Q.hold) {
      const u = (q - Q.far) / (Q.hold - Q.far);
      pos.copy(F); yaw = near(yawF0, thStart + TURN + TAU * 1.1); pitch = pitchF + Math.sin(u * Math.PI) * 0.015;
    } else if (q < Q.climb) {
      // past the second world's underside, round its corner and up the cliff face to the top
      const u = (q - Q.hold) / (Q.climb - Q.hold);
      const s = easeIO(u) * 0.85 + u * 0.15;
      climbPos.getPoint(s, pos);
      const base = near(yawF0, thStart + TURN + TAU * 1.1) - yawF0;
      yaw = sample(climbYaw, s) + base; pitch = sample(climbPitch, s);
      roll = -0.42 * Math.sin(Math.PI * sm(0.04, 0.42, s)) + 0.12 * Math.sin(Math.PI * sm(0.55, 0.85, s));
    } else {
      const u = (q - Q.climb) / (1 - Q.climb);
      climbPos.getPoint(1, tmp); pos.lerpVectors(tmp, SETTLE, easeIO(u));
      const base = near(yawF0, thStart + TURN + TAU * 1.1) - yawF0;
      yaw = climbYaw[NS] + base + Math.sin(t * 0.21) * 0.006; pitch = climbPitch[NS] + Math.sin(t * 0.17) * 0.004;
    }
    camera.position.copy(pos); aim(yaw, pitch, roll);

    // ------------------------------------------------ what's shown
    const cy = camera.position.y;
    const below = cy < 0.03 || q >= Q.twirl;
    hideWorld(below);
    D.groupA.visible = below;
    D.groupB.visible = q > Q.desc - 0.03;
    cast.group.visible = q > Q.hold;
    D.motes.visible = below;
    const inRock = below && q < Q.desc + 0.012;

    // ------------------------------------------------ light + sky
    const sunset = q > Q.twirl + 0.08;
    const voidAmt = sunset ? (q < Q.desc ? 1 : 1 - 0.72 * sm(-70, 12, cy)) : 0;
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

    // block light: daylight copied from the atmosphere, tinted purple in the void
    const A = atmos.uniforms;
    U.uSunDir.value.copy(A.uSunDir.value);
    U.uSunCol.value.copy(A.uSunCol.value).multiplyScalar(sunset ? 1.15 : 1.0);
    if (sunset) U.uAmb.value.set(lerp(0.4, 1.5, voidAmt), lerp(0.36, 1.05, voidAmt), lerp(0.4, 2.0, voidAmt));
    else U.uAmb.value.copy(A.uAmb.value).multiplyScalar(1.1);
    U.uCam.value.copy(camera.position);
    U.uTime.value = t;
    const lantern = inRock ? sm(0.2, -3, cy) : 0;
    U.uLanternCol.value.set(1.0, 0.8, 0.6).multiplyScalar(1.7 * lantern);
    U.uOre.value = 1 - 0.6 * sm(Q.desc, Q.far, q);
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
    if (q > Q.hold) {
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
      if (prevQ < Q.far - 0.025 && q >= Q.far - 0.025) audio.cue('reveal');
      if (prevQ < Q.hold + 0.04 && q >= Q.hold + 0.04) audio.cue('whoosh');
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
    const fo = Math.max(flashA, groundDark * 0.9);
    flash.style.opacity = fo.toFixed(3);
    flash.style.background = groundDark > flashA ? 'rgb(18,11,6)' : `rgb(${flashCol})`;

    // continuous sound beds
    const speed = dt > 0 ? Math.abs(cy - prevY) / dt : 0;
    audio.epi({ under: inRock ? 1 : 0, speed: inRock ? speed : 0, void: q > Q.desc ? voidAmt * (q < Q.climb ? 1 : 0.3) : 0, rise: q > Q.hold && q < Q.climb ? sm(Q.hold, Q.climb - 0.03, q) : 0, cliff: sm(Q.climb - 0.06, Q.climb, q), active: true });

    prevQ = q; prevY = cy;
    return { active: true, below, text: cs.text && q > Q.seq, cine: q > 0.004 && !(cs.text && q > Q.seq) };
  }

  return { prepare, update, get ready() { return !!D; }, get cast() { return cast; } };
}
