import { useId } from "react";
/** The Sun Client horizon mark: a setting sun on its line, as in the launcher and in game. */
export function Mark({ size = 34 }: { size?: number }) {
  const id = useId(); // unique: a gradient inside a hidden copy of the logo would not paint
  return (
    <svg width={size} height={size * 0.62} viewBox="0 0 100 62" aria-hidden="true">
      <defs><radialGradient id={id} cx=".5" cy=".95" r=".9"><stop offset="0" stopColor="#ffd27a" /><stop offset="1" stopColor="#ff7a5a" /></radialGradient></defs>
      <path d="M18 36a32 32 0 0 1 64 0Z" fill={`url(#${id})`} />
      <rect x="1" y="36.5" width="98" height="4" rx="2" fill="#fff" />
      <rect x="20" y="46" width="60" height="4" rx="2" fill="#ff9e6b" opacity=".85" />
      <rect x="35" y="55" width="30" height="4" rx="2" fill="#ff7a5a" opacity=".6" />
    </svg>
  );
}
export function Wordmark({ className = "" }: { className?: string }) {
  return <span className={`sora inline-flex items-center gap-2.5 !tracking-normal ${className}`}><Mark /><span className="whitespace-nowrap"><b className="font-semibold">SUN</b> <span className="font-light">CLIENT</span></span></span>;
}
