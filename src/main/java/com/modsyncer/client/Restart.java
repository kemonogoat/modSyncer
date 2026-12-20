package com.modsyncer.client;

import com.modsyncer.ModSyncer;

import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Relanza Minecraft con los mismos argumentos (Java 9+; en Java 8 solo se puede cerrar). */
public final class Restart {
    private Restart() {
    }

    public static boolean possible() {
        return args() != null;
    }

    private static List<String> args() {
        try {
            Class<?> ph = Class.forName("java.lang.ProcessHandle");
            Object cur = ph.getMethod("current").invoke(null);
            Object info = ph.getMethod("info").invoke(cur);
            Class<?> ic = Class.forName("java.lang.ProcessHandle$Info");
            Object cmd = ((java.util.Optional<?>) ic.getMethod("command").invoke(info)).orElse(null);
            Object a = ((java.util.Optional<?>) ic.getMethod("arguments").invoke(info)).orElse(null);
            if (cmd == null || a == null || ((String[]) a).length == 0) return null;
            List<String> out = new ArrayList<>();
            out.add((String) cmd);
            out.addAll(Arrays.asList((String[]) a));
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    /** address != null: entra solo a ese servidor al abrir (1.20+). */
    public static void launch(String address) {
        List<String> a = args();
        if (a == null) return;
        if (address != null) {
            for (int i = 0; i < a.size(); i++) {
                if (a.get(i).startsWith("--quickPlay")) {
                    a.remove(i);
                    if (i < a.size() && !a.get(i).startsWith("--")) a.remove(i);
                    i--;
                }
            }
            a.add("--quickPlayMultiplayer");
            a.add(address);
        }
        try {
            new ProcessBuilder(a).directory(new File(System.getProperty("user.dir"))).inheritIO().start();
        } catch (Exception e) {
            ModSyncer.warn("no pude relanzar Minecraft", e);
        }
    }

    public static long pid() {
        try {
            Class<?> ph = Class.forName("java.lang.ProcessHandle");
            Method m = ph.getMethod("pid");
            return (Long) m.invoke(ph.getMethod("current").invoke(null));
        } catch (Throwable t) {
            String n = java.lang.management.ManagementFactory.getRuntimeMXBean().getName();
            try {
                return Long.parseLong(n.substring(0, n.indexOf('@')));
            } catch (Exception e) {
                return -1;
            }
        }
    }
}
