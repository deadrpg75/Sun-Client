import * as THREE from "three";
import { RoundedBoxGeometry } from "three/examples/jsm/geometries/RoundedBoxGeometry.js";
import { TextGeometry } from "three/examples/jsm/geometries/TextGeometry.js";
import { RoomEnvironment } from "three/examples/jsm/environments/RoomEnvironment.js";
import { Font } from "three/examples/jsm/loaders/FontLoader.js";
import letters from "./letters.json";

/** Panels on the spiral, in order. */
export const PANELS = [
  { img: "/shots/launcher.webp", title: "The launcher", about: "One Mac app. Three versions. Press Play." },
  { img: "/shots/lobby.webp", title: "The lobby", about: "Your player, your party, and falling blossoms." },
  { img: "/shots/hud.webp", title: "Your HUD", about: "Keys, potions, armor and the score, where you want them." },
  { img: "/shots/mods.webp", title: "Solar Mods", about: "Right Shift opens everything." },
  { img: "/shots/editor.webp", title: "HUD editor", about: "Drag, snap, resize. Done." },
  { img: "/shots/options.webp", title: "Every detail", about: "Scale, opacity and colours for each mod." },
  { img: "/shots/skybeat.webp", title: "Skybeat", about: "The song you're playing paints the sky." },
  { img: "capes", title: "Free capes", about: "Dawn, Dusk, Horizon, Blossom and Solstice." },
  { img: "fps", title: "Native speed", about: "594 to 1,611 FPS in a crowd test on an M4." },
];
export const SCREENS = ["/shots/hud.webp", "/shots/launcher.webp", "/shots/lobby.webp", "/shots/mods.webp"];

export const clamp = (x: number, a = 0, b = 1) => Math.min(b, Math.max(a, x));
export const ramp = (x: number, a: number, b: number) => { const t = clamp((x - a) / (b - a)); return t * t * (3 - 2 * t); };
const mix = THREE.MathUtils.lerp;

/** Story beats, as fractions of the scroll track. */
export const BEAT = { dive: 0.05, fog: 0.155, parts: 0.19, build: 0.3, built: 0.42, zoom: 0.52, inside: 0.6, end: 0.98 };

// top, middle, low, horizon
const SKIES = [
  ["#0c1630", "#3d3370", "#c25f6b", "#ffa868"],
  ["#2a4c8f", "#7f7fc0", "#f0907e", "#ffbd86"],
  ["#6f9fe0", "#a8b8ea", "#ffb3a0", "#ffd0a0"],
  ["#3a4a98", "#a271b0", "#f57f72", "#ffb070"],
  ["#0c1630", "#37306b", "#a04a72", "#ff8a62"],
].map((s) => s.map((c) => new THREE.Color(c).convertLinearToSRGB()));

const rnd = (() => { let s = 7; return () => ((s = (s * 16807) % 2147483647) - 1) / 2147483646; })();

function hash(x: number, y: number) { const s = Math.sin(x * 127.1 + y * 311.7) * 43758.5453; return s - Math.floor(s); }
function noise(x: number, y: number) {
  const i = Math.floor(x), j = Math.floor(y), u = x - i, v = y - j, a = u * u * (3 - 2 * u), b = v * v * (3 - 2 * v);
  return mix(mix(hash(i, j), hash(i + 1, j), a), mix(hash(i, j + 1), hash(i + 1, j + 1), a), b);
}
const fbm = (x: number, y: number) => noise(x, y) * 0.55 + noise(x * 2.1, y * 2.1) * 0.3 + noise(x * 4.3, y * 4.3) * 0.15;

