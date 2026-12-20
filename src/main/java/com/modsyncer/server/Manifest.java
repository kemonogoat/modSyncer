package com.modsyncer.server;

import com.modsyncer.Entry;
import com.modsyncer.ModSyncer;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Lista de archivos para los clientes. La escribe mc-server-tool en modsyncer/manifest.txt
 * (kind, sha1, tamaño, nombre, modid, ruta relativa al servidor). Si no existe, se sirven los .jar activos de mods/.
 */
public final class Manifest {
    private static List<Entry> cached = List.of();
    private static long stamp = -1;
    private static final Map<String, String> SHA = new HashMap<>();

    public static Path root() {
        return FMLPaths.GAMEDIR.get();
    }

    public static synchronized List<Entry> get() {
        Path f = root().resolve("modsyncer").resolve("manifest.txt");
        try {
            long s = Files.exists(f) ? Files.getLastModifiedTime(f).toMillis() : stampOfMods();
            if (s == stamp) return cached;
            List<Entry> out = Files.exists(f) ? fromFile(f) : scanMods();
            cached = out;
            stamp = s;
        } catch (IOException e) {
            ModSyncer.LOG.warn("No pude leer la lista de archivos", e);
        }
        return cached;
    }

    private static List<Entry> fromFile(Path f) throws IOException {
        List<Entry> out = new ArrayList<>();
        for (String l : Files.readAllLines(f, StandardCharsets.UTF_8)) {
            if (l.isBlank() || l.startsWith("#")) continue;
            Entry e = Entry.parseFile(l);
            if (e != null && !e.path().isEmpty() && Files.isRegularFile(root().resolve(e.path()))) out.add(e);
        }
        return out;
    }

    private static long stampOfMods() throws IOException {
        Path mods = root().resolve("mods");
        if (!Files.isDirectory(mods)) return 0;
        long s = 0;
        try (Stream<Path> st = Files.list(mods)) {
            for (Path p : (Iterable<Path>) st::iterator) s = s * 31 + Files.getLastModifiedTime(p).toMillis() + p.getFileName().hashCode();
        }
        return s;
    }

    private static List<Entry> scanMods() throws IOException {
        List<Entry> out = new ArrayList<>();
        Path mods = root().resolve("mods");
        if (!Files.isDirectory(mods)) return out;
        try (Stream<Path> st = Files.list(mods)) {
            for (Path p : (Iterable<Path>) st::iterator) {
                String n = p.getFileName().toString();
                if (!n.endsWith(".jar") || !Files.isRegularFile(p)) continue;
                long size = Files.size(p);
                String key = n + "|" + size + "|" + Files.getLastModifiedTime(p).toMillis();
                String sha = SHA.get(key);
                if (sha == null) {
                    sha = ModSyncer.sha1(p);
                    SHA.put(key, sha);
                }
                out.add(new Entry("mod", sha, size, n, "", "mods/" + n, "", true));
            }
        }
        return out;
    }

    public static Entry find(String kind, String name) {
        for (Entry e : get()) if (e.kind().equals(kind) && e.name().equals(name)) return e;
        return null;
    }
}
