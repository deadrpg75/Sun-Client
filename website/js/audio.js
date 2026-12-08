// Sound, all synthesised with Web Audio (no files): a slow ambient pad in D major that warms up as the sun
// rises, sparse plucked notes from the pentatonic scale with echoes, high-altitude wind above the clouds,
// and leaf rustle + swishes while the camera pushes through a crown. Browsers only allow audio after a
// click, tap or key, so it starts on the first one (unless the visitor turned it off before).

const midi = n => 440 * Math.pow(2, (n - 69) / 12);
// Dmaj9, Bm11, Gmaj9, A(add9): warm, open voicings
const CHORDS = [[50, 57, 61, 64, 66], [47, 54, 57, 62, 64], [43, 50, 54, 57, 59], [45, 52, 59, 61, 64]];
const SCALE = [62, 64, 66, 69, 71, 74, 76, 78, 81, 83];   // D major pentatonic, two octaves
const BEAT = 60 / 66;

export function createAudio() {
  let ctx = null, on = localStorage.getItem('sunclient.sound') !== 'off', started = false;
  let analyser, master, music, sunLP, wind, windLP, rustle, rustleBP, noise, delayIn, verbIn;
  let nextBeat = 0, beat = 0, timer = 0, p = 0, swishAcc = 0, crinkleT = 0;
  const listeners = new Set();

  function noiseBuffer(sec) {
    const b = ctx.createBuffer(2, ctx.sampleRate * sec, ctx.sampleRate);
    for (let c = 0; c < 2; c++) { const d = b.getChannelData(c); for (let i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1; }
    return b;
  }
  function impulse(sec) {
    const b = ctx.createBuffer(2, ctx.sampleRate * sec, ctx.sampleRate);
    for (let c = 0; c < 2; c++) { const d = b.getChannelData(c); for (let i = 0; i < d.length; i++) d[i] = (Math.random() * 2 - 1) * Math.pow(1 - i / d.length, 3.2); }
    return b;
  }

  function build() {
    ctx = new (window.AudioContext || window.webkitAudioContext)();
    master = ctx.createGain(); master.gain.value = 0;
    const comp = ctx.createDynamicsCompressor(); comp.threshold.value = -18; comp.ratio.value = 3;
    master.connect(comp).connect(ctx.destination);
    analyser = ctx.createAnalyser(); analyser.fftSize = 2048; comp.connect(analyser);

    const verb = ctx.createConvolver(); verb.buffer = impulse(4.5);
    verbIn = ctx.createGain(); verbIn.gain.value = 0.55; verbIn.connect(verb).connect(master);

    // the "sunrise" filter: dark and soft before dawn, opening up as the sun climbs
    sunLP = ctx.createBiquadFilter(); sunLP.type = 'lowpass'; sunLP.frequency.value = 700; sunLP.Q.value = 0.4;
    music = ctx.createGain(); music.gain.value = 0.8;
    music.connect(sunLP); sunLP.connect(master); sunLP.connect(verbIn);

    // echoes for the plucks
    delayIn = ctx.createGain(); delayIn.gain.value = 0.32;
    const dl = ctx.createDelay(2); dl.delayTime.value = BEAT * 0.75;
    const fb = ctx.createGain(); fb.gain.value = 0.34;
    const dlp = ctx.createBiquadFilter(); dlp.type = 'lowpass'; dlp.frequency.value = 2200;
    delayIn.connect(dl); dl.connect(dlp).connect(fb).connect(dl); dlp.connect(music); dlp.connect(verbIn);

    noise = noiseBuffer(3);
    // wind high above the clouds
    const wsrc = ctx.createBufferSource(); wsrc.buffer = noise; wsrc.loop = true;
    windLP = ctx.createBiquadFilter(); windLP.type = 'bandpass'; windLP.frequency.value = 500; windLP.Q.value = 0.6;
    wind = ctx.createGain(); wind.gain.value = 0;
    wsrc.connect(windLP).connect(wind).connect(master); wsrc.start();

    // leaves: bright crinkly noise whose level flickers like leaves brushing past
    const rsrc = ctx.createBufferSource(); rsrc.buffer = noise; rsrc.loop = true; rsrc.playbackRate.value = 0.9;
    const hp = ctx.createBiquadFilter(); hp.type = 'highpass'; hp.frequency.value = 1400;
    rustleBP = ctx.createBiquadFilter(); rustleBP.type = 'peaking'; rustleBP.frequency.value = 4200; rustleBP.gain.value = 6;
    rustle = ctx.createGain(); rustle.gain.value = 0;
    const rpan = ctx.createStereoPanner ? ctx.createStereoPanner() : null;
    rsrc.connect(hp).connect(rustleBP).connect(rustle);
    if (rpan) { rustle.connect(rpan).connect(master); rpan.connect(verbIn); } else rustle.connect(master);
    rsrc.start();

    // a soft low drone under everything
    const drone = ctx.createOscillator(); drone.type = 'sine'; drone.frequency.value = midi(38);
    const dg = ctx.createGain(); dg.gain.value = 0.05; drone.connect(dg).connect(music); drone.start();

    buildBeds();

    document.addEventListener('visibilitychange', () => { if (!ctx) return; document.hidden ? ctx.suspend() : on && ctx.resume(); });
  }

  // ---------------------------------------------------------------- the epilogue's sound beds and hits

  let roarG, roarBP, fallsG, fallsLP, rumble, sub, voidG, shimmerG, riseG, riseBP, riseOsc, cliffG, waterG, waterLP, seaG, duck = 1, lastEpi = 0, bubbleAcc = 0;
  function buildBeds() {
    // rocket engine: a broad, crackling roar
    const es = ctx.createBufferSource(); es.buffer = noise; es.loop = true; es.playbackRate.value = 0.6;
    roarBP = ctx.createBiquadFilter(); roarBP.type = 'lowpass'; roarBP.frequency.value = 900; roarBP.Q.value = 0.4;
    roarG = ctx.createGain(); roarG.gain.value = 0;
    const crackle = ctx.createGain(); crackle.gain.value = 0.8;
    const cl = ctx.createOscillator(); cl.type = 'square'; cl.frequency.value = 23; const clg = ctx.createGain(); clg.gain.value = 0.25; cl.connect(clg).connect(crackle.gain); cl.start();
    es.connect(roarBP).connect(crackle).connect(roarG); roarG.connect(master); es.start();
    // rumble of falling through rock
    const rs = ctx.createBufferSource(); rs.buffer = noise; rs.loop = true;
    const rl = ctx.createBiquadFilter(); rl.type = 'lowpass'; rl.frequency.value = 120; rl.Q.value = 0.9;
    rumble = ctx.createGain(); rumble.gain.value = 0; rs.connect(rl).connect(rumble).connect(master); rs.start();
    const so = ctx.createOscillator(); so.frequency.value = 36; sub = ctx.createGain(); sub.gain.value = 0;
    so.connect(sub).connect(master); so.start();
    // the void: a low, slowly beating drone and a cold shimmer above it
    voidG = ctx.createGain(); voidG.gain.value = 0;
    const vlp = ctx.createBiquadFilter(); vlp.type = 'lowpass'; vlp.frequency.value = 320; vlp.Q.value = 0.7;
    vlp.connect(voidG); voidG.connect(master); voidG.connect(verbIn);
    for (const [n, det] of [[26, -6], [26, 5], [33, 3], [38, -4]]) {
      const o = ctx.createOscillator(); o.type = 'sawtooth'; o.frequency.value = midi(n); o.detune.value = det;
      const g = ctx.createGain(); g.gain.value = 0.05; o.connect(g).connect(vlp); o.start();
    }
    shimmerG = ctx.createGain(); shimmerG.gain.value = 0; shimmerG.connect(verbIn); shimmerG.connect(master);
    for (const [n, rate] of [[81, 0.13], [88, 0.19], [93, 0.11]]) {
      const o = ctx.createOscillator(); o.frequency.value = midi(n);
      const g = ctx.createGain(); g.gain.value = 0.006;
      const lfo = ctx.createOscillator(); lfo.frequency.value = rate; const lg = ctx.createGain(); lg.gain.value = 0.006;
      lfo.connect(lg).connect(g.gain); o.connect(g).connect(shimmerG); o.start(); lfo.start();
    }
    // rising up the cliff: filtered air sweeping up with a climbing tone
    const ns = ctx.createBufferSource(); ns.buffer = noise; ns.loop = true;
    riseBP = ctx.createBiquadFilter(); riseBP.type = 'bandpass'; riseBP.Q.value = 1.1; riseBP.frequency.value = 300;
    riseG = ctx.createGain(); riseG.gain.value = 0; ns.connect(riseBP).connect(riseG); riseG.connect(master); riseG.connect(verbIn); ns.start();
    riseOsc = ctx.createOscillator(); riseOsc.type = 'triangle'; riseOsc.frequency.value = midi(50);
    const rog = ctx.createGain(); rog.gain.value = 0.18; riseOsc.connect(rog).connect(riseG); riseOsc.start();
    // evening breeze on the cliff
    const cs = ctx.createBufferSource(); cs.buffer = noise; cs.loop = true; cs.playbackRate.value = 0.7;
    const cbp = ctx.createBiquadFilter(); cbp.type = 'bandpass'; cbp.frequency.value = 420; cbp.Q.value = 0.5;
    cliffG = ctx.createGain(); cliffG.gain.value = 0; cs.connect(cbp).connect(cliffG).connect(master); cs.start();
    // under the sea: a deep, muffled wash with a slow swell in it
    const ws = ctx.createBufferSource(); ws.buffer = noise; ws.loop = true; ws.playbackRate.value = 0.5;
    waterLP = ctx.createBiquadFilter(); waterLP.type = 'lowpass'; waterLP.frequency.value = 380; waterLP.Q.value = 0.6;
    waterG = ctx.createGain(); waterG.gain.value = 0;
    const swell = ctx.createGain(); swell.gain.value = 0.7;
    const sl = ctx.createOscillator(); sl.frequency.value = 0.13; const slg = ctx.createGain(); slg.gain.value = 0.3; sl.connect(slg).connect(swell.gain); sl.start();
    ws.connect(waterLP).connect(swell).connect(waterG); waterG.connect(master); waterG.connect(verbIn);
    // on the surface: waves washing against the cliff, rising and falling
    const ss = ctx.createBufferSource(); ss.buffer = noise; ss.loop = true;
    const sbp = ctx.createBiquadFilter(); sbp.type = 'bandpass'; sbp.frequency.value = 700; sbp.Q.value = 0.4;
    const wash = ctx.createGain(); wash.gain.value = 0.55;
    const wl = ctx.createOscillator(); wl.frequency.value = 0.09; const wlg = ctx.createGain(); wlg.gain.value = 0.45; wl.connect(wlg).connect(wash.gain); wl.start();
    seaG = ctx.createGain(); seaG.gain.value = 0; ss.connect(sbp).connect(wash).connect(seaG).connect(master); ss.start();
    // the waterfall: a broad roar with a low thunder under it, muffled while under water
    const fs = ctx.createBufferSource(); fs.buffer = noise; fs.loop = true; fs.playbackRate.value = 0.85;
    const fhi = ctx.createBiquadFilter(); fhi.type = 'bandpass'; fhi.frequency.value = 900; fhi.Q.value = 0.35;
    const flo = ctx.createBiquadFilter(); flo.type = 'lowpass'; flo.frequency.value = 160; flo.Q.value = 0.8;
    const fmix = ctx.createGain(); fmix.gain.value = 1;
    const flg = ctx.createGain(); flg.gain.value = 1.6;
    fs.connect(fhi).connect(fmix); fs.connect(flo).connect(flg).connect(fmix);
    fallsLP = ctx.createBiquadFilter(); fallsLP.type = 'lowpass'; fallsLP.frequency.value = 6000; fallsLP.Q.value = 0.5;
    fallsG = ctx.createGain(); fallsG.gain.value = 0;
    fmix.connect(fallsLP).connect(fallsG); fallsG.connect(master); fallsG.connect(verbIn); fs.start();
  }
  // one bubble: a quick sine that pops upward in pitch
  function bubble(t, { f = 500 + Math.random() * 700, gain = 0.05, muffle = 1 } = {}) {
    const o = ctx.createOscillator(); o.type = 'sine';
    const d = 0.04 + Math.random() * 0.06;
    o.frequency.setValueAtTime(f, t); o.frequency.exponentialRampToValueAtTime(f * (1.8 + Math.random()), t + d);
    const lp = ctx.createBiquadFilter(); lp.type = 'lowpass'; lp.frequency.value = muffle ? 1600 : 6000;
    const g = ctx.createGain(); g.gain.setValueAtTime(0.0001, t); g.gain.linearRampToValueAtTime(gain, t + 0.006); g.gain.exponentialRampToValueAtTime(0.0001, t + d + 0.03);
    o.connect(lp).connect(g);
    let out = g;
    if (ctx.createStereoPanner) { const p = ctx.createStereoPanner(); p.pan.value = (Math.random() - 0.5) * 1.4; g.connect(p); out = p; }
    out.connect(master); const v = ctx.createGain(); v.gain.value = 0.3; out.connect(v).connect(verbIn);
    o.start(t); o.stop(t + d + 0.06);
  }
  function splash(t, big) {
    burst(t, { type: 'highpass', f0: 600, f1: 2400, q: 0.5, gain: big ? 0.5 : 0.28, a: 0.01, d: big ? 0.7 : 0.45, verb: 0.35 });
    burst(t + 0.02, { type: 'bandpass', f0: 1800, f1: 500, q: 0.7, gain: big ? 0.3 : 0.18, a: 0.02, d: big ? 1.1 : 0.6, verb: 0.4 });
    for (let i = 0; i < (big ? 14 : 8); i++) burst(t + 0.15 + Math.random() * (big ? 0.9 : 0.6), { type: 'bandpass', f0: 2000 + Math.random() * 2500, f1: 1200, q: 3, gain: 0.04, d: 0.05, pan: (Math.random() - 0.5) * 1.4 });
  }
  // a short burst of filtered noise
  function burst(t, { type = 'lowpass', f0 = 800, f1 = f0, q = 0.8, gain = 0.3, a = 0.005, d = 0.3, pan = 0, verb = 0, rate = 1 }) {
    const s = ctx.createBufferSource(); s.buffer = noise; s.playbackRate.value = rate;
    const f = ctx.createBiquadFilter(); f.type = type; f.Q.value = q;
    f.frequency.setValueAtTime(f0, t); f.frequency.exponentialRampToValueAtTime(Math.max(20, f1), t + a + d);
    const g = ctx.createGain(); g.gain.setValueAtTime(0.0001, t); g.gain.linearRampToValueAtTime(gain, t + a); g.gain.exponentialRampToValueAtTime(0.0001, t + a + d);
    s.connect(f).connect(g);
    let out = g;
    if (pan && ctx.createStereoPanner) { const p = ctx.createStereoPanner(); p.pan.value = pan; g.connect(p); out = p; }
    out.connect(master); if (verb) { const v = ctx.createGain(); v.gain.value = verb; out.connect(v).connect(verbIn); }
    s.start(t, Math.random() * 2); s.stop(t + a + d + 0.05);
  }
  // a low impact: a falling sine plus a dark thump of noise
  function boom(t, { f0 = 70, f1 = 28, gain = 0.6, d = 2.2, verb = 0.6, noiseGain = 0.35 }) {
    const o = ctx.createOscillator(); o.frequency.setValueAtTime(f0, t); o.frequency.exponentialRampToValueAtTime(f1, t + d * 0.8);
    const g = ctx.createGain(); g.gain.setValueAtTime(0.0001, t); g.gain.linearRampToValueAtTime(gain, t + 0.012); g.gain.exponentialRampToValueAtTime(0.0001, t + d);
    o.connect(g).connect(master); const v = ctx.createGain(); v.gain.value = verb; g.connect(v).connect(verbIn);
    o.start(t); o.stop(t + d + 0.1);
    burst(t, { f0: 260, f1: 60, q: 0.6, gain: noiseGain, d: d * 0.6, verb });
  }
  function tone(t, n, { type = 'sawtooth', gain = 0.05, a = 0.02, d = 3, lp = 1800, lp1 = 500, verb = 0.6, det = 0 }) {
    const o = ctx.createOscillator(); o.type = type; o.frequency.value = midi(n); o.detune.value = det;
    const f = ctx.createBiquadFilter(); f.type = 'lowpass'; f.frequency.setValueAtTime(lp, t); f.frequency.exponentialRampToValueAtTime(lp1, t + d);
    const g = ctx.createGain(); g.gain.setValueAtTime(0.0001, t); g.gain.linearRampToValueAtTime(gain, t + a); g.gain.exponentialRampToValueAtTime(0.0001, t + d);
    o.connect(f).connect(g); g.connect(master); const v = ctx.createGain(); v.gain.value = verb; g.connect(v).connect(verbIn);
    o.start(t); o.stop(t + d + 0.1);
  }
  function bark(t) {
    // one woof: a quick falling tone through a mouth-like band, with breath on top
    const o = ctx.createOscillator(); o.type = 'sawtooth';
    o.frequency.setValueAtTime(330, t); o.frequency.linearRampToValueAtTime(430, t + 0.03); o.frequency.exponentialRampToValueAtTime(190, t + 0.16);
    const sh = ctx.createWaveShaper(); const c = new Float32Array(256); for (let i = 0; i < 256; i++) { const x = i / 128 - 1; c[i] = Math.tanh(x * 2.2); } sh.curve = c;
    const bp = ctx.createBiquadFilter(); bp.type = 'bandpass'; bp.frequency.setValueAtTime(900, t); bp.frequency.exponentialRampToValueAtTime(520, t + 0.16); bp.Q.value = 1.6;
    const lp = ctx.createBiquadFilter(); lp.type = 'lowpass'; lp.frequency.value = 2600;
    const g = ctx.createGain(); g.gain.setValueAtTime(0.0001, t); g.gain.linearRampToValueAtTime(0.5, t + 0.012); g.gain.setValueAtTime(0.42, t + 0.07); g.gain.exponentialRampToValueAtTime(0.0001, t + 0.2);
    o.connect(sh).connect(bp).connect(lp).connect(g);
    const p = ctx.createStereoPanner ? ctx.createStereoPanner() : null;
    if (p) { p.pan.value = 0.25; g.connect(p).connect(master); } else g.connect(master);
    const v = ctx.createGain(); v.gain.value = 0.25; g.connect(v).connect(verbIn);
    o.start(t); o.stop(t + 0.25);
    burst(t, { type: 'bandpass', f0: 1300, f1: 700, q: 1, gain: 0.12, a: 0.008, d: 0.12, pan: 0.25 });
  }
  function cue(name) {
    if (!started || !ctx || ctx.state !== 'running') return;
    const t = ctx.currentTime + 0.01;
    switch (name) {
      case 'dig':
        boom(t, { f0: 110, f1: 40, gain: 0.45, d: 0.7, verb: 0.15, noiseGain: 0.4 });
        for (let i = 0; i < 14; i++) burst(t + 0.02 + Math.random() * 0.5, { f0: 700 + Math.random() * 900, f1: 300, q: 1.2, gain: 0.07 + Math.random() * 0.05, d: 0.06, pan: (Math.random() - 0.5) * 1.2 });
        break;
      case 'cave': boom(t, { f0: 62, f1: 26, gain: 0.5, d: 3.2, verb: 0.9 }); tone(t + 0.05, 38, { gain: 0.05, d: 4, lp: 700, lp1: 120 }); break;
      case 'deep': boom(t, { f0: 48, f1: 22, gain: 0.45, d: 3.5, verb: 0.8, noiseGain: 0.2 }); tone(t, 33, { gain: 0.06, d: 5, lp: 500, lp1: 90 }); break;
      case 'crack':
        for (let i = 0; i < 5; i++) burst(t + i * 0.07 + Math.random() * 0.03, { type: 'highpass', f0: 2500, f1: 1400, q: 0.7, gain: 0.18, d: 0.05, pan: (Math.random() - 0.5) });
        boom(t, { f0: 90, f1: 40, gain: 0.25, d: 0.8, verb: 0.3 }); break;
      case 'break':
        burst(t, { type: 'highpass', f0: 3000, f1: 900, q: 0.5, gain: 0.45, d: 0.45, verb: 0.5 });
        for (let i = 0; i < 18; i++) burst(t + Math.random() * 0.35, { type: 'bandpass', f0: 1500 + Math.random() * 3000, f1: 900, q: 2, gain: 0.06, d: 0.05, pan: (Math.random() - 0.5) * 1.6 });
        boom(t, { f0: 80, f1: 24, gain: 0.75, d: 4.5, verb: 1.1, noiseGain: 0.45 });
        tone(t + 0.1, 26, { gain: 0.08, d: 6, lp: 900, lp1: 80 }); tone(t + 0.1, 33, { gain: 0.06, d: 6, lp: 900, lp1: 80, det: 4 });
        break;
      case 'reveal':
        boom(t, { f0: 58, f1: 30, gain: 0.55, d: 5, verb: 1.2, noiseGain: 0.25 });
        for (const n of [38, 45, 50, 54, 57, 62]) for (const det of [-6, 6]) tone(t + 0.03, n, { gain: 0.022, a: 0.04, d: 7, lp: 2600, lp1: 300, verb: 0.9, det });
        break;
      case 'whoosh':
        burst(t, { type: 'bandpass', f0: 260, f1: 2800, q: 1.4, gain: 0.32, a: 0.9, d: 0.9, verb: 0.4, rate: 0.8 }); break;
      case 'summit':
        for (const [n, k] of [[50, 0], [57, 0], [62, 0.2], [66, 0.4], [69, 0.6], [73, 0.8], [76, 1.0]]) {
          tone(t + k * 0.35, n, { type: 'triangle', gain: 0.05, a: 0.06, d: 7, lp: 3200, lp1: 900, verb: 0.9 });
          tone(t + k * 0.35, n, { type: 'sawtooth', gain: 0.012, a: 0.6, d: 7, lp: 1800, lp1: 600, verb: 0.9, det: 7 });
        }
        break;
      case 'step': burst(t, { type: 'bandpass', f0: 750 + Math.random() * 400, f1: 420, q: 0.9, gain: 0.11, a: 0.004, d: 0.09, pan: -0.25 }); break;
      case 'sit': burst(t, { f0: 1200, f1: 400, q: 0.5, gain: 0.08, a: 0.04, d: 0.3, pan: -0.15 }); break;
      case 'bark': bark(t); break;
      case 'door':
        burst(t, { type: 'highpass', f0: 3200, f1: 1800, q: 0.6, gain: 0.12, a: 0.02, d: 0.5, pan: 0.2 });
        tone(t, 64, { type: 'sine', gain: 0.04, a: 0.01, d: 0.25, verb: 0.2 }); tone(t + 0.12, 71, { type: 'sine', gain: 0.035, a: 0.01, d: 0.3, verb: 0.2 });
        break;
      case 'teleport':
        for (const [n, k] of [[76, 0], [83, 0.05], [88, 0.1]]) tone(t + k, n, { type: 'sine', gain: 0.035, a: 0.005, d: 0.5, lp: 4000, lp1: 1500, verb: 0.7 });
        burst(t, { type: 'bandpass', f0: 3000, f1: 800, q: 1.5, gain: 0.12, a: 0.01, d: 0.4, verb: 0.5 });
        break;
      case 'beep': tone(t, 81, { type: 'square', gain: 0.045, a: 0.005, d: 0.22, lp: 3000, lp1: 2000, verb: 0.3 }); break;
      case 'go': tone(t, 93, { type: 'square', gain: 0.05, a: 0.005, d: 0.6, lp: 4000, lp1: 2200, verb: 0.4 }); break;
      case 'ignite':
        boom(t, { f0: 90, f1: 30, gain: 0.5, d: 3, verb: 0.7, noiseGain: 0.5 });
        burst(t, { type: 'lowpass', f0: 2400, f1: 300, q: 0.5, gain: 0.35, a: 0.4, d: 2.4, verb: 0.5 });
        break;
      case 'chime':
        for (const [n, k] of [[74, 0], [81, 0.18], [86, 0.36]]) tone(t + k, n, { type: 'sine', gain: 0.05, a: 0.01, d: 4, lp: 5000, lp1: 2000, verb: 1 });
        break;
      case 'sunrise':
        for (const [n, k] of [[50, 0], [57, 0.1], [62, 0.2], [66, 0.3], [69, 0.45], [74, 0.6], [78, 0.75]]) {
          tone(t + k * 0.5, n, { type: 'triangle', gain: 0.05, a: 0.05, d: 6, lp: 3400, lp1: 900, verb: 0.9 });
          tone(t + k * 0.5, n, { type: 'sawtooth', gain: 0.012, a: 0.5, d: 6, lp: 2000, lp1: 600, verb: 0.9, det: 7 });
        }
        boom(t, { f0: 60, f1: 32, gain: 0.3, d: 4, verb: 1, noiseGain: 0.1 });
        break;
      case 'splat':
        burst(t, { type: 'lowpass', f0: 1400, f1: 180, q: 1.2, gain: 0.4, a: 0.004, d: 0.18 });
        boom(t, { f0: 150, f1: 60, gain: 0.25, d: 0.3, verb: 0.15, noiseGain: 0.1 });
        tone(t + 0.02, 52, { type: 'sine', gain: 0.03, a: 0.005, d: 0.4, lp: 900, lp1: 200, verb: 0.2 });
        break;
      case 'thud': boom(t, { f0: 120, f1: 45, gain: 0.35, d: 0.45, verb: 0.2, noiseGain: 0.25 }); break;
      case 'tweet': {
        const o = ctx.createOscillator(); o.type = 'sine';
        const f0 = 2600 + Math.random() * 900;
        o.frequency.setValueAtTime(f0, t); o.frequency.exponentialRampToValueAtTime(f0 * 1.5, t + 0.05); o.frequency.exponentialRampToValueAtTime(f0 * 0.9, t + 0.11);
        const g = ctx.createGain(); g.gain.setValueAtTime(0.0001, t); g.gain.linearRampToValueAtTime(0.035, t + 0.01); g.gain.exponentialRampToValueAtTime(0.0001, t + 0.13);
        o.connect(g).connect(master); const v = ctx.createGain(); v.gain.value = 0.2; g.connect(v).connect(verbIn); o.start(t); o.stop(t + 0.16);
        break;
      }
      case 'plunge':
        splash(t, true);
        boom(t + 0.05, { f0: 70, f1: 30, gain: 0.45, d: 2.4, verb: 0.9, noiseGain: 0.15 });
        for (let i = 0; i < 40; i++) bubble(t + 0.12 + Math.random() * 1.6 * Math.sqrt(Math.random()), { gain: 0.03 + Math.random() * 0.04 });
        break;
      case 'surface':
        splash(t, false);
        burst(t + 0.05, { type: 'bandpass', f0: 400, f1: 1600, q: 0.8, gain: 0.18, a: 0.25, d: 0.8, verb: 0.3 });
        break;
    }
  }
  // every frame while the epilogue runs: { under, speed, void, rise, cliff, active }
  const lerpF = (a, b, t) => a + (b - a) * t;
  function epi(s) {
    if (!started || !ctx) return;
    const now = ctx.currentTime, on = !!s.active;
    const under = on ? s.under || 0 : 0, vd = on ? s.void || 0 : 0, rise = on ? s.rise || 0 : 0, cliff = on ? s.cliff || 0 : 0;
    const fall = Math.min(1, (s.speed || 0) / 25);
    const roar = on ? s.roar || 0 : 0;
    roarG.gain.setTargetAtTime(roar * 0.22, now, 0.25);
    roarBP.frequency.setTargetAtTime(500 + 1400 * roar, now, 0.3);
    rumble.gain.setTargetAtTime(under * (0.1 + 0.5 * fall), now, 0.15);
    sub.gain.setTargetAtTime(under * 0.12 * fall, now, 0.2);
    voidG.gain.setTargetAtTime(vd * 0.5, now, 0.6);
    shimmerG.gain.setTargetAtTime(vd * 0.9, now, 0.8);
    riseG.gain.setTargetAtTime(Math.sin(Math.PI * Math.min(1, rise)) * 0.16, now, 0.3);
    riseBP.frequency.setTargetAtTime(300 + 2600 * rise * rise, now, 0.3);
    riseOsc.frequency.setTargetAtTime(midi(50) * Math.pow(2, rise * 1.5), now, 0.3);
    cliffG.gain.setTargetAtTime(cliff * 0.05, now, 0.8);
    const water = on ? s.water || 0 : 0, swim = on ? s.swim || 0 : 0, sea = on ? s.sea || 0 : 0;
    waterG.gain.setTargetAtTime(water * 0.32, now, 0.25);
    const falls = on ? s.falls || 0 : 0, fu = on ? s.fallsUnder || 0 : 0;
    fallsG.gain.setTargetAtTime(falls * (0.32 - 0.14 * fu), now, 0.3);
    fallsLP.frequency.setTargetAtTime(lerpF(6000, 420, fu), now, 0.15);
    seaG.gain.setTargetAtTime(sea * 0.09, now, 0.6);
    // bubbles while under: a steady trickle, more while swimming up
    const dtA = Math.min(0.1, Math.max(0, now - lastEpi)); lastEpi = now;
    bubbleAcc += dtA * water * (3 + 9 * swim);
    while (bubbleAcc > 1) { bubbleAcc -= 1; bubble(now + 0.02 + Math.random() * 0.08, { gain: 0.025 + Math.random() * 0.035 }); }
    // the music steps back underground and in the void, and comes home at the cliff
    duck = on ? Math.max(0.12, 1 - 0.88 * Math.max(under, vd * (1 - cliff) * 0.5, water * 0.75, falls * 0.5, roar * 0.45)) : 1;
    music.gain.setTargetAtTime(0.8 * duck, now, 0.5);
  }

  function pad(notes, t, dur) {
    for (const n of notes) for (const det of [-7, 6]) {
      const o = ctx.createOscillator(); o.type = det < 0 ? 'triangle' : 'sawtooth';
      o.frequency.value = midi(n); o.detune.value = det + (Math.random() - 0.5) * 4;
      const lp = ctx.createBiquadFilter(); lp.type = 'lowpass'; lp.frequency.value = det < 0 ? 1600 : 900;
      const g = ctx.createGain(); const v = det < 0 ? 0.03 : 0.012;
      g.gain.setValueAtTime(0, t); g.gain.linearRampToValueAtTime(v, t + 2.4); g.gain.setValueAtTime(v, t + dur - 0.5); g.gain.linearRampToValueAtTime(0, t + dur + 2.6);
      o.connect(lp).connect(g).connect(music); o.start(t); o.stop(t + dur + 2.8);
    }
  }
  function pluck(n, t, vel) {
    const f = midi(n), g = ctx.createGain();
    const pan = ctx.createStereoPanner ? ctx.createStereoPanner() : null;
    for (const [mult, type, v] of [[1, 'triangle', 1], [2, 'sine', 0.3], [3.01, 'sine', 0.08]]) {
      const o = ctx.createOscillator(); o.type = type; o.frequency.value = f * mult;
      const og = ctx.createGain(); og.gain.value = v;
      o.connect(og).connect(g); o.start(t); o.stop(t + 3);
    }
    g.gain.setValueAtTime(0, t); g.gain.linearRampToValueAtTime(0.07 * vel, t + 0.006); g.gain.exponentialRampToValueAtTime(0.0008, t + 2.6);
    const out = pan ? (pan.pan.value = (Math.random() - 0.5) * 0.9, g.connect(pan), pan) : g;
    out.connect(music); out.connect(delayIn);
  }
  // a single leaf whooshing past: a short band of noise sweeping up
  function swish(t, level) {
    const s = ctx.createBufferSource(); s.buffer = noise; s.playbackRate.value = 1.2 + Math.random() * 0.5;
    const bp = ctx.createBiquadFilter(); bp.type = 'bandpass'; bp.Q.value = 1.4;
    bp.frequency.setValueAtTime(1800 + Math.random() * 800, t); bp.frequency.exponentialRampToValueAtTime(5500 + Math.random() * 2000, t + 0.28);
    const g = ctx.createGain(); g.gain.setValueAtTime(0, t); g.gain.linearRampToValueAtTime(0.16 * level, t + 0.05); g.gain.exponentialRampToValueAtTime(0.001, t + 0.34);
    const pan = ctx.createStereoPanner ? ctx.createStereoPanner() : null;
    s.connect(bp).connect(g);
    if (pan) { pan.pan.value = (Math.random() - 0.5) * 1.6; g.connect(pan).connect(master); } else g.connect(master);
    s.start(t, Math.random() * 2); s.stop(t + 0.4);
  }

  // schedules a little ahead so timers never cause gaps
  function tick() {
    if (!ctx || ctx.state !== 'running') return;
    while (nextBeat < ctx.currentTime + 0.4) {
      const bar = Math.floor(beat / 8);
      if (beat % 8 === 0) pad(CHORDS[bar % CHORDS.length], nextBeat, BEAT * 8);
      // sparse plucks, a few more once the sun is up; land on chord tones more often
      for (const half of [0, 0.5]) {
        const chance = (half ? 0.16 : 0.3) * (0.6 + 0.6 * p);
        if (Math.random() < chance) {
          const chord = CHORDS[bar % CHORDS.length].map(n => n % 12);
          let n; for (let k = 0; k < 4; k++) { n = SCALE[Math.floor(Math.random() * SCALE.length)]; if (chord.includes(n % 12)) break; }
          pluck(n, nextBeat + half * BEAT + Math.random() * 0.02, 0.55 + Math.random() * 0.45);
        }
      }
      nextBeat += BEAT; beat++;
    }
  }

  function start() {
    if (started || !on) return;
    started = true;
    if (!ctx) build();
    ctx.resume();
    nextBeat = ctx.currentTime + 0.1;
    master.gain.cancelScheduledValues(ctx.currentTime);
    master.gain.setTargetAtTime(0.9, ctx.currentTime, 1.2);
    timer = setInterval(tick, 100); tick();
  }
  function stop() {
    if (!started) return;
    started = false; clearInterval(timer);
    master.gain.setTargetAtTime(0, ctx.currentTime, 0.25);
    setTimeout(() => { if (!started) ctx.suspend(); }, 1200);
  }
  function toggle() {
    on = !on; localStorage.setItem('sunclient.sound', on ? 'on' : 'off');
    on ? start() : stop();
    listeners.forEach(f => f(on));
  }

  // first gesture anywhere starts it (scrolling alone doesn't count for browsers)
  const first = e => {
    if (e.target.closest && e.target.closest('#sound')) return;
    start();
    if (started) ['pointerdown', 'keydown', 'touchend'].forEach(t => removeEventListener(t, first, true));
  };
  ['pointerdown', 'keydown', 'touchend'].forEach(t => addEventListener(t, first, true));

  // every frame: scroll progress 0..1, leafiness 0..1 (smoothed), camera speed in units/s
  function update(dt, progress, leaves, speed) {
    p = progress;
    if (!started || !ctx) return;
    const now = ctx.currentTime;
    sunLP.frequency.setTargetAtTime(650 + 2600 * Math.pow(p, 1.3), now, 0.4);
    const high = Math.max(0, 1 - p / 0.18);
    wind.gain.setTargetAtTime(0.05 * high + 0.012, now, 0.6);
    windLP.frequency.setTargetAtTime(380 + 300 * Math.sin(now * 0.23) + 200 * Math.sin(now * 0.61), now, 0.5);
    // rustle: level follows how deep in the leaves we are and how fast we move, flickering like leaves
    const moving = Math.min(1, speed / 2.5), amt = leaves * (0.25 + 0.75 * moving);
    crinkleT -= dt;
    if (crinkleT <= 0) {
      crinkleT = 0.03 + Math.random() * 0.05;
      rustle.gain.setTargetAtTime(amt * 0.32 * (0.35 + 0.65 * Math.random()), now, 0.02);
      rustleBP.frequency.setTargetAtTime(3000 + Math.random() * 3000, now, 0.03);
    }
    swishAcc += dt * amt * 9;
    while (swishAcc >= 1) { swishAcc -= 1; swish(now + Math.random() * 0.05, 0.5 + Math.random() * 0.5); }
  }

  // output level in dBFS (for testing)
  function level() {
    if (!analyser) return -Infinity;
    const d = new Float32Array(analyser.fftSize); analyser.getFloatTimeDomainData(d);
    let s = 0; for (const v of d) s += v * v; return 10 * Math.log10(s / d.length + 1e-12);
  }

  return { update, cue, epi, toggle, start, level, get on() { return on; }, get playing() { return started; }, onChange: f => listeners.add(f) };
}