function canvasTex(w: number, h: number, draw: (g: CanvasRenderingContext2D) => void) {
  const c = document.createElement("canvas"); c.width = w; c.height = h; draw(c.getContext("2d")!);
  const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace; t.anisotropy = 8; return t;
}
function sunMark(g: CanvasRenderingContext2D, x: number, y: number, r: number) {
  const gr = g.createLinearGradient(0, y - r, 0, y); gr.addColorStop(0, "#ffd27a"); gr.addColorStop(1, "#ff7a5a");
  g.fillStyle = gr; g.beginPath(); g.arc(x, y, r, Math.PI, 0); g.fill();
  g.fillStyle = "#fff"; g.fillRect(x - r * 1.5, y, r * 3, r * 0.09);
  g.fillStyle = "#ff9e6b"; g.fillRect(x - r * 0.9, y + r * 0.3, r * 1.8, r * 0.1); g.fillRect(x - r * 0.45, y + r * 0.56, r * 0.9, r * 0.1);
}
function capesArt() {
  const capes = [["#ffd27a", "#ff7a5a", 1], ["#2a2f6e", "#8a3fa6", 2], ["#6fa8e8", "#ffb48a", 3], ["#ffc0d8", "#e86a9a", 4], ["#1a1410", "#c8963e", 5]] as const;
  return canvasTex(1600, 900, (g) => {
    const bg = g.createLinearGradient(0, 0, 0, 900); bg.addColorStop(0, "#141d3d"); bg.addColorStop(1, "#6b3a63"); g.fillStyle = bg; g.fillRect(0, 0, 1600, 900);
    capes.forEach(([a, b, e], i) => {
      const w = 230, h = 368, u = 23, x = 115 + i * 285, y = 200 + (i % 2) * 60;
      const gr = g.createLinearGradient(0, y, 0, y + h); gr.addColorStop(0, a); gr.addColorStop(1, b); g.fillStyle = gr; g.fillRect(x, y, w, h);
      const px = (cx: number, cy: number, cw = 1, ch = 1) => g.fillRect(x + cx * u, y + cy * u, cw * u, ch * u);
      g.fillStyle = e === 2 || e === 5 ? "#ffd27a" : "#ffffffe6";
      if (e === 1) { px(3, 5, 4); px(2, 6, 6); px(2, 8, 6); px(4, 3); px(1, 5); px(8, 5); }
      if (e === 2) { px(3, 4, 3); px(2, 5, 2, 4); px(3, 9, 3); px(7, 11); }
      if (e === 3) { px(3, 8, 4); px(2, 9, 6); px(0, 10, 10); }
      if (e === 4) [[1, 2], [6, 4], [3, 7], [8, 9], [1, 11], [5, 13]].forEach(([p, q]) => { px(p, q, 2); px(p, q + 1); });
      if (e === 5) { px(3, 3, 4); px(2, 4, 1, 4); px(7, 4, 1, 4); px(3, 8, 4); px(4, 5, 2, 2); px(0, 13, 10); }
      g.fillStyle = "#0003"; g.fillRect(x, y, u * 0.4, h);
    });
  });
}
function fpsArt() {
  return canvasTex(1600, 900, (g) => {
    const bg = g.createLinearGradient(0, 0, 1600, 900); bg.addColorStop(0, "#0c1630"); bg.addColorStop(1, "#8c4366"); g.fillStyle = bg; g.fillRect(0, 0, 1600, 900);
    g.font = "600 250px " + getComputedStyle(document.documentElement).getPropertyValue("--ff-sora"); g.fillStyle = "#ffd27a"; g.fillText("1,611", 150, 400);
    g.font = "500 48px " + getComputedStyle(document.documentElement).getPropertyValue("--ff-inter"); g.fillStyle = "#fff"; g.fillText("FPS, native on Apple Silicon", 160, 490);
    g.fillStyle = "#ffffff30"; g.fillRect(160, 600, 1280, 44); g.fillRect(160, 690, 1280, 44);
    const gr = g.createLinearGradient(160, 0, 1440, 0); gr.addColorStop(0, "#ff7a5a"); gr.addColorStop(1, "#ffd27a"); g.fillStyle = gr; g.fillRect(160, 690, 1280, 44);
    g.fillStyle = "#b9bddb"; g.fillRect(160, 600, (1280 * 594) / 1611, 44);
  });
}

const FRESNEL = {
  vertexShader: `varying vec3 vN; varying vec3 vV; varying vec3 vP;
  void main(){ vec4 w=modelMatrix*vec4(position,1.); vP=w.xyz; vN=normalize(mat3(modelMatrix)*normal); vV=normalize(cameraPosition-w.xyz); gl_Position=projectionMatrix*viewMatrix*w; }`,
  fragmentShader: `varying vec3 vN; varying vec3 vV; varying vec3 vP; uniform float uO;
  void main(){ vec3 n=normalize(vN); float f=pow(1.-abs(dot(n,vV)),1.6);
   float s=pow(max(dot(reflect(-normalize(vec3(.5,.8,.6)),n),vV),0.),24.);
   vec3 irid=.5+.5*cos(6.283*(f*1.1+vP.y*.06+vec3(.0,.12,.3)));
   vec3 c=mix(vec3(1.,.78,.5),vec3(1.,.95,.9),f)+irid*vec3(.22,.12,.2)*f+s*1.6;
   gl_FragColor=vec4(c,uO*clamp(.2+f*.8+s,0.,1.)); }`,
};

export class World {
  renderer: THREE.WebGLRenderer;
  scene = new THREE.Scene();
  cam = new THREE.PerspectiveCamera(42, 1, 0.1, 260);
  private sky: THREE.ShaderMaterial;
  private clouds: THREE.InstancedMesh;
  private puffs = new THREE.Group();
  private mac = new THREE.Group();
  private lid = new THREE.Group();
  private parts: { o: THREE.Object3D; out: THREE.Vector3; rot: THREE.Vector3; home: THREE.Vector3; at: number }[] = [];
  private screen: THREE.ShaderMaterial;
  private spiral = new THREE.Group();
  private tower = new THREE.Group();
  private glass: THREE.ShaderMaterial;
  private panels: { g: THREE.Group; m: THREE.ShaderMaterial; hover: number; mesh: THREE.Mesh; loaded: boolean; src: string }[] = [];
  private petals: THREE.InstancedMesh;
  private petalData: number[][] = [];
  private load = new THREE.TextureLoader();
  private screenTex: THREE.Texture[] = [];
  private screenIdx = 0; private screenMix = 1;
  private p = 0; private vel = 0; private mouse = new THREE.Vector2(); private mo = new THREE.Vector2();
  private ray = new THREE.Raycaster(); private t = 0;
  private small: boolean; private disposed = false;
  onPanel: (i: number) => void = () => {};
  private lastPanel = -2;

