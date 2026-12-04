"use client";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { Mark, Wordmark } from "./Logo";
const LINKS = [["/features", "Features"], ["/store", "Cosmetics"], ["/changelog", "Changelog"], ["/faq", "FAQ"], ["/account", "Account"]];
export default function Nav() {
  const path = usePathname();
  const [open, setOpen] = useState(false);
  const btn = useRef<HTMLButtonElement>(null);
  useEffect(() => setOpen(false), [path]);
  useEffect(() => {
    if (!open) return;
    const k = (e: KeyboardEvent) => { if (e.key === "Escape") { setOpen(false); btn.current?.focus(); } };
    addEventListener("keydown", k);
    return () => removeEventListener("keydown", k);
  }, [open]);
  return (
    <header className="fixed inset-x-0 top-4 z-50 flex justify-center px-4">
      <nav aria-label="Main" className="relative w-full max-w-[940px]">
        <div className="glass-blur flex h-[60px] items-center justify-between rounded-full border border-white/20 bg-[#1a1428]/80 pl-5 pr-2 shadow-[inset_0_1px_0_#ffffff2e,0_18px_50px_-22px_#000]">
          <Link href="/" aria-label="Sun Client home" className="flex min-h-11 items-center text-[15px]"><span className="hidden min-[400px]:block"><Wordmark /></span><span className="min-[400px]:hidden"><Mark /></span></Link>
          <ul className="hidden items-center md:flex">
            {LINKS.map(([h, t]) => <li key={h}><Link href={h} aria-current={path === h ? "page" : undefined} className={`flex min-h-11 items-center rounded-full px-3.5 text-sm transition-colors hover:bg-white/10 ${path === h ? "text-sun" : "text-snow"}`}>{t}</Link></li>)}
          </ul>
          <div className="flex items-center gap-1.5">
            <Link href="/download" className="btn btn-sun !min-h-[44px] !px-5 !py-0 text-sm">Download</Link>
            <button ref={btn} onClick={() => setOpen(!open)} aria-expanded={open} aria-controls="menu" className="flex min-h-11 items-center gap-2 rounded-full px-3 text-sm hover:bg-white/10 md:hidden">
              <svg width="16" height="12" aria-hidden="true" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round"><path d={open ? "M3 1l10 10M13 1L3 11" : "M1 2h14M1 6h14M1 10h14"} /></svg>Menu
            </button>
          </div>
        </div>
        <ul id="menu" className={`glass-blur absolute inset-x-0 top-[70px] rounded-3xl border border-white/20 bg-[#1a1428] p-3 transition-all duration-300 md:hidden ${open ? "visible opacity-100" : "invisible -translate-y-3 opacity-0 blur-md"}`}>
          {LINKS.map(([h, t]) => <li key={h}><Link href={h} className="sora block rounded-2xl px-4 py-3.5 text-lg hover:bg-white/10">{t}</Link></li>)}
        </ul>
      </nav>
    </header>
  );
}
