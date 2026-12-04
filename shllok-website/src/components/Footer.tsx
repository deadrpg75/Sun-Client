import Link from "next/link";
import { DISCLAIMER, DISCORD, REPO } from "@/lib/site";
import { Wordmark } from "./Logo";
export default function Footer() {
  const c = "inline-flex min-h-11 items-center text-mist hover:text-sun transition-colors";
  return (
    <footer className="relative z-10 border-t border-white/10 bg-ink">
      <div className="wrap flex flex-col gap-8 py-12 md:flex-row md:items-start md:justify-between">
        <div><Wordmark className="text-lg" /><p className="mt-3 text-haze">The Sun always comes before the moon.</p></div>
        <ul className="grid grid-cols-2 gap-x-10 sm:grid-cols-4">
          {[["/features", "Features"], ["/download", "Download"], ["/store", "Cosmetics"], ["/account", "Account"], ["/changelog", "Changelog"], ["/faq", "FAQ"], [DISCORD, "Discord"], [`https://github.com/${REPO}`, "GitHub"]].map(([h, t]) => <li key={t}><Link className={c} href={h}>{t}</Link></li>)}
        </ul>
      </div>
      <p className="wrap border-t border-white/10 py-6 text-sm text-haze">{DISCLAIMER}</p>
    </footer>
  );
}
