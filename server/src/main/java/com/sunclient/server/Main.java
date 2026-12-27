package com.sunclient.server;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.buffer.Unpooled;
import io.netty.channel.*;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.*;
import io.netty.handler.codec.http.websocketx.*;
import io.netty.handler.timeout.*;
import io.netty.util.AttributeKey;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

/** The SunNet server: /v1/ws (players), /health (anyone), /metrics (this machine only). HTTPS is Caddy's job, in front. */
public final class Main implements AutoCloseable {
    private static final AttributeKey<Conn> CONN = AttributeKey.valueOf("conn");
    private static final AttributeKey<String> ADDRESS = AttributeKey.valueOf("address");

    final Hub hub;
    final int port;
    private final Db db;
    private final EventLoopGroup group = new MultiThreadIoEventLoopGroup(NioIoHandler.newFactory());
    private final Channel server;

    public static void main(String[] a) throws Exception {
        Config c = new Config();
        Main m = new Main(c);
        Runtime.getRuntime().addShutdownHook(new Thread(m::close));
        Hub.log("SunNet is listening on " + c.host + ":" + m.port + ", up to " + c.maxOnline + " connections");
    }

    Main(Config c) throws Exception {
        db = new Db(c);
        hub = new Hub(c, db);
        server = new ServerBootstrap().group(group).channel(NioServerSocketChannel.class)
                .option(ChannelOption.SO_BACKLOG, 1024)
                .childOption(ChannelOption.TCP_NODELAY, true)
                .childOption(ChannelOption.WRITE_BUFFER_WATER_MARK, new WriteBufferWaterMark(16 << 10, 64 << 10))
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override protected void initChannel(SocketChannel ch) {
                        ch.pipeline().addLast(new IdleStateHandler(75, 0, 0), new HttpServerCodec(), new HttpObjectAggregator(8192), new Front(),
                                new WebSocketServerProtocolHandler(WebSocketServerProtocolConfig.newBuilder().websocketPath("/v1/ws").maxFramePayloadLength(16 << 10).build()),
                                new Socket());
                    }
                }).bind(c.host, c.port).sync().channel();
        port = ((InetSocketAddress) server.localAddress()).getPort();
    }

    @Override public void close() {
        server.close().awaitUninterruptibly();
        hub.stop();
        group.shutdownGracefully(0, 2, java.util.concurrent.TimeUnit.SECONDS).awaitUninterruptibly();
        db.close();
    }

    /** Plain HTTP requests, and who is really connecting when Caddy passes them on. */
    private final class Front extends SimpleChannelInboundHandler<FullHttpRequest> {
        Front() { super(false); }

        @Override protected void channelRead0(ChannelHandlerContext ctx, FullHttpRequest r) {
            java.net.InetAddress from = ((InetSocketAddress) ctx.channel().remoteAddress()).getAddress();
            String forwarded = r.headers().get("X-Forwarded-For");
            // only believed from this machine; the last entry is the one Caddy added
            String address = from.isLoopbackAddress() && forwarded != null ? forwarded.substring(forwarded.lastIndexOf(',') + 1).trim() : from.getHostAddress();
            ctx.channel().attr(ADDRESS).set(address);
            if (r.uri().equals("/v1/ws")) { ctx.fireChannelRead(r); return; }
            boolean metrics = r.uri().equals("/metrics") && from.isLoopbackAddress() && forwarded == null;
            String body = r.uri().equals("/health") ? "{\"ok\":true}" : metrics ? hub.metrics().toString() : null;
            r.release();
            FullHttpResponse out = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, body == null ? HttpResponseStatus.NOT_FOUND : HttpResponseStatus.OK,
                    Unpooled.copiedBuffer(body == null ? "" : body, StandardCharsets.UTF_8));
            out.headers().set(HttpHeaderNames.CONTENT_TYPE, "application/json").set(HttpHeaderNames.CONTENT_LENGTH, out.content().readableBytes());
            ctx.writeAndFlush(out).addListener(ChannelFutureListener.CLOSE);
        }
    }

    private final class Socket extends SimpleChannelInboundHandler<TextWebSocketFrame> {
        @Override public void userEventTriggered(ChannelHandlerContext ctx, Object e) {
            if (e instanceof WebSocketServerProtocolHandler.HandshakeComplete) {
                Conn c = new Conn(ctx.channel(), ctx.channel().attr(ADDRESS).get(), hub);
                if (!hub.opened(c)) { c.close("too many connections from your network"); return; }
                ctx.channel().attr(CONN).set(c);
                // on a clock, not when idle: someone who only listens must answer pings too, or they'd count as gone
                ctx.executor().scheduleAtFixedRate(() -> { if (ctx.channel().isActive()) ctx.writeAndFlush(new PingWebSocketFrame()); else throw new java.util.concurrent.CancellationException(); }, 25, 25, java.util.concurrent.TimeUnit.SECONDS);
                ctx.executor().schedule(() -> { if (c.stage == Conn.Stage.NEW) ctx.close(); }, 15, java.util.concurrent.TimeUnit.SECONDS);
            } else if (e instanceof IdleStateEvent) ctx.close();
        }

        @Override protected void channelRead0(ChannelHandlerContext ctx, TextWebSocketFrame f) {
            Conn c = ctx.channel().attr(CONN).get();
            if (c != null) c.received(f.text());
        }

        @Override public void channelInactive(ChannelHandlerContext ctx) {
            Conn c = ctx.channel().attr(CONN).get();
            if (c != null) hub.closed(c);
        }

        @Override public void exceptionCaught(ChannelHandlerContext ctx, Throwable t) { ctx.close(); }
    }
}