  constructor(canvas: HTMLCanvasElement) {
    this.small = innerWidth < 760;
    this.renderer = new THREE.WebGLRenderer({ canvas, antialias: true, powerPreference: "high-performance" });
    this.renderer.setPixelRatio(Math.min(devicePixelRatio, this.small ? 1.5 : 1.75));
    this.renderer.toneMapping = THREE.ACESFilmicToneMapping;
    this.renderer.toneMappingExposure = 1.05;
    const pm = new THREE.PMREMGenerator(this.renderer);
    this.scene.environment = pm.fromScene(new RoomEnvironment(), 0.04).texture; pm.dispose();
    this.scene.environmentIntensity = 0.5;
    this.scene.fog = new THREE.Fog("#ffc098", 30, 115);

    // sky: painted straight to the screen behind everything
    this.sky = new THREE.ShaderMaterial({
      depthTest: false, depthWrite: false, toneMapped: false,
      uniforms: { a: { value: new THREE.Color() }, b: { value: new THREE.Color() }, c: { value: new THREE.Color() }, d: { value: new THREE.Color() }, hz: { value: 0.4 }, sun: { value: new THREE.Vector3(0.5, 0.4, 1) }, asp: { value: 1 }, stars: { value: 0 }, t: { value: 0 } },
      vertexShader: "varying vec2 u; void main(){u=uv; gl_Position=vec4(position.xy,1.,1.);}",
      fragmentShader: `varying vec2 u; uniform vec3 a,b,c,d,sun; uniform float hz,asp,stars,t;
      float h(vec2 p){return fract(sin(dot(p,vec2(12.9,78.2)))*43758.5);}
      void main(){ float y=(u.y-hz)/(1.-hz);
       vec3 k=mix(d,c,smoothstep(0.,.22,y)); k=mix(k,b,smoothstep(.14,.52,y)); k=mix(k,a,smoothstep(.42,1.05,y));
       vec2 q=(u-sun.xy)*vec2(asp,1.); float r=length(q);
       k=mix(mix(c,vec3(.36,.2,.42),.6),k,smoothstep(-.3,.0,y)); k+=vec3(1.,.55,.25)*exp(-r*4.2)*.55*sun.z; k+=vec3(1.,.4,.45)*exp(-abs(q.y)*9.-abs(q.x)*1.1)*.28*sun.z;
       float disc=smoothstep(.168,.164,r)*smoothstep(-.004,.004,u.y-hz); vec3 sc=mix(vec3(1.,.5,.34),vec3(1.,.88,.55),clamp(q.y/.16*.5+.5,0.,1.));
       k=mix(k,sc,disc*sun.z);
       vec2 g=floor(u*vec2(asp,1.)*260.); float s=step(.9965,h(g))*smoothstep(.25,.8,y); k+=s*stars*(.5+.5*sin(t*2.+h(g+3.)*40.));
       k+=(h(u*913.+t)-.5)*.012; gl_FragColor=vec4(k,1.); }`,
    });
    const q = new THREE.Mesh(new THREE.PlaneGeometry(2, 2), this.sky); q.frustumCulled = false; q.renderOrder = -10; this.scene.add(q);

    const key = new THREE.DirectionalLight("#ffc08a", 1.75); key.position.set(-7, 6, -3);
    const rim = new THREE.DirectionalLight("#ff6f86", 0.7); rim.position.set(8, 3, -8);
    this.scene.add(key, rim, new THREE.HemisphereLight("#8077d0", "#8a3d66", 0.5));

    // block clouds
    const W = this.small ? 60 : 108, D = this.small ? 60 : 84, S = 1.2;
    const cells: [number, number, number, number][] = [];
    for (let i = 0; i < W; i++) for (let j = 0; j < D; j++) {
      const n = fbm(i * 0.075 + 3, j * 0.1 + 9);
      const layers = Math.floor((n - 0.36) * 22);
      for (let l = 0; l < Math.min(layers, 8); l++) if (l === 0 || l >= Math.min(layers, 8) - 3) cells.push([(i - W / 2) * S, l, -j * S + 10, n]);
    }
    this.clouds = new THREE.InstancedMesh(new THREE.BoxGeometry(S, 0.6, S), new THREE.MeshLambertMaterial({ color: "#fff0e8", emissive: "#3a2050", emissiveIntensity: 0.25 }), cells.length);
    const M = new THREE.Matrix4(), col = new THREE.Color();
    cells.forEach(([x, l, z, n], k) => {
      M.makeTranslation(x, l * 0.6, z); this.clouds.setMatrixAt(k, M);
      col.set("#5c4388").lerp(new THREE.Color("#ffe0c8"), clamp(l / 7 + (n - 0.5) * 0.8 + (hash(x, z) - 0.5) * 0.08)); this.clouds.setColorAt(k, col);
    });
    this.scene.add(this.clouds);
    const puffGeo = new THREE.BoxGeometry(1, 1, 1), puffMat = new THREE.MeshLambertMaterial({ color: "#fff0e6", emissive: "#5a3358", emissiveIntensity: 0.2 });
    const pm2 = new THREE.InstancedMesh(puffGeo, puffMat, 9 * 46); let pk = 0;
    for (let c = 0; c < 9; c++) {
      const a = c / 9 * Math.PI * 2 + 0.3, R = 24 + rnd() * 12, cx = Math.cos(a) * R, cz = Math.sin(a) * R - 6, cy = -6 - c * 3.2 + 8;
      for (let k = 0; k < 46; k++) { const s = 0.45 + rnd() * 0.6; M.makeScale(s * 1.5, s * 0.7, s * 1.2).setPosition(cx + (rnd() + rnd() - 1) * 5.5, cy + rnd() * rnd() * 2.4, cz + (rnd() + rnd() - 1) * 2.6); pm2.setMatrixAt(pk++, M); }
    }
    this.puffs.add(pm2); this.scene.add(this.puffs);

    this.screen = this.makeScreen();
    this.buildMac();
    this.scene.add(this.mac);

    this.glass = new THREE.ShaderMaterial({ ...FRESNEL, uniforms: { uO: { value: 0.9 } }, transparent: true, depthWrite: false, side: THREE.DoubleSide, toneMapped: false });
    this.buildSpiral();
    this.spiral.add(this.tower); this.scene.add(this.spiral);

    // cherry petals
    const N = this.small ? 50 : 110;
    this.petals = new THREE.InstancedMesh(new THREE.PlaneGeometry(0.13, 0.1), new THREE.MeshBasicMaterial({ color: "#ffb3cf", side: THREE.DoubleSide, transparent: true, opacity: 0.85, fog: false }), N);
    for (let i = 0; i < N; i++) this.petalData.push([rnd(), rnd(), rnd(), 0.4 + rnd() * 0.8]);
    this.petals.frustumCulled = false; this.scene.add(this.petals);
    this.resize();
  }

