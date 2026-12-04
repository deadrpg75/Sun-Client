import Image from "next/image";
import Link from "next/link";
import Faq from "@/components/Faq";
import Film from "@/components/film/Film";
import FpsStat from "@/components/FpsStat";
import { Mark } from "@/components/Logo";
import { Reveal, Words } from "@/components/Reveal";
import Skybeat from "@/components/Skybeat";
import { COUNT } from "@/data/mods";
import { DISCORD } from "@/lib/site";
const H = "text-[clamp(2.3rem,5.4vw,4.4rem)] leading-[1.06]";
export default function Home() {
  return (
    <>
      <Film />
      <div className="sheet sky-glow">
        <section className="wrap pt-28 md:pt-40"><Words text="Built for light speed.|Built for your Mac." className={`${H} mb-12`} /><Reveal delay={200}><FpsStat /></Reveal></section>
        <section className="wrap pt-32 md:pt-48">
          <Words text="Everything you play with.|Already inside." className={`${H} mb-12`} />
          <div className="grid gap-5 md:grid-cols-6">
            <Reveal className="md:col-span-4"><Card img="mods" t={`${COUNT} mods, one key.`} d="Press Right Shift. Search, switch on, play. Each mod shows what it costs in FPS." /></Reveal>
            <Reveal className="md:col-span-2" delay={90}><Card img="lobby" t="A lobby to stand in." d="Friends, parties, poses and emotes." /></Reveal>
            <Reveal className="md:col-span-2"><Card img="editor" t="Your HUD, dragged into place." d="Snap, resize, or start from a preset." /></Reveal>
            <Reveal className="md:col-span-4" delay={90}><Card img="launcher" t="A real Mac launcher." d="Instances, Modrinth and CurseForge downloads, themes and a guided tour." /></Reveal>
          </div>
          <Reveal className="mt-8"><Link href="/features" className="btn btn-glass">See every mod</Link></Reveal>
        </section>
        <section id="skybeat" className="wrap pt-32 md:pt-48"><Words text="Skybeat.|Your song paints the sky." className={`${H} mb-12`} /><Reveal delay={150}><Skybeat /></Reveal></section>
        <section className="wrap pt-32 md:pt-48">
          <Words text="Three versions.|One sun." className={`${H} mb-12`} />
          <div className="grid gap-5 md:grid-cols-3">{[["1.8.9", "Legacy PvP on Forge", "Where Skybeat, Gravity and Halo live."], ["1.21.11", "Modern PvP on Fabric", "Shield Status, cooldowns and totems."], ["26.3", "Latest PvP on Fabric", "The newest game, the same menu."]].map(([v, k, d], i) => <Reveal key={v} delay={i * 90}><div className="glass tilt h-full p-8"><p className="sora text-6xl font-light tracking-tight lg:text-7xl">{v}</p><p className="mt-8 font-semibold text-sun">{k}</p><p className="mt-1 text-mist">{d}</p></div></Reveal>)}</div>
        </section>
        <section className="wrap grid gap-10 pt-32 md:grid-cols-[1fr_1.5fr] md:pt-48"><div><Words text="Questions,|answered." className={H} /><Reveal delay={200}><Link href="/faq" className="btn btn-glass mt-7">All questions</Link></Reveal></div><Reveal><Faq n={5} /></Reveal></section>
        <section className="relative mt-32 overflow-hidden md:mt-48">
          <Image src="/shots/pano-sunset.webp" alt="" fill sizes="100vw" className="object-cover" /><div className="absolute inset-0 bg-gradient-to-b from-ink via-ink/20 to-ink" />
          <div className="shade relative mx-auto flex min-h-[760px] max-w-3xl flex-col items-center justify-center px-5 text-center"><Reveal><Mark size={96} /></Reveal><Words text="Come watch|the sun go down." className={`${H} mt-8`} delay={100} /><Reveal delay={350}><p className="mt-5 text-lg">Meet players, share clips, and help pick what comes next.</p></Reveal>
            <Reveal delay={450} className="mt-8 flex flex-wrap justify-center gap-3"><Link href={DISCORD} className="btn btn-sun">Join our Discord</Link><Link href="/download" className="btn btn-glass">Download for Mac</Link></Reveal></div>
        </section>
      </div>
    </>
  );
}
function Card({ img, t, d }: { img: string; t: string; d: string }) {
  return <article className="glass tilt group flex h-full flex-col overflow-hidden"><div className="relative h-60 overflow-hidden md:h-80"><Image src={`/shots/${img}.webp`} alt={t} fill sizes="(max-width:768px) 100vw, 760px" className="object-cover transition-transform duration-[1200ms] ease-sun group-hover:scale-105" /></div><div className="p-7"><h3 className="text-2xl font-semibold">{t}</h3><p className="mt-2 leading-relaxed text-mist">{d}</p></div></article>;
}
