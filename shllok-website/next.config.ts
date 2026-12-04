import type { NextConfig } from "next";
import path from "path";
const config: NextConfig = { turbopack: { root: path.resolve(".") }, images: { formats: ["image/avif", "image/webp"] }, devIndicators: false };
export default config;