  private tex(src: string, cb: (t: THREE.Texture) => void) {
    this.load.load(src, (t) => { if (this.disposed) return t.dispose(); t.colorSpace = THREE.SRGBColorSpace; t.anisotropy = 8; cb(t); });
  }
  private makeScreen() {
    const sky = canvasTex(1024, 640, (g) => {
      const l = g.createLinearGradient(0, 0, 0, 640); ["#6f9fe0", "#a8b8ea", "#ffb3a0", "#ffd0a0"].forEach((c, i) => l.addColorStop(i / 3, c));
      g.fillStyle = l; g.fillRect(0, 0, 1024, 640); sunMark(g, 512, 330, 74);
    });
    const blank = canvasTex(4, 4, (g) => { g.fillStyle = "#1f2550"; g.fillRect(0, 0, 4, 4); });
    const m = new THREE.ShaderMaterial({
      toneMapped: false,
      uniforms: { a: { value: blank }, b: { value: blank }, sky: { value: sky }, k: { value: 1 }, s: { value: 0 } },
      vertexShader: "varying vec2 u; void main(){u=uv; gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}",
      fragmentShader: `varying vec2 u; uniform sampler2D a,b,sky; uniform float k,s;
      vec3 sr(vec3 c){return pow(c,vec3(1./2.2));}
      void main(){ float e=sin(k*3.1416)*.03; vec2 q=u+vec2(0.,sin(u.x*18.+k*8.)*e);
       vec3 c=mix(sr(texture2D(a,q).rgb),sr(texture2D(b,q).rgb),smoothstep(0.,1.,k*1.6-u.x*.6)); c=mix(c,sr(texture2D(sky,u).rgb),s);
       vec2 d=abs(u-.5)*vec2(6.1,3.9)-vec2(6.1,3.9)*.5+.12; if(length(max(d,0.))>.12) discard; gl_FragColor=vec4(c,1.); }`,
    });
    SCREENS.forEach((s, i) => this.tex(s, (t) => { this.screenTex[i] = t; if (i === this.screenIdx) { m.uniforms.a.value = t; m.uniforms.b.value = t; } }));
    return m;
  }
  setScreen(i: number) {
    if (!this.screenTex[i] || i === this.screenIdx) return;
    this.screen.uniforms.a.value = this.screenTex[this.screenIdx] || this.screen.uniforms.a.value; this.screen.uniforms.b.value = this.screenTex[i]; this.screenIdx = i; this.screenMix = 0;
  }

