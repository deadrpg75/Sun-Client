import type { Metadata } from "next";
import Link from "next/link";
import { Mark } from "@/components/Logo";
import Page from "@/components/Page";
import { Reveal, Words } from "@/components/Reveal";
import { latestMac } from "@/lib/release";
import { REPO } from "@/lib/site";
export const metadata: Metadata = { title: "Download", description: "Get Sun Client for macOS on Apple Silicon." };
export const revalidate = 600;
export default async function Download() {
  const r = await latestMac();
  return (
    <Page title="Bring the sun|to your Mac." lead="Free. Native on Apple Silicon. You need your own copy of Minecraft: Java Edition.">
      <div className="grid gap-5 md:grid-cols-[1.6fr_1fr]">
        <Reveal><div className="glass relative h-full overflow-hidden p-8 md:p-12"><div className="pointer-events-none absolute -bottom-40 -right-24 h-[420px] w-[420px] rounded-full bg-coral/30 blur-3xl" /><div className="relative"><Mark size={72} /><h2 className="mt-8 text-4xl font-semibold">macOS</h2><p className="mt-2 text-lg text-mist">Apple Silicon (M1 or newer)</p>
          {r ? <><a href={r.url} className="btn btn-sun mt-8 text-lg">Download {r.version}</a><p className="mt-5 text-mist">Released <time dateTime={r.date}>{new Date(r.date).toLocaleDateString("en-GB", { day: "numeric", month: "long", year: "numeric", timeZone: "UTC" })}</time>, {r.sizeMB} MB</p></>
            : <><a href={`https://github.com/${REPO}/releases`} className="btn btn-sun mt-8 text-lg">See downloads on GitHub</a><p className="mt-5 text-mist">We couldn't check the newest version just now.</p></>}</div></div></Reveal>
        <Reveal delay={100}><div className="glass h-full p-8 md:p-12"><span className="chip">Coming soon</span><h2 className="mt-8 text-4xl font-semibold">Windows</h2><p className="mt-2 text-lg text-mist">We're getting it ready.</p><button disabled className="btn btn-glass mt-8 opacity-60">Not yet</button></div></Reveal>
      </div>
      <section className="mt-28 grid gap-14 md:grid-cols-2">
        <div><Words text="Install" className="text-4xl" /><ol className="mt-6">{["Open the zip you downloaded.", "Move Sun Client to Applications.", "Open it. If macOS stops you, go to System Settings, Privacy & Security, and click Open Anyway.", "Pick a version and press Play."].map((s, i) => <li key={s}><Reveal delay={i * 70} className="flex gap-5 border-b border-white/10 py-5"><span className="sora w-5 shrink-0 text-xl text-sun">{i + 1}</span><span className="text-lg leading-relaxed">{s}</span></Reveal></li>)}</ol></div>
        <div><Words text="You'll need" className="text-4xl" /><dl className="mt-6">{[["Mac", "Apple Silicon, M1 or newer"], ["Game", "Minecraft: Java Edition"], ["Memory", "8 GB is a good start"], ["Internet", "For the first setup"]].map(([k, v], i) => <Reveal key={k} delay={i * 70} className="flex justify-between gap-6 border-b border-white/10 py-5 text-lg"><dt className="text-haze">{k}</dt><dd className="text-right">{v}</dd></Reveal>)}</dl><Reveal><Link href="/faq" className="btn btn-glass mt-8">Install help</Link></Reveal></div>
      </section>
    </Page>);
}
