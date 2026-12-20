package com.modsyncer;

import com.modsyncer.client.Boot;
import com.modsyncer.server.Inject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;

/**
 * modSyncer: el servidor sirve, por su mismo puerto, los mods y resourcepacks que los clientes necesitan;
 * el cliente los descarga. Un solo jar para Forge, NeoForge, Fabric y Quilt, de 1.7.10 a las más recientes:
 * no toca clases de Minecraft (salvo el atajo opcional de NeoForge 1.21.x), solo netty y Java 8.
 * Protocolo: una conexión por petición, empieza con "MSYN ".
 */
public final class ModSyncer {
    public static final String ID = "modsyncer";
    public static final String VERSION = "2.0.0";
    /** Primeros bytes de una petición. Un handshake de Minecraft nunca empieza así (el 2.º byte sería 0x00). */
    public static final String MAGIC = "MSYN ";
    private static boolean started;

    private ModSyncer() {
    }

    public static synchronized void start(String loader) {
        if (started) return;
        started = true;
        try {
            File game = Env.gameDir();
            if (Env.isClient()) {
                log("cliente (" + loader + "), carpeta " + game);
                Boot.run(game);
            } else {
                log("servidor (" + loader + "), carpeta " + game);
                Inject.start(game);
            }
        } catch (Throwable t) {
            warn("no pude iniciar", t);
        }
    }

    public static void log(String s) {
        System.out.println("[modSyncer] " + s);
    }

    public static void warn(String s, Throwable t) {
        System.out.println("[modSyncer] " + s + (t != null ? ": " + t : ""));
    }

    public static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x & 0xff));
        return sb.toString();
    }

    public static String sha1(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            return hex(md.digest());
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }
}
