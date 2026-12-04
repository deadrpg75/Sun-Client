"use client";
import { useEffect, useRef, useState } from "react";
export default function FpsStat() {
  const ref = useRef<HTMLDivElement>(null), [v, set] = useState(1611), [on, setOn] = useState(false);
  useEffect(() => {
    const go = () => { setOn(true); if (matchMedia("(prefers-reduced-motion: reduce)").matches) return; const t0 = performance.now(); const f = (t: number) => { const k = Math.min(1, (t - t0) / 1900), e = 1 - Math.pow(1 - k, 4); set(Math.round(594 + (1611 - 594) * e)); if (k < 1) requestAnimationFrame(f); }; requestAnimationFrame(f); };
    const io = new IntersectionObserver(([e]) => { if (e.isIntersecting) { io.disconnect(); go(); } }, { threshold: 0.4 }); io.observe(ref.current!); return () => io.disconnect();
  }, []);
  return (
    <div ref={ref} className="glass overflow-hidden p-7 md:p-12" role="img" aria-label="Crowd test: 594 FPS under Rosetta, 1,611 FPS native on Apple Silicon">
      <p className="sora text-[clamp(2.6rem,9.5vw,8rem)] font-semibold leading-none tabular-nums"><span className="font-light text-haze">594</span> <span className="font-light text-coral">→</span> <span className="bg-gradient-to-r from-sun to-coral bg-clip-text text-transparent">{v.toLocaleString("en-US")}</span></p>
      <p className="mt-5 text-xl text-snow md:text-2xl">FPS on Apple Silicon</p>
      <div className="mt-9 space-y-5">{[["Through Rosetta", 594, "#8b90b5"], ["Native", 1611, "linear-gradient(90deg,#ff7a5a,#ffd27a)"]].map(([n, x, bg]) => <div key={n as string}><p className="mb-2 text-mist">{n}</p><div className="h-3 rounded-full bg-white/10"><div className="h-full origin-left rounded-full transition-transform duration-[1900ms] ease-sun" style={{ width: `${((x as number) / 1611) * 100}%`, background: bg as string, transform: on ? "none" : "scaleX(.02)" }} /></div></div>)}</div>
      <p className="mt-8 text-sm leading-relaxed text-haze">1.8.9 crowd test on an M4 at 854 by 480. Intel emulation (Rosetta) compared with native. Your FPS will vary.</p>
    </div>);
}
