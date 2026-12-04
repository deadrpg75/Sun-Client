"use client";
import Lenis from "lenis";
import { usePathname } from "next/navigation";
import { useEffect, useRef } from "react";
export default function Smooth() {
  const path = usePathname();
  const ref = useRef<Lenis | null>(null);
  useEffect(() => {
    if (matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    const l = new Lenis({ lerp: 0.09, anchors: { offset: -110 } });
    ref.current = l;
    let id = 0;
    const f = (t: number) => { l.raf(t); id = requestAnimationFrame(f); };
    id = requestAnimationFrame(f);
    return () => { cancelAnimationFrame(id); l.destroy(); };
  }, []);
  useEffect(() => { if (!location.hash) { ref.current?.scrollTo(0, { immediate: true }); } ref.current?.resize(); }, [path]);
  return null;
}
