"use client";
import { useEffect, useState } from "react";
/** Look-and-feel only: kept in this browser until the real Sun Client account system is connected. */
export type Demo = { signedIn: boolean; owned: string[]; cape: string };
const KEY = "sun-demo", START: Demo = { signedIn: false, owned: [], cape: "dawn" };
export function useDemo() {
  const [d, set] = useState<Demo>(START);
  useEffect(() => { try { set({ ...START, ...JSON.parse(localStorage.getItem(KEY) || "{}") }); } catch {} }, []);
  const save = (n: Partial<Demo>) => set((o) => { const v = { ...o, ...n }; try { localStorage.setItem(KEY, JSON.stringify(v)); } catch {} return v; });
  return [d, save] as const;
}
