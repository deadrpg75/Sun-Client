package com.sunclient.launcher;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

/**
 * One launcher per data folder. The running launcher listens on a localhost port (written to launcher.port);
 * opening Sun Client again asks it to show its window and the new copy quits. Works the same on every platform
 * (on Windows re-running the .exe, on macOS `java -jar` twice or a second copy of the app).
 */
final class SingleInstance {
    private SingleInstance() {}

    private static File portFile(Paths paths) { return new File(paths.base, "launcher.port"); }

    /** True if a launcher was already running and got the message; then this copy should quit. */
    static boolean handOff(Paths paths, String open) {
        if (Boolean.getBoolean("sun.multi")) return false;
        try {
            File f = portFile(paths);
            if (!f.isFile()) return false;
            int port = Integer.parseInt(Installer.readFile(f).trim());
            Socket s = new Socket();
            try {
                s.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 250);      // a launcher that is open answers at once; Windows retries a closed port for long
                s.setSoTimeout(1500);
                OutputStream out = s.getOutputStream();
                out.write((open == null ? "sun-client show\n" : "sun-client open " + open.replace('\n', ' ') + "\n").getBytes(StandardCharsets.UTF_8));
                out.flush();
                BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                return "ok".equals(in.readLine());
            } finally {
                s.close();
            }
        } catch (Exception e) {
            return false;                       // nothing listening (stale file): start normally
        }
    }

    /** Listens for later copies: "show" (null), or "open" with what a desktop icon wants to start (Shortcuts). */
    static void listen(final Paths paths, final java.util.function.Consumer<String> onShow) {
        try {
            final ServerSocket server = new ServerSocket(0, 4, InetAddress.getLoopbackAddress());
            File f = portFile(paths);
            Writer w = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8);
            try { w.write(String.valueOf(server.getLocalPort())); } finally { w.close(); }
            f.deleteOnExit();                    // the next start has nobody to ask, so it doesn't wait for an answer
            Thread t = new Thread(new Runnable() {
                public void run() {
                    while (true) {
                        try {
                            Socket s = server.accept();
                            try {
                                s.setSoTimeout(1500);
                                BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                                String line = in.readLine();
                                boolean open = line != null && line.startsWith("sun-client open ");
                                if (open || "sun-client show".equals(line)) {
                                    s.getOutputStream().write("ok\n".getBytes(StandardCharsets.UTF_8));
                                    onShow.accept(open ? line.substring(16) : null);
                                }
                            } finally {
                                s.close();
                            }
                        } catch (IOException ignored) {}
                    }
                }
            }, "sun-single-instance");
            t.setDaemon(true);
            t.start();
        } catch (IOException ignored) {}
    }
}
