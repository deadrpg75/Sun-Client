import { SITE } from "@/lib/site";
export default function sitemap() { return ["", "/features", "/download", "/store", "/account", "/changelog", "/faq"].map((p) => ({ url: SITE + p })); }
