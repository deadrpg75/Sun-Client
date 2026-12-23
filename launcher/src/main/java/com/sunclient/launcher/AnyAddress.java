package com.sunclient.launcher;

import java.io.IOException;
import java.net.*;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocketFactory;

/**
 * Java connects only to the first address of a server. Some networks refuse one of a server's addresses while the others
 * work, so an address that failed goes to the back of the line for ten minutes and the next try uses another one.
 * Certificates and host names are checked by Java's own TLS code as always: only the choice of address is ours.
 */
final class AnyAddress extends SSLSocketFactory {
    static final AnyAddress FACTORY = new AnyAddress((SSLSocketFactory) SSLSocketFactory.getDefault());
    private static final Map<InetAddress, Long> FAILED = new ConcurrentHashMap<InetAddress, Long>();

    private final SSLSocketFactory tls;

    private AnyAddress(SSLSocketFactory tls) { this.tls = tls; }

    /** For every https connection of the launcher. */
    static void install() { HttpsURLConnection.setDefaultSSLSocketFactory(FACTORY); }

    /** True when the server has an address that hasn't just failed. */
    static boolean another(String host) {
        try { for (InetAddress a : InetAddress.getAllByName(host)) if (!failed(a)) return true; } catch (IOException ignored) {}
        return false;
    }

    private static boolean failed(InetAddress a) {
        Long at = FAILED.get(a);
        return at != null && System.currentTimeMillis() - at < 600000;
    }

    /** A plain socket; HttpsURLConnection puts TLS on top of it once it is connected. */
    @Override public Socket createSocket() {
        return new Socket() {
            @Override public void connect(SocketAddress to) throws IOException { connect(to, 0); }

            @Override public void connect(SocketAddress to, int timeout) throws IOException {
                InetSocketAddress want = (InetSocketAddress) to;
                InetAddress pick = want.getAddress();
                if (pick == null) throw new UnknownHostException(want.getHostString());
                if (failed(pick)) for (InetAddress a : InetAddress.getAllByName(want.getHostString())) if (!failed(a)) { pick = a; break; }
                try {
                    super.connect(new InetSocketAddress(pick, want.getPort()), timeout);
                    FAILED.remove(pick);
                } catch (IOException e) {
                    FAILED.put(pick, System.currentTimeMillis());
                    ConnectException c = new ConnectException(want.getHostString() + ": " + e.getMessage());
                    c.initCause(e);
                    throw c;
                }
            }
        };
    }

    @Override public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws IOException { return tls.createSocket(s, host, port, autoClose); }
    @Override public Socket createSocket(String host, int port) throws IOException { return tls.createSocket(host, port); }
    @Override public Socket createSocket(String host, int port, InetAddress local, int localPort) throws IOException { return tls.createSocket(host, port, local, localPort); }
    @Override public Socket createSocket(InetAddress host, int port) throws IOException { return tls.createSocket(host, port); }
    @Override public Socket createSocket(InetAddress host, int port, InetAddress local, int localPort) throws IOException { return tls.createSocket(host, port, local, localPort); }
    @Override public String[] getDefaultCipherSuites() { return tls.getDefaultCipherSuites(); }
    @Override public String[] getSupportedCipherSuites() { return tls.getSupportedCipherSuites(); }
}
