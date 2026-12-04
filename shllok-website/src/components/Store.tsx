"use client";
import Link from "next/link";
import { useState } from "react";
import { CAPES, INCLUDED } from "@/data/capes";
import Cape from "./Cape";
import { Reveal, Words } from "./Reveal";
import { useDemo } from "./useDemo";
export default function Store() {
  const [d, save] = useDemo();
  const [f, setF] = useState("All"), [msg, setMsg] = useState("");
  const list = CAPES.filter((c) => f === "All" || (f === "Starter") === !!c.starter);
  return (
    <>
      <div className="flex flex-wrap items-center gap-4"><div className="seg" role="group" aria-label="Show capes">{["All", "New", "Starter"].map((x) => <button key={x} aria-pressed={f === x} onClick={() => setF(x)}>{x}</button>)}</div>
        <span className="chip">Preview: claims stay in this browser for now</span></div>
      <p role="status" className="mt-4 min-h-6 text-sun">{msg}</p>
      <div className="mt-2 grid gap-5 sm:grid-cols-2 lg:grid-cols-4">
        {list.map((c, i) => { const own = c.starter || (d.signedIn && d.owned.includes(c.id)); return (
          <Reveal key={c.id} delay={(i % 4) * 70}><article className="glass tilt group flex h-full flex-col overflow-hidden">
            <div className="flex h-64 items-center justify-center [perspective:800px]" style={{ background: `radial-gradient(circle at 50% 55%, ${c.b}66, transparent 68%)` }}>
              <Cape cape={c} className="h-48 w-[120px] shadow-2xl transition-transform duration-700 ease-sun [transform:rotateY(-18deg)] group-hover:[transform:rotateY(14deg)_rotateX(6deg)]" /></div>
            <div className="flex flex-1 flex-col p-5 pt-2"><div className="flex items-center justify-between gap-2"><h2 className="text-xl font-semibold">{c.name}</h2><span className="chip">{c.rarity}</span></div>
              <p className="mb-5 mt-2 text-mist">{c.about}</p>
              {own ? <p className="mt-auto flex min-h-[50px] items-center justify-center rounded-full border border-white/15 text-sun">Yours</p>
                : d.signedIn ? <button className="btn btn-sun mt-auto w-full" onClick={() => { save({ owned: [...d.owned, c.id] }); setMsg(`${c.name} is yours. Equip it on the Account page.`); }}>Claim for free<span className="sr-only">: {c.name}</span></button>
                : <Link href="/account" className="btn btn-glass mt-auto w-full">Sign in to claim<span className="sr-only"> {c.name}</span></Link>}</div>
          </article></Reveal>); })}
      </div>
      <Words text="Already in the client.|Nothing to claim." className="mt-28 text-4xl leading-tight md:text-5xl" />
      <div className="mt-8 grid gap-x-8 sm:grid-cols-2 lg:grid-cols-3">{INCLUDED.map(([n, k, a], i) => <Reveal key={n} delay={(i % 3) * 60} className="flex items-baseline justify-between gap-4 border-b border-white/10 py-4"><p><b className="font-semibold">{n}.</b> <span className="text-mist">{a}</span></p><span className="text-sm text-haze">{k}</span></Reveal>)}</div>
    </>
  );
}
