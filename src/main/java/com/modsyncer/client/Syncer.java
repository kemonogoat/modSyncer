package com.modsyncer.client;

import com.modsyncer.Entry;
import com.modsyncer.ModSyncer;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Habla con el servidor (misma IP y puerto del juego) y deja los archivos en mods/ y resourcepacks/. Java 8. */
public final class Syncer {
    private static final Charset UTF8 = Charset.forName("UTF-8");

    public static final class NotSupported extends IOException {
        NotSupported() {
            super("el servidor no tiene modSyncer");
        }
    }

    public interface Progress {
        void update(String what, long done, long total);
    }

    /** Lo que falta: obligatorios (se bajan sí o sí) y opcionales (el jugador elige). */
    public static final class Plan {
        public final List<Entry> required = new ArrayList<>(), optional = new ArrayList<>();
    }

    public static final class Result {
        public final List<String> mods = new ArrayList<>(), packs = new ArrayList<>(), leftovers = new ArrayList<>();
    }

    private Syncer() {
    }

    private static Socket open(InetSocketAddress a, String req, int timeout) throws IOException {
        Socket s = new Socket();
        s.connect(a, timeout);
        s.setSoTimeout(Math.max(timeout * 3, 15000));
        OutputStream o = s.getOutputStream();
        o.write((ModSyncer.MAGIC + req + "\n").getBytes(UTF8));
        o.flush();
        return s;
    }

    public static List<Entry> list(InetSocketAddress a, int timeout) throws IOException {
        Socket s = null;
        try {
            s = open(a, "LIST", timeout);
            s.setSoTimeout(timeout * 2);
            BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), UTF8));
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
        } finally {
            if (s != null) s.close();
        }
    }

    private static Set<String> hashes(File dir, String ext) {
        Set<String> out = new HashSet<>();
        File[] fs = dir.listFiles();
        if (fs == null) return out;
        for (File p : fs) {
            if (p.getName().endsWith(ext) && p.isFile()) {
                try {
                    out.add(ModSyncer.sha1(p));
                } catch (IOException ignored) {
                }
            }
        }
        return out;
    }

    public static Plan plan(File game, List<Entry> list) {
        Set<String> haveMods = hashes(new File(game, "mods"), ".jar");
        Set<String> havePacks = hashes(new File(game, "resourcepacks"), ".zip");
        Plan p = new Plan();
        for (Entry e : list) {
            boolean have = e.kind.equals("mod") ? haveMods.contains(e.sha1) : havePacks.contains(e.sha1);
            if (have) continue;
            if (e.required && e.kind.equals("mod")) p.required.add(e);
            else p.optional.add(e);
        }
        return p;
    }

    private static void copy(InputStream in, File tmp, Entry e, Progress p) throws IOException {
        try (InputStream i = in; OutputStream out = new FileOutputStream(tmp)) {
            byte[] buf = new byte[1 << 16];
            long done = 0;
            int n;
            while ((n = i.read(buf)) > 0) {
                out.write(buf, 0, n);
                done += n;
                p.update(e.name, done, e.size);
            }
        }
    }

    private static void fetch(InetSocketAddress a, Entry e, File dest, Progress p) throws IOException {
        File tmp = new File(dest.getPath() + ".part");
        boolean ok = false;
        // primero de la fuente original (Modrinth / CurseForge): no gasta la conexión del servidor
        if (e.url.startsWith("https://")) {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(e.url).openConnection();
                c.setRequestProperty("User-Agent", "modSyncer/" + ModSyncer.VERSION);
                c.setConnectTimeout(10000);
                c.setReadTimeout(30000);
                c.setInstanceFollowRedirects(true);
                if (c.getResponseCode() == 200) {
                    copy(c.getInputStream(), tmp, e, p);
                    ok = e.sha1.equalsIgnoreCase(ModSyncer.sha1(tmp));
                }
            } catch (Exception ex) {
                ModSyncer.log("no pude bajar " + e.name + " de su web, lo pido al servidor");
            }
        }
        if (!ok) {
            Socket s = open(a, "GET " + e.kind + " " + e.name, 5000);
            try {
                copy(s.getInputStream(), tmp, e, p);
            } finally {
                s.close();
            }
            if (!e.sha1.equalsIgnoreCase(ModSyncer.sha1(tmp))) {
                tmp.delete();
                throw new IOException("descarga corrupta: " + e.name);
            }
        }
        Files.move(tmp.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    /** Baja lo elegido. Las versiones viejas del mismo mod se borran (o se borran al cerrar el juego, en Windows). */
    public static Result sync(File game, InetSocketAddress a, List<Entry> todo, Progress p) throws IOException {
        File mods = new File(game, "mods"), packs = new File(game, "resourcepacks");
        mods.mkdirs();
        packs.mkdirs();
        Result res = new Result();
        for (Entry e : todo) {
            if (e.kind.equals("mod")) {
                List<File> old = e.modid.isEmpty() ? new ArrayList<File>() : ModIds.jarsWith(mods, e.modid);
                File dest = new File(mods, e.name);
                if (old.contains(dest) || dest.exists()) dest = new File(mods, e.name.replace(".jar", "") + "-" + e.sha1.substring(0, 6) + ".jar");
                fetch(a, e, dest, p);
                res.mods.add(e.name);
                for (File f : old) {
                    if (f.equals(dest)) continue;
                    if (!f.delete()) res.leftovers.add(f.getAbsolutePath());
                }
            } else if (e.kind.equals("resourcepack")) {
                fetch(a, e, new File(packs, e.name), p);
                res.packs.add(e.name);
            }
        }
        return res;
    }

    // ── opcionales que el jugador ya rechazó, por servidor ──

    private static File skipFile(File game) {
        File c = new File(game, "config");
        c.mkdirs();
        return new File(c, "modsyncer-skip.txt");
    }

    public static Set<String> skipped(File game, String server) {
        Set<String> out = new HashSet<>();
        try {
            for (String l : Files.readAllLines(skipFile(game).toPath(), UTF8)) {
                int t = l.indexOf('\t');
                if (t > 0 && l.substring(0, t).equals(server)) out.add(l.substring(t + 1));
            }
        } catch (IOException ignored) {
        }
        return out;
    }

    public static void saveSkipped(File game, String server, Set<String> names) {
        List<String> keep = new ArrayList<>();
        try {
            for (String l : Files.readAllLines(skipFile(game).toPath(), UTF8)) if (!l.startsWith(server + "\t")) keep.add(l);
        } catch (IOException ignored) {
        }
        for (String n : names) keep.add(server + "\t" + n);
        try {
            Files.write(skipFile(game).toPath(), keep, UTF8);
        } catch (IOException ignored) {
        }
    }

    /** ¿Hay algo que preguntar? Obligatorios que faltan u opcionales aún sin decidir. */
    public static boolean needsAction(File game, String server, Plan p) {
        if (!p.required.isEmpty()) return true;
        Set<String> skip = skipped(game, server);
        for (Entry e : p.optional) if (!skip.contains(e.name)) return true;
        return false;
    }
}
