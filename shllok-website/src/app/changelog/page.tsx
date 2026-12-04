import type { Metadata } from "next";
import Page from "@/components/Page";
import { Reveal } from "@/components/Reveal";
import { CHANGES } from "@/data/changelog";
export const metadata: Metadata = { title: "Changelog", description: "What's new in Sun Client." };
export default function P() {
  return <Page title="A little brighter|every day." lead="What changed, newest first.">
    <ol>{CHANGES.map((c) => <li key={c.date} className="grid gap-4 border-t border-white/12 border-white/10 py-12 md:grid-cols-[240px_1fr]"><Reveal><time dateTime={c.date} className="block text-mist md:sticky md:top-32">{new Date(c.date).toLocaleDateString("en-GB", { day: "numeric", month: "long", year: "numeric", timeZone: "UTC" })}{c.version && <span className="chip ml-3 md:ml-0 md:mt-3 md:flex md:w-fit">{c.version}</span>}</time></Reveal><div><Reveal><h2 className="text-3xl font-semibold">{c.title}</h2></Reveal><ul className="mt-5 space-y-3">{c.items.map((x, i) => <Reveal as="li" key={x} delay={i * 50} className="flex gap-4 text-lg leading-relaxed text-mist"><span aria-hidden="true" className="mt-3 h-1.5 w-1.5 shrink-0 rounded-full bg-coral" />{x}</Reveal>)}</ul></div></li>)}</ol>
  </Page>;
}
