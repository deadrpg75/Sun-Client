"use client";
import { useEffect, useRef } from "react";
import type { Cape as C } from "@/data/capes";
/** Draws a cape's back, 10 by 16 pixels, as the client paints it. */
export default function Cape({ cape, className = "" }: { cape: C; className?: string }) {
  const ref = useRef<HTMLCanvasElement>(null);
  useEffect(() => {
    const g = ref.current!.getContext("2d")!;
    const l = g.createLinearGradient(0, 0, 0, 16); l.addColorStop(0, cape.a); l.addColorStop(1, cape.b); g.fillStyle = l; g.fillRect(0, 0, 10, 16);
    const e = cape.emblem, px = (x: number, y: number, w = 1, h = 1) => g.fillRect(x, y, w, h);
    g.fillStyle = e === 2 || e >= 5 ? "#ffd27a" : "#ffffffe6";
    if (e === 1) { px(3, 5, 4); px(2, 6, 6); px(1, 8, 8); px(4, 3); px(1, 5); px(8, 5); }
    if (e === 2) { px(3, 4, 3); px(2, 5, 2, 4); px(3, 9, 3); px(7, 11); }
    if (e === 3) { g.fillStyle = "#ffe6be"; px(3, 8, 4); px(2, 9, 6); g.fillStyle = "#fff"; px(0, 10, 10); }
    if (e === 4) [[1, 2], [6, 4], [3, 7], [8, 9], [1, 11], [5, 13]].forEach(([x, y]) => { px(x, y, 2); px(x, y + 1); });
    if (e === 5) { px(3, 3, 4); px(2, 4, 1, 4); px(7, 4, 1, 4); px(3, 8, 4); px(4, 5, 2, 2); px(0, 13, 10); }
    if (e === 6) { px(3, 3, 4); px(2, 4, 1, 5); px(7, 4, 1, 5); px(3, 9, 4); g.fillStyle = "#ff7a5a"; px(3, 4); px(6, 4); px(3, 8); px(6, 8); px(4, 12, 2); }
  }, [cape]);
  return <canvas ref={ref} width={10} height={16} role="img" aria-label={`${cape.name} cape`} className={className} style={{ imageRendering: "pixelated" }} />;
}
