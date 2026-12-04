import type { Metadata } from "next";
import Link from "next/link";
import Faq from "@/components/Faq";
import { Mark } from "@/components/Logo";
import Page from "@/components/Page";
import { Reveal, Words } from "@/components/Reveal";
import { DISCORD, REPO } from "@/lib/site";
export const metadata: Metadata = { title: "FAQ and community", description: "Install help, Mac warnings, versions and fair play." };
export default function P() {
  const live = DISCORD.startsWith("http");
  return <Page title="Good questions.|Short answers." lead="Help with installing, versions and playing fair.">
    <Reveal><Faq /></Reveal>
    <section id="community" className="glass relative mt-28 overflow-hidden p-8 text-center md:p-20"><div className="pointer-events-none absolute inset-x-0 -bottom-56 mx-auto h-96 w-[80%] rounded-full bg-coral/40 blur-3xl" /><div className="relative"><Reveal className="flex justify-center"><Mark size={80} /></Reveal><Words text="Find your people." className="mt-7 text-4xl md:text-6xl" /><p className="mx-auto mt-4 max-w-md text-lg text-mist">Ask for help, share a clip, or suggest a mod.</p>
      <div className="mt-8 flex flex-wrap justify-center gap-3">{live ? <Link href={DISCORD} className="btn btn-sun">Join our Discord</Link> : <span className="btn btn-sun opacity-70">Discord link coming soon</span>}<Link href={`https://github.com/${REPO}`} className="btn btn-glass">GitHub</Link></div></div></section>
  </Page>;
}
