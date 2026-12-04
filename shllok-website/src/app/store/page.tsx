import type { Metadata } from "next";
import Page from "@/components/Page";
import Store from "@/components/Store";
export const metadata: Metadata = { title: "Cosmetics", description: "Free Sun Client capes. No payments." };
export default function P() { return <Page title="Wear the light.|Always free." lead="Pick a cape and claim it. There's nothing to buy."><Store /></Page>; }
