import type { Metadata } from "next";
import Account from "@/components/Account";
import Page from "@/components/Page";
export const metadata: Metadata = { title: "Account", description: "Your Sun Client account and capes." };
export default function P() { return <Page title="Your place|in the sun." lead="Your name, your friends and what you wear."><Account /></Page>; }
