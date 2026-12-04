import { REPO } from "./site";
export type Release = { version: string; date: string; file: string; url: string; sizeMB: number; page: string };
type Asset = { name: string; browser_download_url: string; size: number };
type Gh = { tag_name: string; draft: boolean; prerelease: boolean; published_at: string; html_url: string; assets: Asset[] };

/** Newest published release that has a Mac file. Checked again every 10 minutes. */
export async function latestMac(): Promise<Release | null> {
  try {
    const token = process.env.GITHUB_TOKEN;
    const r = await fetch(`https://api.github.com/repos/${REPO}/releases?per_page=20`, {
      headers: { Accept: "application/vnd.github+json", ...(token ? { Authorization: `Bearer ${token}` } : {}) },
      next: { revalidate: 600 },
    });
    if (!r.ok) return null;
    const list = ((await r.json()) as Gh[]).filter((x) => !x.draft && !x.prerelease).sort((a, b) => b.published_at.localeCompare(a.published_at));
    for (const rel of list) {
      const a = rel.assets.find((x) => /mac.*\.(zip|dmg|pkg)$/i.test(x.name));
      if (a) return { version: rel.tag_name.replace(/^v/, ""), date: rel.published_at, file: a.name, url: a.browser_download_url, sizeMB: Math.round(a.size / 1e6), page: rel.html_url };
    }
  } catch {}
  return null;
}
