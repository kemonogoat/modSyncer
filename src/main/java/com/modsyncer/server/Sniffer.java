package com.modsyncer.server;

import com.modsyncer.Entry;
import com.modsyncer.ModSyncer;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.DefaultFileRegion;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Primer handler de cada conexión: si empieza con "MSYN " atiende la petición de modSyncer y quita el resto
 * del pipeline; si no, se quita a sí mismo y deja pasar los bytes a Minecraft tal cual.
 */
public final class Sniffer extends ChannelInboundHandlerAdapter {
    private ByteBuf buf;
    private boolean mine;

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (!(msg instanceof ByteBuf in)) {
            ctx.fireChannelRead(msg);
            return;
        }
        if (buf == null) buf = ctx.alloc().buffer();
        buf.writeBytes(in);
        in.release();
        byte[] magic = ModSyncer.MAGIC.getBytes(StandardCharsets.US_ASCII);
        int n = Math.min(buf.readableBytes(), magic.length);
        for (int i = 0; i < n; i++) {
            if (buf.getByte(buf.readerIndex() + i) != magic[i]) {
                pass(ctx);
                return;
            }
        }
        if (buf.readableBytes() < magic.length) return;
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
        String line = buf.toString(buf.readerIndex(), nl - buf.readerIndex(), StandardCharsets.UTF_8).trim();
        buf.release();
        buf = null;
        handle(ctx, line.substring(ModSyncer.MAGIC.length()).trim());
    }

    private void pass(ChannelHandlerContext ctx) {
        ByteBuf b = buf;
        buf = null;
        ctx.pipeline().remove(this);
        ctx.fireChannelRead(b);
    }

    private static void handle(ChannelHandlerContext ctx, String req) {
        CompletableFuture.supplyAsync(Manifest::get).whenComplete((list, err) -> {
            if (err != null || list == null) {
                ctx.writeAndFlush(text("ERR\n")).addListener(ChannelFutureListener.CLOSE);
                return;
            }
            if (req.equals("LIST")) {
                StringBuilder sb = new StringBuilder("MSYN1\n");
                for (Entry e : list) sb.append(e.wire()).append('\n');
                sb.append("END\n");
                ctx.writeAndFlush(text(sb.toString())).addListener(ChannelFutureListener.CLOSE);
            } else if (req.startsWith("GET ")) {
                String[] p = req.substring(4).split(" ", 2);
                Entry e = p.length == 2 ? Manifest.find(p[0], p[1]) : null;
                if (e == null) {
                    ctx.writeAndFlush(text("ERR\n")).addListener(ChannelFutureListener.CLOSE);
                    return;
                }
                java.io.File f = Manifest.root().resolve(e.path()).toFile();
                ctx.writeAndFlush(new DefaultFileRegion(f, 0, f.length())).addListener(ChannelFutureListener.CLOSE);
            } else {
                ctx.writeAndFlush(text("ERR\n")).addListener(ChannelFutureListener.CLOSE);
            }
        });
    }

    private static ByteBuf text(String s) {
        return Unpooled.copiedBuffer(s, StandardCharsets.UTF_8);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        if (mine) ctx.close();
        else ctx.fireExceptionCaught(cause);
    }
}
