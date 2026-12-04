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

    document.addEventListener('visibilitychange', () => { if (!ctx) return; document.hidden ? ctx.suspend() : on && ctx.resume(); });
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

  return { update, toggle, start, level, get on() { return on; }, get playing() { return started; }, onChange: f => listeners.add(f) };
}
