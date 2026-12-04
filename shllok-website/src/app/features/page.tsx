import type { Metadata } from "next";
import Image from "next/image";
import Page from "@/components/Page";
import { Reveal, Words } from "@/components/Reveal";
import { COUNT, GROUPS } from "@/data/mods";
export const metadata: Metadata = { title: "Features", description: "Every Sun Client mod, and which version it's on." };
const HERO: Record<string, string> = { signature: "skybeat", hud: "hud", visual: "logo-screen", extras: "editor" };
const ALT: Record<string, string> = { signature: "Skybeat in game", hud: "HUD with keystrokes, potions and scoreboard", visual: "The Sun Client screen in game", extras: "The HUD editor" };
export default function Features() {
  return (
    <Page title="Every mod,|under the sun." lead={`${COUNT} built-in features. Turn on what you like and leave the rest off.`}>
      <nav aria-label="Mod groups" className="seg mb-20">{GROUPS.map((g) => <a key={g.id} href={`#${g.id}`} className="flex min-h-11 items-center rounded-full px-5 text-sm hover:bg-white/10">{g.title}</a>)}</nav>
      {GROUPS.map((g) => (
        <section key={g.id} id={g.id} className="mb-28">
          <Words text={g.title} className="text-4xl md:text-6xl" /><Reveal delay={150}><p className="mb-8 mt-3 text-lg text-mist">{g.about}</p></Reveal>
          <Reveal><Image src={`/shots/${HERO[g.id]}.webp`} alt={ALT[g.id]} width={1600} height={900} sizes="(max-width:1180px) 100vw, 1180px" className="mb-5 aspect-[16/10] w-full rounded-[26px] border border-white/15 object-cover md:aspect-[21/9]" /></Reveal>
          <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">{g.mods.map((m, i) => (
            <li key={m.name}><Reveal delay={(i % 3) * 60} className="h-full"><div className="glass tilt flex h-full flex-col p-6"><Image src={`/icons/${m.icon}.png`} alt="" width={34} height={34} unoptimized className="mb-5 h-[34px] w-[34px] object-contain" />
              <h3 className="text-xl font-semibold">{m.name}</h3><p className="mb-5 mt-2 leading-relaxed text-mist">{m.about}</p>
              <p className="mt-auto flex flex-wrap gap-2">{m.old && <span className="chip">1.8.9</span>}{m.modern && <><span className="chip">1.21.11</span><span className="chip">26.3</span></>}</p></div></Reveal></li>))}</ul>
        </section>))}
    </Page>);
}
