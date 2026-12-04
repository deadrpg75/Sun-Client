export const SITE = process.env.NEXT_PUBLIC_SITE_URL || "http://localhost:4310";
const invite = process.env.NEXT_PUBLIC_DISCORD_INVITE || "DISCORD_INVITE_HERE";
/** Until the real invite is set, Discord buttons lead to the community section instead of a dead link. */
export const DISCORD = invite.startsWith("http") ? invite : "/faq#community";
export const REPO = process.env.GITHUB_REPO || "deadrpg75/Sun-Client";
export const DISCLAIMER = "Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.";