  private buildMac() {
    const alu = new THREE.MeshStandardMaterial({ color: "#4b4754", metalness: 0.9, roughness: 0.34 });
    const dark = new THREE.MeshStandardMaterial({ color: "#14131b", metalness: 0.3, roughness: 0.55 });
    const board = new THREE.MeshStandardMaterial({ color: "#1c2434", metalness: 0.35, roughness: 0.5 });
    const copper = new THREE.MeshStandardMaterial({ color: "#d98a52", metalness: 1, roughness: 0.28 });
    const silver = new THREE.MeshStandardMaterial({ color: "#a8a3b4", metalness: 0.95, roughness: 0.3 });
    const rb = (w: number, h: number, d: number, m: THREE.Material, r = 0.08) => new THREE.Mesh(new RoundedBoxGeometry(w, h, d, 4, Math.min(r, h / 2 - 0.001)), m);
    const add = (o: THREE.Object3D, home: number[], out: number[], rot: number[], at: number) => { o.position.set(home[0], home[1], home[2]); this.mac.add(o); this.parts.push({ o, home: new THREE.Vector3(...home), out: new THREE.Vector3(...out), rot: new THREE.Vector3(...rot), at }); };
    const W = 6.4, D = 4.3;
    add(rb(W, 0.1, D, alu), [0, 0.035, 0], [0, -2.3, 0.5], [0.2, 0, -0.07], 0);
    for (let i = 0; i < 4; i++) add(rb(1.28, 0.07, 1.5, dark, 0.05), [-2.1 + i * 1.4, -0.02, 1.1], [-2.5 + i * 1.68, -1.85 + (i % 2) * 0.2, 1.35], [0.12, 0.1 * (i - 1.5), 0.05 * (i - 1.5)], 0.08 + i * 0.02);
    const logic = new THREE.Group(); logic.add(rb(3.5, 0.05, 1.25, board, 0.02));
    for (let i = 0; i < 46; i++) { const s = 0.06 + rnd() * 0.16, b = rb(s * 1.4, 0.05, s, rnd() > 0.8 ? silver : dark, 0.01); b.position.set((rnd() - 0.5) * 3.2, 0.045, (rnd() - 0.5) * 1.05); if (Math.abs(b.position.x) > 0.5) logic.add(b); }
    const pipe = rb(4.7, 0.05, 0.17, copper, 0.02); pipe.position.set(0, 0.07, -0.34); logic.add(pipe);
    add(logic, [0, 0, -0.95], [0, -0.75, -0.45], [0.16, 0.06, 0.02], 0.18);
    const chip = new THREE.Group(); chip.add(rb(0.84, 0.07, 0.84, silver, 0.03));
    const face = new THREE.Mesh(new THREE.PlaneGeometry(0.76, 0.76), new THREE.MeshBasicMaterial({ toneMapped: false, map: canvasTex(256, 256, (g) => { const l = g.createLinearGradient(0, 0, 0, 256); l.addColorStop(0, "#1f2550"); l.addColorStop(1, "#b04f60"); g.fillStyle = l; g.fillRect(0, 0, 256, 256); sunMark(g, 128, 138, 56); }) }));
    face.rotation.x = -Math.PI / 2; face.position.y = 0.04; chip.add(face);
    const halo = new THREE.Sprite(new THREE.SpriteMaterial({ color: "#ffb45f", transparent: true, blending: THREE.AdditiveBlending, depthWrite: false, opacity: 0.8, map: canvasTex(128, 128, (g) => { const r = g.createRadialGradient(64, 64, 0, 64, 64, 64); r.addColorStop(0, "#ffffffaa"); r.addColorStop(1, "#ffffff00"); g.fillStyle = r; g.fillRect(0, 0, 128, 128); }) }));
    halo.scale.setScalar(2.3); chip.add(halo); chip.name = "chip";
    add(chip, [0, 0.03, -0.75], [0, 0.0, 0.35], [0.55, 0.5, 0.1], 0.3);
    for (const s of [-1, 1]) {
      const fan = new THREE.Group(); fan.name = "fan";
      fan.add(new THREE.Mesh(new THREE.CylinderGeometry(0.6, 0.6, 0.06, 40), dark)); const ring = new THREE.Mesh(new THREE.TorusGeometry(0.6, 0.045, 10, 48), silver); ring.rotation.x = Math.PI / 2; fan.add(ring);
      for (let i = 0; i < 17; i++) { const b = rb(0.36, 0.03, 0.055, silver, 0.01); const a = i / 17 * Math.PI * 2; b.position.set(Math.cos(a) * 0.34, 0.05, Math.sin(a) * 0.34); b.rotation.y = -a + 0.5; fan.add(b); }
      const hub = new THREE.Mesh(new THREE.CylinderGeometry(0.15, 0.15, 0.1, 24), alu); hub.position.y = 0.04; fan.add(hub);
      add(fan, [s * 2.35, -0.02, -1.15], [s * 3.5, -0.95, 0.15], [0.35, 0, s * -0.35], 0.24);
    }
    const deck = new THREE.Group(); deck.add(rb(W, 0.09, D, alu)); const well = rb(5.5, 0.02, 1.95, dark, 0.009); well.position.set(0, 0.045, -0.72); deck.add(well);
    const pad = rb(2.3, 0.02, 1.35, new THREE.MeshStandardMaterial({ color: "#5c5866", metalness: 0.7, roughness: 0.25 }), 0.009); pad.position.set(0, 0.047, 1.28); deck.add(pad);
    add(deck, [0, 0.1, 0], [0, 1.1, -0.15], [0.1, 0, 0.03], 0.5);
    const keys = new THREE.InstancedMesh(new RoundedBoxGeometry(0.33, 0.06, 0.27, 2, 0.025), new THREE.MeshStandardMaterial({ roughness: 0.6, metalness: 0.1 }), 14 * 6);
    const M = new THREE.Matrix4(); let k = 0; const lit = new Set(["1,2", "2,1", "2,2", "2,3"]);
    for (let r = 0; r < 6; r++) for (let c = 0; c < 14; c++) { M.makeTranslation(-2.54 + c * 0.391, 0, -0.78 + r * 0.315); keys.setMatrixAt(k, M); keys.setColorAt(k++, new THREE.Color(lit.has(`${r - 1},${c}`) ? "#ff9e4d" : "#1d1b26")); }
    add(keys, [0, 0.163, -0.72], [0, 0.45, 0.25], [0.18, 0, -0.04], 0.42);
    for (let i = 0; i < 10; i++) { const sc = new THREE.Mesh(new THREE.CylinderGeometry(0.05, 0.035, 0.12, 10), silver); const s = i % 2 ? 1 : -1; add(sc, [s * (2.9 - (i >> 1) * 0.1), 0.06, -1.9 + (i >> 1) * 0.95], [s * (3.6 + rnd()), -2.5 + rnd() * 3.2, (rnd() - 0.5) * 3], [rnd() * 3, 0, rnd() * 3], 0.02); }
    const back = rb(W, 4.1, 0.1, alu, 0.1); back.position.y = 2.05; const bez = rb(6.28, 3.98, 0.05, dark, 0.09); bez.position.set(0, 2.05, 0.05);
    const scr = new THREE.Mesh(new THREE.PlaneGeometry(6.1, 3.9, 1, 1), this.screen); scr.position.set(0, 2.05, 0.085); scr.scale.set(0.985, 0.97, 1);
    const inner = new THREE.Group(); inner.add(back, bez, scr); this.lid.add(inner); inner.rotation.x = -0.16;
    add(this.lid, [0, 0.12, -2.1], [0, 1.5, -1.5], [0.08, 0, -0.05], 0.66);
  }

