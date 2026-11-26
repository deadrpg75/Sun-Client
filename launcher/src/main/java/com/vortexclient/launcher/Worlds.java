package com.vortexclient.launcher;

import java.io.*;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Maps (worlds): unpacks a downloaded map .zip into saves/, finding the folder that holds level.dat. */
final class Worlds {
    private Worlds() {}

    static File unpack(File zip, File saves, String title) throws IOException {
        ZipFile z = new ZipFile(zip);
        try {
            // the level.dat that sits highest in the zip marks the world's root inside it
            String root = null;
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                String n = e.nextElement().getName().replace('\\', '/');
                if (n.equals("level.dat") || n.endsWith("/level.dat")) {
                    String r = n.substring(0, n.length() - "level.dat".length());
                    if (root == null || r.length() < root.length()) root = r;
                }
            }
            if (root == null) throw new IOException("This download has no level.dat, so it isn't a Minecraft map");
            String name = title.replaceAll("[^A-Za-z0-9 _.-]", "").trim();
            if (name.isEmpty()) name = "Map";
            File dest = new File(saves, name);
            for (int i = 2; dest.exists(); i++) dest = new File(saves, name + " " + i);
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                ZipEntry en = e.nextElement();
                String n = en.getName().replace('\\', '/');
                if (!n.startsWith(root) || en.isDirectory()) continue;
                File out = Modrinth.safeChild(dest, n.substring(root.length()));
                out.getParentFile().mkdirs();
                InputStream in = z.getInputStream(en);
                OutputStream os = new FileOutputStream(out);
                try { Http.copy(in, os); } finally { in.close(); os.close(); }
            }
            return dest;
        } finally {
            z.close();
        }
    }
}
