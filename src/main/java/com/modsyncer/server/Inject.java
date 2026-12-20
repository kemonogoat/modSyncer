package com.modsyncer.server;

import com.modsyncer.Env;
import com.modsyncer.ModSyncer;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.socket.ServerSocketChannel;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Se cuelga del socket del servidor sin conocer nombres de Minecraft: busca, por tipos, la lista de
 * ChannelFuture del listener de red y pone un handler delante del que acepta conexiones. Ese handler
 * mete Sniffer como primer handler de cada conexión nueva.
 */
public final class Inject {
    private static final Map<Channel, Boolean> DONE = new IdentityHashMap<>();

    private Inject() {
    }

    public static void start(File game) {
        Manifest.root = game;
        Thread t = new Thread(() -> {
            long t0 = System.currentTimeMillis();
            while (System.currentTimeMillis() - t0 < 30 * 60_000L) {
                try {
                    Object server = Env.server();
                    if (server != null) {
                        List<Channel> chans = channels(server);
                        if (!chans.isEmpty() && hook(chans) > 0) {
                            ModSyncer.log("sirviendo mods por el puerto del juego");
                            return;
                        }
                    }
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    return;
                } catch (Throwable e) {
                    ModSyncer.warn("buscando el socket del servidor", e);
                    try {
                        Thread.sleep(2000);
                    } catch (InterruptedException ie) {
                        return;
                    }
                }
            }
            ModSyncer.log("no encontré el socket del servidor; modSyncer no sirve archivos");
        }, "modSyncer-inject");
        t.setDaemon(true);
        t.start();
    }

    private static List<Field> fields(Class<?> c) {
        List<Field> out = new ArrayList<>();
        for (; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) if (!Modifier.isStatic(f.getModifiers()) && !f.getType().isPrimitive()) out.add(f);
        }
        return out;
    }

    private static Object get(Field f, Object o) {
        try {
            f.setAccessible(true);
            return f.get(o);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Canales de escucha TCP del servidor (dos niveles: server → listener → lista de ChannelFuture). */
    static List<Channel> channels(Object server) {
        List<Channel> out = new ArrayList<>();
        for (Field f : fields(server.getClass())) {
            Object v = get(f, server);
            if (v == null || v.getClass().getName().startsWith("java.")) continue;
            for (Field g : fields(v.getClass())) {
                if (!Collection.class.isAssignableFrom(g.getType())) continue;
                Object l = get(g, v);
                if (!(l instanceof Collection)) continue;
                Object[] items;
                try {
                    items = ((Collection<?>) l).toArray();
                } catch (Throwable t) {
                    continue;
                }
                for (Object it : items) {
                    if (it instanceof ChannelFuture) {
                        Channel ch = ((ChannelFuture) it).channel();
                        if (ch instanceof ServerSocketChannel && !out.contains(ch)) out.add(ch);
                    }
                }
            }
            if (!out.isEmpty()) return out;
        }
        return out;
    }

    private static synchronized int hook(List<Channel> chans) {
        int n = 0;
        for (Channel ch : chans) {
            if (DONE.containsKey(ch)) {
                n++;
                continue;
            }
            try {
                ch.pipeline().addFirst("modsyncer-accept", new Acceptor());
                DONE.put(ch, true);
                n++;
            } catch (Throwable t) {
                ModSyncer.warn("no pude engancharme a " + ch, t);
            }
        }
        return n;
    }

    @ChannelHandler.Sharable
    static final class Acceptor extends ChannelInboundHandlerAdapter {
        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
            if (msg instanceof Channel) {
                try {
                    ((Channel) msg).pipeline().addFirst("modsyncer", new Sniffer());
                } catch (Throwable ignored) {
                }
            }
            ctx.fireChannelRead(msg);
        }
    }
}
