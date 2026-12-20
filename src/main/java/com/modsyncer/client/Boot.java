package com.modsyncer.client;

import com.modsyncer.Env;
import com.modsyncer.ModSyncer;

import java.io.File;
import java.net.InetSocketAddress;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Al arrancar el juego (antes de la pantalla de título): mira los servidores de Multijugador que tienen
 * modSyncer y, si a alguno le faltan mods, abre una ventana propia (otro proceso Java, así no choca con la
 * ventana de Minecraft en ninguna versión) para elegir y descargar. Sirve igual en 1.7.10 que en la última.
 */
public final class Boot {
    private Boot() {
    }

    public static void run(File game) {
        List<String[]> servers = Nbt.servers(game);
        if (servers.size() > 30) servers = servers.subList(0, 30);
        if (servers.isEmpty()) return;
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(8, servers.size()), r -> {
            Thread t = new Thread(r, "modSyncer-check");
            t.setDaemon(true);
            return t;
        });
        List<Future<String[]>> fs = new ArrayList<>();
        for (final String[] s : servers) {
            fs.add(pool.submit(() -> {
                InetSocketAddress a = Addr.resolve(s[1]);
                Syncer.Plan p = Syncer.plan(game, Syncer.list(a, 1500));
                return Syncer.needsAction(game, s[1], p) ? s : null;
            }));
        }
        List<String[]> todo = new ArrayList<>();
        long end = System.currentTimeMillis() + 5000;
        for (Future<String[]> f : fs) {
            try {
                String[] r = f.get(Math.max(1, end - System.currentTimeMillis()), TimeUnit.MILLISECONDS);
                if (r != null) todo.add(r);
            } catch (Exception ignored) {
            }
        }
        pool.shutdownNow();
        if (todo.isEmpty()) return;
        File jar = ownJar(game);
        if (jar == null) {
            ModSyncer.log("hay mods para descargar pero no encuentro mi jar para abrir la ventana");
            return;
        }
        boolean win = System.getProperty("os.name", "").toLowerCase().contains("win");
        File java = new File(new File(System.getProperty("java.home"), "bin"), win ? "javaw.exe" : "java");
        List<String> cmd = new ArrayList<>();
        cmd.add(java.getPath());
        cmd.add("-Xmx128m");
        cmd.add("-Djava.awt.headless=false");
        cmd.add("-cp");
        cmd.add(jar.getPath());
        cmd.add("com.modsyncer.ui.Dialog");
        cmd.add(game.getAbsolutePath());
        cmd.add(Restart.possible() ? "1" : "0");
        cmd.add(String.valueOf(Restart.pid()));
        for (String[] s : todo) {
            cmd.add(s[0]);
            cmd.add(s[1]);
        }
        try {
            ModSyncer.log("abriendo la ventana de descarga para " + todo.size() + " servidor(es)");
            int code = new ProcessBuilder(cmd).inheritIO().start().waitFor();
            if (code == 2) {
                Restart.launch(null);
                Env.exit();
            } else if (code == 3) {
                Env.exit();
            }
        } catch (Exception e) {
            ModSyncer.warn("no pude abrir la ventana", e);
        }
    }

    static File ownJar(File game) {
        try {
            URL u = Boot.class.getProtectionDomain().getCodeSource().getLocation();
            if (u != null && "file".equals(u.getProtocol())) {
                File f = new File(u.toURI());
                if (f.isFile()) return f;
            }
        } catch (Throwable ignored) {
        }
        File[] fs = new File(game, "mods").listFiles((d, n) -> n.endsWith(".jar"));
        if (fs == null) return null;
        for (File f : fs) if (f.getName().toLowerCase().contains("modsyncer")) return f;
        for (File f : fs) if (ModIds.of(f).contains(ModSyncer.ID)) return f;
        return null;
    }
}
