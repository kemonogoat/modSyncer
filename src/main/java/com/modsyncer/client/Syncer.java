package com.modsyncer.client;

import com.modsyncer.Entry;
import com.modsyncer.ModSyncer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforgespi.language.IModFileInfo;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/** Habla con el servidor (misma IP y puerto del juego) y deja los archivos en mods/ y resourcepacks/. */
public final class Syncer {
    public static final class NotSupported extends IOException {
        NotSupported() {
            super("el servidor no tiene modSyncer");
        }
    }

    public interface Progress {
        void update(String what, long done, long total);
    }

    /** Lo que falta: obligatorios (se bajan sí o sí) y opcionales (el jugador elige). */
    public record Plan(List<Entry> required, List<Entry> optional) {
    }

    public record Result(List<String> mods, List<String> packs, List<String> leftovers) {
    }

    private static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(10)).build();

    private static Socket open(InetSocketAddress a, String req) throws IOException {
        Socket s = new Socket();
        s.connect(a, 5000);
        s.setSoTimeout(15000);
        OutputStream o = s.getOutputStream();
        o.write((ModSyncer.MAGIC + req + "\n").getBytes(StandardCharsets.UTF_8));
        o.flush();
        return s;
    }

    public static List<Entry> list(InetSocketAddress a) throws IOException {
        try (Socket s = open(a, "LIST")) {
            BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            String first = r.readLine();
            if (!"MSYN1".equals(first)) throw new NotSupported();
            List<Entry> out = new ArrayList<>();
            String l;
            while ((l = r.readLine()) != null && !l.equals("END")) {
                Entry e = Entry.parseWire(l);
                if (e != null) out.add(e);
            }
            return out;
        } catch (java.net.SocketTimeoutException | java.net.SocketException e) {
            // un servidor sin modSyncer no contesta a nuestra petición (o corta)
            throw new NotSupported();
        }
    }

    private static Set<String> hashes(Path dir, String ext) throws IOException {
        Set<String> out = new HashSet<>();
        if (!Files.isDirectory(dir)) return out;
        try (Stream<Path> st = Files.list(dir)) {
            for (Path p : (Iterable<Path>) st::iterator) {
                if (p.getFileName().toString().endsWith(ext) && Files.isRegularFile(p)) {
                    try {
                        out.add(ModSyncer.sha1(p));
                    } catch (IOException ignored) {
                    }
                }
            }
        }
        return out;
    }

    public static Plan plan(List<Entry> list) throws IOException {
        Set<String> haveMods = hashes(FMLPaths.MODSDIR.get(), ".jar");
        Set<String> havePacks = hashes(FMLPaths.GAMEDIR.get().resolve("resourcepacks"), ".zip");
        List<Entry> req = new ArrayList<>(), opt = new ArrayList<>();
        for (Entry e : list) {
            boolean have = e.kind().equals("mod") ? haveMods.contains(e.sha1()) : havePacks.contains(e.sha1());
            if (have) continue;
            if (e.required() && e.kind().equals("mod")) req.add(e);
            else opt.add(e);
        }
        return new Plan(req, opt);
    }

    private static void fetch(InetSocketAddress a, Entry e, Path dest, Progress p) throws IOException {
        Path tmp = dest.resolveSibling(dest.getFileName() + ".part");
        boolean ok = false;
        // primero de la fuente original (Modrinth / CurseForge): no gasta la conexión del servidor
        if (e.url().startsWith("https://")) {
            try {
                HttpResponse<InputStream> r = HTTP.send(HttpRequest.newBuilder(URI.create(e.url())).header("User-Agent", "modSyncer/1.0").GET().build(), HttpResponse.BodyHandlers.ofInputStream());
                if (r.statusCode() == 200) {
                    copy(r.body(), tmp, e, p);
                    ok = e.sha1().equalsIgnoreCase(ModSyncer.sha1(tmp));
                }
            } catch (Exception ex) {
                ModSyncer.LOG.info("No pude bajar {} de su web, lo pido al servidor", e.name());
            }
        }
        if (!ok) {
            try (Socket s = open(a, "GET " + e.kind() + " " + e.name()); InputStream in = s.getInputStream()) {
                copy(in, tmp, e, p);
            }
            if (!e.sha1().equalsIgnoreCase(ModSyncer.sha1(tmp))) {
                Files.deleteIfExists(tmp);
                throw new IOException("descarga corrupta: " + e.name());
            }
        }
        Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING);
    }

    private static void copy(InputStream in, Path tmp, Entry e, Progress p) throws IOException {
        try (in; OutputStream out = Files.newOutputStream(tmp)) {
            byte[] buf = new byte[1 << 16];
            long done = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                done += n;
                p.update(e.name(), done, e.size());
            }
        }
    }

    /** Baja lo elegido. Devuelve los mods y packs nuevos y los archivos viejos que no se pudieron borrar. */
    public static Result sync(InetSocketAddress a, List<Entry> todo, Progress p) throws IOException {
        Path mods = FMLPaths.MODSDIR.get();
        Path packs = FMLPaths.GAMEDIR.get().resolve("resourcepacks");
        Files.createDirectories(mods);
        Files.createDirectories(packs);
        List<String> newMods = new ArrayList<>(), newPacks = new ArrayList<>(), left = new ArrayList<>();
        for (Entry e : todo) {
            if (e.kind().equals("mod")) {
                Path old = null;
                if (!e.modid().isEmpty()) {
                    IModFileInfo fi = ModList.get().getModFileById(e.modid());
                    if (fi != null) old = fi.getFile().getFilePath();
                }
                Path dest = mods.resolve(e.name());
                if (old != null && old.equals(dest)) dest = mods.resolve(e.name().replace(".jar", "") + "-new.jar");
                fetch(a, e, dest, p);
                newMods.add(e.name());
                if (old != null && Files.exists(old)) {
                    try {
                        Files.delete(old);
                    } catch (IOException ex) {
                        left.add(old.getFileName().toString());
                    }
                }
            } else if (e.kind().equals("resourcepack")) {
                fetch(a, e, packs.resolve(e.name()), p);
                newPacks.add(e.name());
            }
        }
        return new Result(newMods, newPacks, left);
    }

    // ── opcionales que el jugador ya rechazó, por servidor ──

    private static Path skipFile() {
        return FMLPaths.CONFIGDIR.get().resolve("modsyncer-skip.txt");
    }

    public static Set<String> skipped(String server) {
        Set<String> out = new HashSet<>();
        try {
            for (String l : Files.readAllLines(skipFile())) {
                int t = l.indexOf('\t');
                if (t > 0 && l.substring(0, t).equals(server)) out.add(l.substring(t + 1));
            }
        } catch (IOException ignored) {
        }
        return out;
    }

    public static void saveSkipped(String server, Set<String> names) {
        List<String> keep = new ArrayList<>();
        try {
            for (String l : Files.readAllLines(skipFile())) if (!l.startsWith(server + "\t")) keep.add(l);
        } catch (IOException ignored) {
        }
        for (String n : names) keep.add(server + "\t" + n);
        try {
            Files.write(skipFile(), keep);
        } catch (IOException ignored) {
        }
    }
}
