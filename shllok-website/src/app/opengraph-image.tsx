import { ImageResponse } from "next/og";
import { readFile } from "fs/promises";
import path from "path";
export const alt = "Sun Client";
export const size = { width: 1200, height: 630 };
export const contentType = "image/png";
export default async function Og() {
  const f = (n: string) => readFile(path.join(process.cwd(), "public/fonts", n));
  return new ImageResponse(
    <div style={{ width: "100%", height: "100%", display: "flex", flexDirection: "column", alignItems: "center", justifyContent: "center", color: "#fff", background: "linear-gradient(#0c1630, #2b2a55 40%, #8c4366 75%, #e9805e)", fontFamily: "Sora" }}>
      <div style={{ display: "flex", width: 230, height: 115, borderRadius: "115px 115px 0 0", background: "linear-gradient(#ffd27a, #ff7a5a)" }} />
      <div style={{ display: "flex", width: 360, height: 8, borderRadius: 4, background: "#fff" }} />
      <div style={{ display: "flex", width: 200, height: 7, marginTop: 14, borderRadius: 4, background: "#ff9e6b" }} />
      <div style={{ display: "flex", fontSize: 96, marginTop: 34, letterSpacing: -3 }}>SUN CLIENT</div>
      <div style={{ display: "flex", fontSize: 32, marginTop: 8, opacity: 0.9 }}>Golden hour, every game.</div>
    </div>, { ...size, fonts: [{ name: "Sora", data: await f("Sora-SemiBold.ttf"), weight: 600 as const }] });
}
