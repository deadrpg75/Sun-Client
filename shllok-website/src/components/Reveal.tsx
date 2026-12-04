"use client";
import { CSSProperties, ElementType, ReactNode, useEffect, useRef } from "react";

function useSeen<T extends HTMLElement>() {
  const ref = useRef<T>(null);
  useEffect(() => {
    const el = ref.current!;
    const io = new IntersectionObserver(([e]) => { if (e.isIntersecting) { el.classList.add("in"); io.disconnect(); } }, { rootMargin: "0px 0px -8% 0px" });
    io.observe(el);
    return () => io.disconnect();
  }, []);
  return ref;
}
export function Reveal({ children, className = "", delay = 0, as }: { children: ReactNode; className?: string; delay?: number; as?: ElementType }) {
  const ref = useSeen<HTMLDivElement>();
  const T: ElementType = as || "div";
  return <T ref={ref} className={`rv ${className}`} style={{ "--d": `${delay}ms` } as CSSProperties}>{children}</T>;
}
/** Words focus in one after another. A "|" starts a second, lighter line. */
export function Words({ text, className = "", as = "h2", delay = 0 }: { text: string; className?: string; as?: ElementType; delay?: number }) {
  const ref = useSeen<HTMLElement>();
  const T = as;
  let i = 0;
  return (
    <T ref={ref} className={className} style={{ "--d": `${delay}ms` } as CSSProperties}>
      {text.split("|").map((line, l) => (
        <span key={l} className={l ? "block font-light" : "block font-semibold"}>
          {line.split(" ").map((w, k) => <span key={k}><span className="w" style={{ "--i": i++ } as CSSProperties}>{w}</span>{" "}</span>)}
        </span>
      ))}
    </T>
  );
}
