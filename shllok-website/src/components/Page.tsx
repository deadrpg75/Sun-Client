import { ReactNode } from "react";
import { Reveal, Words } from "./Reveal";
export default function Page({ title, lead, children }: { title: string; lead: string; children: ReactNode }) {
  return (
    <div className="sky-glow relative min-h-screen pb-28 pt-40 md:pt-48">
      <div className="wrap"><Words as="h1" text={title} className="text-[clamp(2.6rem,6.5vw,5rem)] leading-[1.04]" />
        <Reveal delay={350}><p className="mt-5 max-w-2xl text-lg leading-relaxed text-mist md:text-xl">{lead}</p></Reveal></div>
      <div className="wrap mt-14">{children}</div>
    </div>
  );
}
