import type { Metadata, Viewport } from "next";
import localFont from "next/font/local";
import Footer from "@/components/Footer";
import Nav from "@/components/Nav";
import Smooth from "@/components/Smooth";
import { SITE } from "@/lib/site";
import "./globals.css";
const sora = localFont({ variable: "--ff-sora", src: [{ path: "../../public/fonts/Sora-Light.ttf", weight: "300" }, { path: "../../public/fonts/Sora-Regular.ttf", weight: "400" }, { path: "../../public/fonts/Sora-SemiBold.ttf", weight: "600" }] });
const inter = localFont({ variable: "--ff-inter", src: [{ path: "../../public/fonts/Inter-Regular.ttf", weight: "400" }, { path: "../../public/fonts/Inter-Medium.ttf", weight: "500" }, { path: "../../public/fonts/Inter-SemiBold.ttf", weight: "600" }] });
const description = "A PvP-focused client for macOS on Apple Silicon. 1.8.9, 1.21.11 and 26.3, with Skybeat, a HUD editor, a 3D lobby and free capes.";
export const metadata: Metadata = {
  metadataBase: new URL(SITE), title: { default: "Sun Client | Golden hour, every game", template: "%s | Sun Client" }, description,
  openGraph: { type: "website", siteName: "Sun Client", description }, twitter: { card: "summary_large_image" },
};
export const viewport: Viewport = { themeColor: "#0c1630" };
export default function Root({ children }: { children: React.ReactNode }) {
  return (
    <html lang="en" className={`${sora.variable} ${inter.variable}`} suppressHydrationWarning>
      <body>
        <noscript><style>{`.rv,.w{opacity:1!important;filter:none!important;transform:none!important}.film{display:none!important}.film-flat{display:block!important}`}</style></noscript>
        <a href="#main" className="btn btn-sun fixed left-4 top-[-90px] z-[60] focus:top-4">Skip to content</a>
        <Smooth /><Nav /><main id="main">{children}</main><Footer />
      </body>
    </html>
  );
}