  private buildSpiral() {
    const geo = new THREE.PlaneGeometry(4.6, 2.6, 40, 24);
    const vs = `varying vec2 u; varying vec3 vN; varying vec3 vV; uniform float vel,t,id;
     void main(){ u=uv; vec3 p=position; float bend=.115; p.z-=p.x*p.x*bend; p.z+=sin(p.x*1.1+t*.9+id)*.06+sin(p.y*2.2-t*1.3+id)*.04; p.z+=sin(uv.y*3.14)*vel*.9; p.y+=sin(uv.x*3.14)*vel*.7;
     vec4 w=modelMatrix*vec4(p,1.); vN=normalize(mat3(modelMatrix)*normalize(vec3(p.x*bend*2.,0.,1.))); vV=normalize(cameraPosition-w.xyz); gl_Position=projectionMatrix*viewMatrix*w; }`;
    const fs = `varying vec2 u; varying vec3 vN; varying vec3 vV; uniform sampler2D map; uniform float vel,t,hov,ok,id; uniform vec2 m;
     float box(vec2 p,vec2 b,float r){vec2 d=abs(p)-b+r; return length(max(d,0.))+min(max(d.x,d.y),0.)-r;}
     vec3 sr(vec3 c){return pow(c,vec3(1./2.2));}
     void main(){ vec2 s=vec2(4.6,2.6); vec2 p=(u-.5)*s; float o=box(p,s*.5-.02,.24), i=box(p,s*.5-.13,.16); if(o>0.) discard;
      vec2 q=(u-.5)*s/(s-.26)+.5; vec2 dm=(q-m)*vec2(1.77,1.); float rd=length(dm); float rip=sin(rd*26.-t*7.)*exp(-rd*5.)*hov*.018; q+=normalize(dm+.0001)*rip;
      float ca=.0025+abs(vel)*.03+abs(rip)*.5+smoothstep(.3,.75,length(u-.5))*.004;
      vec3 img=vec3(sr(texture2D(map,q+vec2(ca,0.)).rgb).r,sr(texture2D(map,q).rgb).g,sr(texture2D(map,q-vec2(ca,0.)).rgb).b);
      float f=pow(1.-abs(dot(normalize(vN),vV)),2.); vec3 irid=.5+.5*cos(6.283*(u.x*.5+u.y*.35+t*.05+f+vec3(0.,.15,.35)));
      vec3 back=mix(vec3(.34,.2,.36),vec3(1.,.66,.5),.25+.35*irid.x);
      vec3 col=gl_FrontFacing?mix(vec3(.2,.16,.3),img,ok):back; col+=irid*(.04+f*.3); 
      float edge=smoothstep(-.09,-.005,i); vec3 rim=mix(vec3(1.,.8,.62),vec3(1.,.97,.95),smoothstep(-.02,.1,i))+irid*.18;
      col=mix(col,rim,edge*.88); float a=mix(gl_FrontFacing?1.:.82,.88,edge); a*=smoothstep(0.,-.015,o); gl_FragColor=vec4(col,a); }`;
    PANELS.forEach((d, i) => {
      const m = new THREE.ShaderMaterial({ vertexShader: vs, fragmentShader: fs, transparent: true, side: THREE.DoubleSide, toneMapped: false, uniforms: { map: { value: null }, vel: { value: 0 }, t: { value: 0 }, hov: { value: 0 }, ok: { value: 0 }, id: { value: i * 1.7 }, m: { value: new THREE.Vector2(0.5, 0.5) } } });
      const mesh = new THREE.Mesh(geo, m), g = new THREE.Group(); mesh.position.z = 4.3; g.add(mesh); g.position.y = -i * 2.5; g.rotation.y = i * 1.5; this.spiral.add(g);
      this.panels.push({ g, m, hover: 0, mesh, loaded: false, src: d.img });
    });
    const font = new Font(letters as unknown as ConstructorParameters<typeof Font>[0]), word = "SUNCLIENT", geos = new Map<string, THREE.BufferGeometry>();
    for (let k = 0; k < 14; k++) {
      const ch = word[k % word.length];
      if (!geos.has(ch)) { const t = new TextGeometry(ch, { font, size: 1.5, depth: 0.5, curveSegments: 8, bevelEnabled: true, bevelSize: 0.06, bevelThickness: 0.08, bevelSegments: 4 }); t.center(); geos.set(ch, t); }
      const m = new THREE.Mesh(geos.get(ch)!, this.glass); m.position.y = 1.5 - k * 1.95; m.rotation.y = k * 0.16; this.tower.add(m);
    }
  }
  private want(i: number) {
    const p = this.panels[i]; if (!p || p.loaded) return; p.loaded = true;
    const set = (t: THREE.Texture) => { p.m.uniforms.map.value = t; p.m.userData.fade = true; };
    if (p.src === "capes") set(capesArt()); else if (p.src === "fps") set(fpsArt()); else this.tex(p.src, set);
  }

