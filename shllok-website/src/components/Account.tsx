"use client";
import Link from "next/link";
import { useState } from "react";
import { CAPES } from "@/data/capes";
import Cape from "./Cape";
import { useDemo } from "./useDemo";
export default function Account() {
  const [d, save] = useDemo();
  const [msg, setMsg] = useState("");
  if (!d.signedIn) return (
    <div className="glass rise mx-auto max-w-xl p-8 text-center md:p-12">
      <h2 className="text-3xl font-semibold">One account, site and client.</h2>
      <p className="mx-auto mt-4 max-w-md leading-relaxed text-mist">You'll use the same Google account you use on the launcher's Friends page. Same name, same friends, same capes.</p>
      <button disabled className="btn btn-glass mt-8 w-full opacity-70">Continue with Google</button>
      <p className="mt-2 text-sm text-haze">Google sign-in isn't connected yet.</p>
      <button onClick={() => save({ signedIn: true })} className="btn btn-sun mt-6 w-full">See a sample account</button>
    </div>);
  const owned = CAPES.filter((c) => c.starter || d.owned.includes(c.id)), cape = owned.find((c) => c.id === d.cape) || owned[0];
  return (
    <div className="rise grid gap-6 lg:grid-cols-[360px_1fr]">
      <aside className="glass h-fit p-7">
        <span className="chip">Sample account</span>
        <div className="my-7 flex justify-center [perspective:800px]"><Cape cape={cape} className="h-64 w-40 shadow-2xl [transform:rotateY(-16deg)]" /></div>
        <h2 className="text-3xl font-semibold">SunPlayer</h2>
        <dl className="mt-5 grid grid-cols-3 gap-3 text-center">{[["12", "Friends"], [String(owned.length), "Capes"], [cape.name, "Wearing"]].map(([v, k]) => <div key={k} className="flex flex-col-reverse rounded-2xl bg-white/5 px-1 py-3"><dt className="text-xs text-haze">{k}</dt><dd className="sora text-lg font-semibold">{v}</dd></div>)}</dl>
        <button onClick={() => save({ signedIn: false })} className="btn btn-glass mt-6 w-full">Leave sample</button>
      </aside>
      <section><h2 className="text-2xl font-semibold">Your capes</h2><p role="status" className="mt-2 min-h-6 text-sun">{msg}</p>
        <ul className="mt-2 grid grid-cols-2 gap-4 md:grid-cols-3 xl:grid-cols-4">{owned.map((c) => <li key={c.id}><button aria-pressed={cape.id === c.id} onClick={() => { save({ cape: c.id }); setMsg(`Wearing ${c.name}.`); }} className={`glass tilt w-full p-5 ${cape.id === c.id ? "!border-sun" : ""}`}><Cape cape={c} className="mx-auto h-32 w-20" /><span className="mt-4 block font-medium">{c.name}</span><span className="block text-sm text-haze">{cape.id === c.id ? "Wearing" : "Equip"}</span></button></li>)}
          <li><Link href="/store" className="glass tilt flex h-full min-h-40 items-center justify-center p-5 text-center text-mist">Find more capes</Link></li></ul></section>
    </div>);
}
