package com.modsyncer.server;

import com.modsyncer.Entry;
import com.modsyncer.ModSyncer;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lista de archivos para los clientes. La escribe mc-server-tool en modsyncer/manifest.txt
 * (kind, sha1, tamaño, nombre, modid, ruta, url, obligatorio). Si no existe, se sirven los .jar activos de mods/.
 */
public final class Manifest {
    static File root = new File(".");
    private static List<Entry> cached = Collections.emptyList();
    private static long stamp = -1;
    private static final Map<String, String> SHA = new HashMap<>();

    private Manifest() {
    }

    public static synchronized List<Entry> get() {
        File f = new File(new File(root, "modsyncer"), "manifest.txt");
        try {
            long s = f.isFile() ? f.lastModified() : stampOfMods();
            if (s == stamp) return cached;
            cached = f.isFile() ? fromFile(f) : scanMods();
            stamp = s;
        } catch (IOException e) {
            ModSyncer.warn("no pude leer la lista de archivos", e);
        }
        return cached;
    }

    private static List<Entry> fromFile(File f) throws IOException {
        List<Entry> out = new ArrayList<>();
        for (String l : Files.readAllLines(f.toPath(), Charset.forName("UTF-8"))) {
            if (l.trim().isEmpty() || l.startsWith("#")) continue;
            Entry e = Entry.parseFile(l);
            if (e != null && !e.path.isEmpty() && !e.path.contains("..") && new File(root, e.path).isFile()) out.add(e);
        }
        return out;
    }

    private static File[] jars() {
        File[] fs = new File(root, "mods").listFiles((d, n) -> n.endsWith(".jar"));
        return fs == null ? new File[0] : fs;
    }

    private static long stampOfMods() {
        long s = 1;
        for (File p : jars()) s = s * 31 + p.lastModified() + p.getName().hashCode();
        return s;
    }

    private static List<Entry> scanMods() throws IOException {
        List<Entry> out = new ArrayList<>();
        for (File p : jars()) {
            String key = p.getName() + "|" + p.length() + "|" + p.lastModified();
            String sha = SHA.get(key);
            if (sha == null) {
                sha = ModSyncer.sha1(p);
                SHA.put(key, sha);
            }
            out.add(new Entry("mod", sha, p.length(), p.getName(), "", "mods/" + p.getName(), "", true));
        }
        return out;
    }

    public static Entry find(String kind, String name) {
        for (Entry e : get()) if (e.kind.equals(kind) && e.name.equals(name)) return e;
        return null;
    }
}