  resize = () => {
    const c = this.renderer.domElement, w = c.parentElement!.clientWidth, h = c.parentElement!.clientHeight;
    this.small = w < 760; this.renderer.setSize(w, h, false); this.cam.aspect = w / h;
    this.cam.fov = w / h < 0.8 ? 58 : w / h < 1.2 ? 50 : 42; this.cam.updateProjectionMatrix(); this.sky.uniforms.asp.value = w / h;
  };
  pointer(x: number, y: number) { this.mouse.set(x, y); }

  /** Index of the panel facing you, as a fraction, for a scroll position. */
  static panelAt(p: number) { return mix(-1.1, PANELS.length - 1, clamp((p - BEAT.inside) / (BEAT.end - BEAT.inside))); }

  frame(target: number, dt: number) {
    const old = this.p; this.p += (target - this.p) * (1 - Math.exp(-dt * 9)); const p = this.p; this.t += dt;
    this.vel += (clamp((p - old) / Math.max(dt, 0.004) * 5, -1, 1) - this.vel) * Math.min(1, dt * 7);
    this.mo.lerp(this.mouse, 1 - Math.exp(-dt * 4));
    const U = this.sky.uniforms, { dive, fog, parts, build, built, zoom, inside } = BEAT;

    // which sky
    const stops: [number, number][] = [[0, 0], [fog, 1], [built, 1.4], [inside, 2], [0.74, 2.6], [0.86, 3.4], [1, 4]];
    let s = 4; for (let i = 0; i < stops.length - 1; i++) if (p >= stops[i][0] && p <= stops[i + 1][0]) { s = mix(stops[i][1], stops[i + 1][1], (p - stops[i][0]) / (stops[i + 1][0] - stops[i][0])); break; }
    const si = Math.min(3, Math.floor(s)), sk = s - si;
    (["a", "b", "c", "d"] as const).forEach((n, i) => U[n].value.copy(SKIES[si][i]).lerp(SKIES[si + 1][i], sk));
    U.t.value = this.t; U.stars.value = Math.max(1 - ramp(p, 0, fog), ramp(p, 0.84, 0.98)) * 0.8;
    (this.scene.fog as THREE.Fog).color.copy(U.d.value).lerp(U.c.value, 0.55).convertSRGBToLinear();

    const A = p < fog + 0.012, B = !A && p < inside, C = p >= inside;
    this.mac.visible = B; this.spiral.visible = C; this.puffs.visible = C; this.clouds.visible = true; this.petals.visible = p < dive + 0.06 || C;

    if (A) {
      const d = ramp(p, dive, fog), k = p / fog;
      this.cam.position.set(this.mo.x * 0.6, mix(7.2, 3.1, d) + this.mo.y * 0.25, mix(16, -18, d * d));
      this.cam.lookAt(this.mo.x * 1.2, mix(7.4, 2.2, d) , -60);
      this.clouds.position.set(Math.sin(this.t * 0.05) * 1.5, -1.2, ((this.t * 0.25) % 1.2) + 0);
      U.hz.value = 0.42; U.sun.value.set(0.5 - this.mo.x * 0.01, mix(0.345, 0.4, k), 1);
    } else if (B) {
      const e = ramp(p, parts, built), z = ramp(p, zoom, inside - 0.004), open = ramp(p, built - 0.03, built + 0.03);
      const spin = mix(-0.62, 0, ramp(p, parts, built)) + (1 - e) * Math.sin(this.t * 0.4) * 0.05;
      const wide = this.cam.aspect > 1.2, fit = wide ? 1 : Math.max(1, 0.6 / this.cam.aspect);
      this.mac.rotation.set(mix(0.16, 0.0, e), spin + this.mo.x * 0.12 * (1 - z), 0);
      this.mac.scale.setScalar(mix(0.97, 1, e)); this.mac.position.y = mix(-0.5, -1.8, e) + Math.sin(this.t * 0.9) * 0.07 * (1 - z) + (this.small ? 0.3 : 0);
      const bld = clamp((p - build) / (built - build));
      for (const q of this.parts) {
        const x = ramp(bld, q.at * 0.6, q.at * 0.6 + 0.4), far = 1 + (1 - ramp(p, fog, parts + 0.05)) * 0.6;
        q.o.position.copy(q.out).multiplyScalar(far).lerp(q.home, x);
        if (q.o !== this.lid) q.o.rotation.set(q.rot.x * (1 - x), q.rot.y * (1 - x), q.rot.z * (1 - x));
        else q.o.rotation.set(mix(q.rot.x, 0, x), 0, q.rot.z * (1 - x));
        if (q.o.name === "fan") q.o.rotation.y = this.t * 4 * (1 - x);
        if (q.o.name === "chip") { (q.o.children[2] as THREE.Sprite).scale.setScalar(0.01 + (2.2 + Math.sin(this.t * 2) * 0.25) * (1 - e)); }
        q.o.position.y += Math.sin(this.t * 0.8 + q.at * 20) * 0.04 * (1 - x);
      }
      // ends with the camera square on the screen
      const c = this.mac.position, sy = c.y + 0.12 + 2.05 * Math.cos(0.16), sz = -2.1 - 2.05 * Math.sin(0.16);
      const base = new THREE.Vector3(0, mix(0.6, 0.9, e) + open * 0.1, mix(17.2, 11.8, e) * fit);
      const inP = new THREE.Vector3(0, sy + Math.sin(0.16) * 1.2, sz + 1.2);
      const ez = z * z * (3 - 2 * z);
      this.cam.position.lerpVectors(base, inP, ez); this.cam.position.x += this.mo.x * 0.25 * (1 - z);
      this.cam.lookAt(0, mix(mix(0.1, 0.35, e), sy, ez), mix(0, sz, ez));
      this.clouds.position.set(0, -11.5, 10 + Math.sin(this.t * 0.06) * 2);
      U.hz.value = 0.22; U.sun.value.set(0.72, 0.3, (1 - z) * 0.45);
      this.screenMix = Math.min(1, this.screenMix + dt * 1.6); this.screen.uniforms.k.value = this.screenMix; this.screen.uniforms.s.value = ramp(p, zoom + 0.015, zoom + 0.05);
    }
    if (C) {
      const f = World.panelAt(p), wide = this.cam.aspect > 1.2;
      const x = wide ? 1.75 : 0;
      this.cam.position.set(this.mo.x * 0.5, this.mo.y * 0.3, wide ? 12.2 : clamp(11.4 * 1.0 / this.cam.aspect * 0.72, 12, 17)); this.cam.lookAt(0, 0, 0);
      const snap = Math.round(f) + Math.sign(f - Math.round(f)) * Math.pow(Math.abs(f - Math.round(f)) * 2, 1.7) / 2;
      this.spiral.position.set(-x, 0, 0);
      this.panels.forEach((q, i) => {
        const a = (i - snap) * 1.5; q.g.rotation.y = a * 0.98 + (wide ? 0.18 : 0); q.g.position.y = (snap - i) * 2.55 + (wide ? 0 : 0.2);
        q.g.visible = Math.abs(i - snap) < 3.4; if (Math.abs(i - snap) < 3.5) this.want(i);
        q.m.uniforms.vel.value = this.vel; q.m.uniforms.t.value = this.t;
        if (q.m.userData.fade) q.m.uniforms.ok.value = Math.min(1, q.m.uniforms.ok.value + dt * 2);
        q.hover += ((q.m.userData.over ? 1 : 0) - q.hover) * Math.min(1, dt * 6); q.m.uniforms.hov.value = q.hover; q.m.userData.over = false;
      });
      this.ray.setFromCamera(this.mouse, this.cam);
      const hit = this.ray.intersectObjects(this.panels.filter((q) => q.g.visible).map((q) => q.mesh))[0];
      if (hit?.uv) { const q = this.panels.find((o) => o.mesh === hit.object)!; q.m.userData.over = true; q.m.uniforms.m.value.lerp(hit.uv, 0.25); }
      this.tower.position.y = snap * 1.75 + 2; this.tower.rotation.y = -snap * 0.8 + this.t * 0.08;
      this.puffs.position.y = snap * 1.5 - 4; this.puffs.rotation.y = snap * 0.06;
      this.clouds.position.set(0, -13 + ramp(p, 0.9, 1) * 3, 2);
      U.hz.value = 0.14; U.sun.value.set(0.8, mix(0.6, 0.16, ramp(p, inside, 1)), 0.85);
      const pi = f < -0.45 ? -1 : Math.round(f); if (pi !== this.lastPanel) { this.lastPanel = pi; this.onPanel(pi); }
    } else if (this.lastPanel !== -2) { this.lastPanel = -2; this.onPanel(-1); }

    if (this.petals.visible) {
      const M = new THREE.Matrix4(), E = new THREE.Euler(), Q = new THREE.Quaternion(), P = new THREE.Vector3(), S = new THREE.Vector3(1, 1, 1);
      this.petalData.forEach(([a, b, c, v], i) => {
        const y = 7 - ((b * 14 + this.t * v * 0.7) % 14); P.set((a - 0.5) * 20 + Math.sin(this.t * v + i) * 0.8, y, -3 - c * 10).applyMatrix4(this.cam.matrixWorld);
        E.set(this.t * v + i, this.t * 0.7 * v, i); M.compose(P, Q.setFromEuler(E), S); this.petals.setMatrixAt(i, M);
      });
      this.petals.instanceMatrix.needsUpdate = true;
    }
    this.renderer.render(this.scene, this.cam);
  }
  dispose() {
    this.disposed = true;
    this.scene.traverse((o) => { const m = o as THREE.Mesh; m.geometry?.dispose?.(); const mt = m.material as THREE.Material | undefined; mt?.dispose?.(); });
    this.screenTex.forEach((t) => t?.dispose()); this.scene.environment?.dispose(); this.renderer.dispose();
  }
}
