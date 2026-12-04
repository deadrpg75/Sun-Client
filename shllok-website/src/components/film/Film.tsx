"use client";
import Image from "next/image";
import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { Mark } from "../Logo";
import { Words, Reveal } from "../Reveal";
import type { World as W } from "./world";

const TABS = ["In game", "Launcher", "Lobby", "Solar Mods"];
const PANEL_TEXT = [["The launcher", "One Mac app. Three versions. Press Play."], ["The lobby", "Your player, your party, and falling blossoms."], ["Your HUD", "Keys, potions, armor and the score, where you want them."], ["Solar Mods", "Right Shift opens everything."], ["HUD editor", "Drag, snap, resize. Done."], ["Every detail", "Scale, opacity and colours for each mod."], ["Skybeat", "The song you're playing paints the sky."], ["Free capes", "Dawn, Dusk, Horizon, Blossom and Solstice."], ["Native speed", "594 to 1,611 FPS in a crowd test on an M4."]];
const FLAT = ["launcher", "lobby", "hud", "mods", "editor", "options", "skybeat"];

/** [fade in start, fully in, start of fade out, gone], as fractions of the scroll. */
const ACTS: Record<string, [number, number, number, number]> = { hero: [-1, -1, 0.03, 0.085], parts: [0.195, 0.235, 0.29, 0.33], built: [0.425, 0.455, 0.505, 0.53], panels: [0.6, 0.63, 0.99, 1.2] };

function Hero() {
  return (
    <div className="hero-shade shade mx-auto flex h-full w-full flex-col items-center justify-center px-5 pb-[18vh] pt-24 text-center">
      <Reveal className="mb-6"><span className="sora inline-flex items-center gap-3 text-sm tracking-[.22em]"><Mark size={46} /><span><b className="font-semibold">SUN</b> <span className="font-light">CLIENT</span></span></span></Reveal>
      <Words as="h1" text="Golden hour,|every game." className="text-[clamp(3rem,8.4vw,7.2rem)] leading-[1.02]" delay={150} />
      <Reveal delay={700}><p className="mt-6 max-w-xl text-[17px] leading-relaxed text-white md:text-xl">The PvP client built for your Mac. Native on Apple Silicon, for 1.8.9, 1.21.11 and 26.3.</p></Reveal>
      <Reveal delay={850} className="mt-8 flex flex-wrap justify-center gap-3"><Link href="/download" className="btn btn-sun">Download for Mac</Link><Link href="/features" className="btn btn-glass">See every mod</Link></Reveal>
    </div>
  );
}

