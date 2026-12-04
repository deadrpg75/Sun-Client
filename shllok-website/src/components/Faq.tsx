import { FAQS } from "@/data/faq";
export default function Faq({ n }: { n?: number }) {
  return <div>{FAQS.slice(0, n).map(([q, a]) => <details key={q} className="border-b border-white/12 border-white/10"><summary className="flex min-h-16 list-none items-center justify-between gap-6 py-4 text-lg font-medium transition-colors hover:text-sun [&::-webkit-details-marker]:hidden">{q}<svg className="plus shrink-0 transition-transform duration-300" width="32" height="32" viewBox="0 0 32 32" aria-hidden="true"><circle cx="16" cy="16" r="16" fill="#fff" opacity=".1" /><path d="M16 10v12M10 16h12" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" /></svg></summary><p className="max-w-2xl pb-6 leading-relaxed text-mist">{a}</p></details>)}</div>;
}
