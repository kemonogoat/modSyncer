package com.modsyncer.server;

import com.modsyncer.Entry;
import com.modsyncer.ModSyncer;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.DefaultFileRegion;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

/**
 * Primer handler de cada conexión: si empieza con "MSYN " atiende la petición de modSyncer y quita el resto
 * del pipeline; si no, se quita a sí mismo y deja pasar los bytes a Minecraft tal cual. Solo usa API de
 * netty 4.0 (la de 1.7.10).
 */
public final class Sniffer extends ChannelInboundHandlerAdapter {
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final byte[] MAGIC = ModSyncer.MAGIC.getBytes(Charset.forName("US-ASCII"));
    private ByteBuf buf;
    private boolean mine;

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (!(msg instanceof ByteBuf)) {
            ctx.fireChannelRead(msg);
            return;
        }
        ByteBuf in = (ByteBuf) msg;
        if (buf == null) buf = Unpooled.buffer();
        buf.writeBytes(in);
        in.release();
        int n = Math.min(buf.readableBytes(), MAGIC.length);
        for (int i = 0; i < n; i++) {
            if (buf.getByte(buf.readerIndex() + i) != MAGIC[i]) {
                pass(ctx);
                return;
            }
        }
        if (buf.readableBytes() < MAGIC.length) return;
        if (!mine) {
            mine = true;
            List<String> others = new ArrayList<>(ctx.pipeline().toMap().keySet());
            for (String name : others) {
                if (ctx.pipeline().get(name) != this) {
                    try {
                        ctx.pipeline().remove(name);
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        int nl = buf.indexOf(buf.readerIndex(), buf.writerIndex(), (byte) '\n');
        if (nl < 0) {
            if (buf.readableBytes() > 1024) ctx.close();
            return;
        }
        String line = buf.toString(buf.readerIndex(), nl - buf.readerIndex(), UTF8).trim();
        buf.release();
        buf = null;
        final String req = line.substring(ModSyncer.MAGIC.length()).trim();
        Thread t = new Thread(() -> handle(ctx, req), "modSyncer-req");
        t.setDaemon(true);
        t.start();
    }

    private void pass(ChannelHandlerContext ctx) {
        ByteBuf b = buf;
        buf = null;
        ctx.pipeline().remove(this);
        ctx.fireChannelRead(b);
    }

    private static void handle(ChannelHandlerContext ctx, String req) {
        try {
            List<Entry> list = Manifest.get();
            if (req.equals("LIST")) {
                StringBuilder sb = new StringBuilder("MSYN1\n");
                for (Entry e : list) sb.append(e.wire()).append('\n');
                sb.append("END\n");
                ctx.writeAndFlush(text(sb.toString())).addListener(ChannelFutureListener.CLOSE);
                return;
            }
            if (req.startsWith("GET ")) {
                String[] p = req.substring(4).split(" ", 2);
                Entry e = p.length == 2 ? Manifest.find(p[0], p[1]) : null;
                if (e != null) {
                    File f = new File(Manifest.root, e.path);
                    RandomAccessFile raf = new RandomAccessFile(f, "r");
                    ctx.writeAndFlush(new DefaultFileRegion(raf.getChannel(), 0, raf.length())).addListener(ChannelFutureListener.CLOSE);
                    return;
                }
            }
        } catch (Throwable t) {
            ModSyncer.warn("petición " + req, t);
        }
        ctx.writeAndFlush(text("ERR\n")).addListener(ChannelFutureListener.CLOSE);
    }

    private static ByteBuf text(String s) {
        return Unpooled.copiedBuffer(s, UTF8);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        if (mine) ctx.close();
        else ctx.fireExceptionCaught(cause);
    }
}