export default function Film() {
  const track = useRef<HTMLDivElement>(null), stage = useRef<HTMLDivElement>(null), canvas = useRef<HTMLCanvasElement>(null), fog = useRef<HTMLDivElement>(null);
  const world = useRef<W | null>(null);
  const [tab, setTab] = useState(0), [panel, setPanel] = useState(-1);

  useEffect(() => {
    if (matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    let dead = false, raf = 0, stop = () => {};
    const still = () => document.documentElement.classList.add("still");
    import("./world").then(({ World, ramp, BEAT }) => {
      if (dead) return;
      let w: W;
      try { w = new World(canvas.current!); } catch { return still(); }
      world.current = w; w.onPanel = setPanel;
      (window as unknown as { __sun: W }).__sun = w;
      const acts = [...stage.current!.querySelectorAll<HTMLElement>("[data-act]")];
      let last = performance.now();
      const loop = (now: number) => {
        raf = requestAnimationFrame(loop);
        const r = track.current!.getBoundingClientRect(), vh = innerHeight;
        if (r.bottom < 0 || document.hidden) { last = now; return; }
        const p = Math.min(1, Math.max(0, -r.top / (r.height - vh * 2)));   // the last screen is where the sheet slides over
        const dt = Math.min(0.05, (now - last) / 1000); last = now;
        w.frame(p, dt);
        for (const a of acts) {
          const [i0, i1, o0, o1] = ACTS[a.dataset.act!];
          const on = ramp(p, i0, i1), off = ramp(p, o0, o1), o = Math.min(i0 < 0 ? 1 : on, 1 - off);
          a.style.opacity = String(o); a.style.visibility = o > 0.01 ? "visible" : "hidden";
          a.style.filter = o < 0.995 ? `blur(${((1 - o) * 16).toFixed(1)}px)` : "none";
          a.style.transform = `translateY(${((i0 < 0 ? 0 : 1 - on) * 34 - off * 46).toFixed(1)}px)`;
        }
        const f1 = ramp(p, BEAT.fog - 0.045, BEAT.fog) * (1 - ramp(p, BEAT.fog + 0.015, BEAT.parts + 0.03));
        const f2 = ramp(p, BEAT.inside - 0.018, BEAT.inside - 0.002) * (1 - ramp(p, BEAT.inside + 0.002, BEAT.inside + 0.03));
        fog.current!.style.opacity = String(Math.max(f1, f2));
      };
      raf = requestAnimationFrame(loop); stage.current!.classList.add("ready");
      const mv = (e: PointerEvent) => { if (e.pointerType === "mouse") w.pointer((e.clientX / innerWidth) * 2 - 1, 1 - (e.clientY / innerHeight) * 2); };
      addEventListener("pointermove", mv); addEventListener("resize", w.resize);
      stop = () => { removeEventListener("pointermove", mv); removeEventListener("resize", w.resize); w.dispose(); };
    }).catch(still);
    return () => { dead = true; cancelAnimationFrame(raf); stop(); world.current = null; };
  }, []);

  const pick = (i: number) => { setTab(i); world.current?.setScreen(i); };
  return (
    <>
      <section ref={track} className="film" aria-label="Sun Client in motion">
        <div ref={stage} className="film-stage">
          <canvas ref={canvas} aria-hidden="true" />
          <div className="pointer-events-none absolute inset-0 bg-gradient-to-b from-night/40 via-transparent to-ink/40" />
          <div ref={fog} className="fog" />
          <div data-act="hero" className="act" style={{ visibility: "visible", opacity: 1 }}><Hero />
            <p className="drift absolute inset-x-0 bottom-7 text-center text-sm text-white/90">Scroll into the clouds</p></div>
          <div data-act="parts" className="act pointer-events-none">
            <div className="shade sora mx-auto flex h-full max-w-[1500px] flex-col justify-between px-6 pb-24 pt-28 text-3xl leading-tight md:flex-row md:items-center md:px-[6vw] md:py-0 lg:text-5xl">
              <p className="font-semibold md:text-right">Made for<br />your Mac.</p><p className="text-right font-light md:text-left">Tuned for<br />your fight.</p>
            </div>
          </div>
          <div data-act="built" className="act">
            <div className="shade mx-auto flex h-full max-w-[1600px] flex-col items-center justify-between px-5 pb-8 pt-28 md:pt-24">
              <div className="text-center"><p className="sora text-3xl font-semibold md:text-5xl">No emulation. <span className="font-light">All sun.</span></p><p className="mt-2 text-white">The game runs natively on Apple Silicon.</p></div>
              <div className="seg" role="group" aria-label="Show on the Mac's screen">{TABS.map((t, i) => <button key={t} aria-pressed={tab === i} onClick={() => pick(i)}>{t}</button>)}</div>
            </div>
          </div>
          <div data-act="panels" className="act pointer-events-none">
            <div className="shade absolute inset-x-5 bottom-[7vh] md:inset-x-auto md:bottom-auto md:right-[6vw] md:top-1/2 md:w-[24vw] md:min-w-[240px] md:-translate-y-1/2">
              {panel < 0 ? <div key="intro" className="in"><p className="sora text-4xl font-semibold lg:text-5xl"><span className="rise">Step inside.</span></p></div> : (
                <div key={panel} className="rise"><p className="text-sm tabular-nums text-white/90">{String(panel + 1).padStart(2, "0")} / {String(PANEL_TEXT.length).padStart(2, "0")}</p>
                  <p className="sora mt-2 text-4xl font-semibold leading-tight lg:text-5xl">{PANEL_TEXT[panel][0]}</p><p className="mt-3 text-lg leading-snug text-white">{PANEL_TEXT[panel][1]}</p></div>)}
            </div>
          </div>
        </div>
      </section>
      <section className="film-flat relative" aria-hidden={undefined}>
        <Image src="/shots/pano-sunset.webp" alt="" fill priority={false} sizes="100vw" className="object-cover opacity-60" style={{ maxHeight: "100vh" }} />
        <div className="relative min-h-[90vh]"><div className="h-[90vh]"><Hero /></div></div>
        <div className="wrap relative grid gap-5 pb-28 md:grid-cols-2">{FLAT.map((f, i) => <figure key={f} className="glass overflow-hidden"><Image src={`/shots/${f}.webp`} alt={PANEL_TEXT[i][0]} width={1600} height={900} className="aspect-video object-cover" /><figcaption className="p-5"><b>{PANEL_TEXT[i][0]}.</b> {PANEL_TEXT[i][1]}</figcaption></figure>)}</div>
      </section>
    </>
  );
}
