// Petals and leaves that rustle past the lens when the camera brushes through a cherry canopy.
import * as THREE from 'three';
import { tiledMaterial, TILES } from './foliage.js?v=9053ec3';

export function createLeafFX(scene, atlas) {
  const N = 320;
  const mesh = new THREE.InstancedMesh(
    new THREE.PlaneGeometry(1, 1),
    tiledMaterial(atlas, {}, THREE.MeshBasicMaterial),
    N,
  );
  // petals mostly, some whole blossoms and leaves (atlas singles: petal, blossom, leaf, petal)
  const kinds = Array.from({ length: N }, (_, i) => [0, 0, 3, 3, 1, 2][i % 6]);
  const tiles = new Float32Array(N * 4);
  kinds.forEach((k, i) => tiles.set(atlas.rect(TILES.singles[k]), i * 4));
  mesh.geometry.setAttribute('aTile', new THREE.InstancedBufferAttribute(tiles, 4));
  mesh.frustumCulled = false; mesh.renderOrder = 2;
  const tint = new THREE.Color();
  const P = Array.from({ length: N }, () => ({ life: 0, max: 1, pos: new THREE.Vector3(), vel: new THREE.Vector3(), rot: new THREE.Euler(), spin: new THREE.Vector3(), size: 0.1, ph: 0 }));
  const dummy = new THREE.Object3D(), fwd = new THREE.Vector3(), right = new THREE.Vector3(), up = new THREE.Vector3(), last = new THREE.Vector3();
  let acc = 0, next = 0, first = true;
  for (let i = 0; i < N; i++) { mesh.setColorAt(i, tint.setScalar(0.72 + Math.random() * 0.14)); dummy.scale.setScalar(0); dummy.updateMatrix(); mesh.setMatrixAt(i, dummy.matrix); }
  scene.add(mesh);

  function spawn(cam, speed) {
    const q = P[next]; next = (next + 1) % N;
    cam.getWorldDirection(fwd); right.crossVectors(fwd, cam.up).normalize(); up.crossVectors(right, fwd);
    const ahead = 0.35 + Math.random() * (1.5 + speed * 0.12);
    q.pos.copy(cam.position).addScaledVector(fwd, ahead)
      .addScaledVector(right, (Math.random() - 0.5) * 2.4 * ahead)
      .addScaledVector(up, (Math.random() - 0.5) * 1.6 * ahead);
    q.vel.set((Math.random() - 0.5) * 1.2, -0.3 - Math.random() * 0.5, (Math.random() - 0.5) * 1.2);
    q.rot.set(Math.random() * 6.3, Math.random() * 6.3, Math.random() * 6.3);
    q.spin.set((Math.random() - 0.5) * 8, (Math.random() - 0.5) * 8, (Math.random() - 0.5) * 6);
    const k = kinds[next === 0 ? N - 1 : next - 1]; q.size = (k === 1 ? 0.09 : k === 2 ? 0.12 : 0.05) * (0.8 + Math.random() * 0.6); q.max = q.life = 1.6 + Math.random() * 1.6; q.ph = Math.random() * 6.3;
  }

  function update(cam, dt, t, leafiness) {
    if (first) { last.copy(cam.position); first = false; }
    const speed = dt > 0 ? cam.position.distanceTo(last) / dt : 0;
    last.copy(cam.position);
    const rate = leafiness > 0.004 ? Math.min(260, leafiness * (500 + speed * 140)) : 0;
    acc += rate * dt;
    while (acc >= 1) { spawn(cam, speed); acc -= 1; }
    for (let i = 0; i < N; i++) {
      const q = P[i];
      if (q.life <= 0) { dummy.scale.setScalar(0); dummy.updateMatrix(); mesh.setMatrixAt(i, dummy.matrix); continue; }
      q.life -= dt;
      q.vel.y -= 0.35 * dt; q.vel.multiplyScalar(1 - 0.6 * dt);
      q.vel.x += Math.sin(t * 3.1 + q.ph) * 1.2 * dt; q.vel.z += Math.cos(t * 2.3 + q.ph) * 1.0 * dt;
      q.pos.addScaledVector(q.vel, dt);
      q.rot.x += q.spin.x * dt; q.rot.y += q.spin.y * dt; q.rot.z += q.spin.z * dt;
      const k = Math.min(1, q.life / 0.4, (q.max - q.life) / 0.12);
      dummy.position.copy(q.pos); dummy.rotation.copy(q.rot); dummy.scale.setScalar(q.size * k); dummy.updateMatrix();
      mesh.setMatrixAt(i, dummy.matrix);
    }
    mesh.instanceMatrix.needsUpdate = true;
  }
  return { mesh, update };
}
